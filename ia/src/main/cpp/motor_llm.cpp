// Ponte JNI entre MotorLlm.kt e o llama.cpp. Uma geração por vez (o Kotlin serializa as chamadas numa thread só).
#include <android/log.h>
#include <asm/hwcap.h>
#include <jni.h>
#include <sys/auxv.h>

#include <unistd.h>

#include <algorithm>
#include <atomic>
#include <chrono>
#include <cstdio>
#include <cstring>
#include <string>
#include <vector>

#include "llama.h"

namespace {

constexpr const char *TAG = "MotorLlm";

// Estado da seq 0 logo depois de um prefixo fixo do prompt. É um snapshot completo (llama_state_seq_get_data), não um
// pedaço do KV: serve também para memória recorrente/híbrida, que não aceita cortar a sequência no meio.
struct Prefixo {
    std::string texto;
    std::vector<uint8_t> estado;
    int32_t tokens = 0;
    uint64_t uso = 0;  // para trocar o usado há mais tempo
};

struct Motor {
    llama_model *model = nullptr;
    llama_context *ctx = nullptr;
    const llama_vocab *vocab = nullptr;
    // Cancela só a geração com este id exato: cancelar uma geração na fila ou um cancelamento atrasado nunca
    // derruba outra. `cancelar_tudo` é o do liberar.
    std::atomic<int64_t> cancelar_id{0};
    std::atomic<bool> cancelar_tudo{false};
    std::atomic<int64_t> geracao{0};
    Prefixo prefixos[2];  // plano e resposta, um não expulsa o outro
    uint64_t usos = 0;
    // O texto que está na seq 0 depois de uma geração de conversa que terminou bem (vazio = não dá para continuar) e
    // quantos tokens ele ocupa. Compara-se o texto, não os tokens: o que o modelo escreve nem sempre é cortado do
    // mesmo jeito quando tokenizado de novo (sobretudo dentro da gramática).
    std::string vivo;
    int32_t tokensVivos = 0;
};

bool cancelado(const Motor *m) { return m->cancelar_tudo.load() || m->cancelar_id.load() == m->geracao.load(); }

void log_llama(ggml_log_level nivel, const char *texto, void *) {
    if (nivel == GGML_LOG_LEVEL_ERROR) __android_log_print(ANDROID_LOG_ERROR, TAG, "%s", texto);
    else if (nivel == GGML_LOG_LEVEL_WARN) __android_log_print(ANDROID_LOG_WARN, TAG, "%s", texto);
}

/** Tamanho do maior prefixo de `s` que não termina no meio de um caractere UTF-8. */
size_t prefixo_utf8_completo(const std::string &s) {
    const size_t n = s.size();
    for (size_t volta = 1; volta <= 4 && volta <= n; volta++) {
        const auto b = static_cast<unsigned char>(s[n - volta]);
        if ((b & 0xC0) == 0x80) continue;  // byte de continuação
        const size_t precisa = b >= 0xF0 ? 4 : b >= 0xE0 ? 3 : b >= 0xC0 ? 2 : 1;
        return volta < precisa ? n - volta : n;
    }
    return n;
}

jbyteArray bytes(JNIEnv *env, const std::string &s) {
    jbyteArray a = env->NewByteArray(static_cast<jsize>(s.size()));
    if (a != nullptr) env->SetByteArrayRegion(a, 0, static_cast<jsize>(s.size()), reinterpret_cast<const jbyte *>(s.data()));
    return a;
}

// UTF-8 de verdade (GetStringUTFChars daria UTF-8 modificado, que estraga emoji no prompt e na gramática)
std::string texto_de(JNIEnv *env, jbyteArray a) {
    std::string s(static_cast<size_t>(env->GetArrayLength(a)), '\0');
    env->GetByteArrayRegion(a, 0, static_cast<jsize>(s.size()), reinterpret_cast<jbyte *>(s.data()));
    return s;
}

std::vector<llama_token> tokenizar(const llama_vocab *vocab, const std::string &s, bool especiais) {
    const int32_t n = -llama_tokenize(vocab, s.data(), static_cast<int32_t>(s.size()), nullptr, 0, especiais, true);
    std::vector<llama_token> t(static_cast<size_t>(std::max(n, 0)));
    if (n > 0) llama_tokenize(vocab, s.data(), static_cast<int32_t>(s.size()), t.data(), n, especiais, true);
    return t;
}

/** Processa `tokens` na seq 0 a partir da posição `inicio`, em lotes de n_batch. true se deu erro (ou foi cancelado). */
bool processar(llama_context *ctx, llama_batch_ext *lote, const std::vector<llama_token> &tokens, llama_pos inicio, bool logitsNoFim) {
    const auto n = static_cast<int32_t>(tokens.size());
    const auto nBatch = static_cast<int32_t>(llama_n_batch(ctx));
    for (int32_t i = 0; i < n; i += nBatch) {
        const int32_t fim = std::min(n, i + nBatch);
        llama_batch_ext_clear(lote);
        for (int32_t j = i; j < fim; j++) {
            const int32_t idx = llama_batch_ext_add_token(lote, 0, tokens[j]);
            const llama_pos pos = inicio + j;
            llama_batch_ext_set_pos(lote, idx, &pos);
        }
        llama_batch_ext_set_output_logits(lote, fim - i - 1, logitsNoFim && fim == n);
        if (llama_process(ctx, LLAMA_PROCESS_TYPE_DECODE, lote) != 0) return true;
    }
    return false;
}

// Arquivo do estado de um começo: marca, tokens, bytes do texto, bytes do estado e o estado. O texto e o modelo estão
// no nome do arquivo (quem chama escolhe); um arquivo que não confere é ignorado e escrito de novo.
constexpr char MARCA[8] = {'M', 'O', 'T', 'C', 'O', 'M', '1', 0};
constexpr uint64_t ESTADO_MAXIMO = 512ULL << 20;

bool ler_estado(const std::string &caminho, size_t bytesDoTexto, Prefixo &p) {
    FILE *f = std::fopen(caminho.c_str(), "rb");
    if (f == nullptr) return false;
    char marca[8];
    int32_t tokens = 0;
    uint64_t texto = 0, tamanho = 0;
    bool ok = std::fread(marca, 1, 8, f) == 8 && std::memcmp(marca, MARCA, 8) == 0 &&
              std::fread(&tokens, sizeof(tokens), 1, f) == 1 && std::fread(&texto, sizeof(texto), 1, f) == 1 &&
              std::fread(&tamanho, sizeof(tamanho), 1, f) == 1 && tokens > 0 && texto == bytesDoTexto &&
              tamanho > 0 && tamanho <= ESTADO_MAXIMO;
    if (ok) {
        p.estado.resize(tamanho);
        ok = std::fread(p.estado.data(), 1, tamanho, f) == tamanho && std::fgetc(f) == EOF;
        p.tokens = tokens;
    }
    std::fclose(f);
    return ok;
}

/** Grava num arquivo ao lado e troca de nome no fim: uma gravação pela metade nunca fica com o nome certo. */
void gravar_estado(const std::string &caminho, const Prefixo &p) {
    const std::string parcial = caminho + ".tmp";
    FILE *f = std::fopen(parcial.c_str(), "wb");
    if (f == nullptr) return;
    const uint64_t texto = p.texto.size(), tamanho = p.estado.size();
    bool ok = std::fwrite(MARCA, 1, 8, f) == 8 && std::fwrite(&p.tokens, sizeof(p.tokens), 1, f) == 1 &&
              std::fwrite(&texto, sizeof(texto), 1, f) == 1 && std::fwrite(&tamanho, sizeof(tamanho), 1, f) == 1 &&
              std::fwrite(p.estado.data(), 1, tamanho, f) == tamanho;
    ok = std::fclose(f) == 0 && ok;
    if (!ok || std::rename(parcial.c_str(), caminho.c_str()) != 0) std::remove(parcial.c_str());
}

/** O lugar vazio ou usado há mais tempo, sem contar `manter`. */
Prefixo *lugar(Motor *m, const Prefixo *manter) {
    Prefixo *p = nullptr;
    for (auto &q : m->prefixos) {
        if (&q != manter && (p == nullptr || q.uso < p->uso)) p = &q;
    }
    return p;
}

int64_t micros_desde(std::chrono::steady_clock::time_point t) {
    return std::chrono::duration_cast<std::chrono::microseconds>(std::chrono::steady_clock::now() - t).count();
}

}  // namespace

extern "C" JNIEXPORT jlong JNICALL
Java_com_example_financacelular_ia_llm_MotorLlm_nativeCarregar(
        JNIEnv *env, jclass, jstring caminho, jstring adaptador, jint threads, jint contexto, jboolean kvQuantizado) {
    // ggml foi compilado para armv8.2+dotprod+fp16: em CPU sem isso a primeira conta daria SIGILL
    const unsigned long hw = getauxval(AT_HWCAP);
    if ((hw & HWCAP_ASIMDDP) == 0 || (hw & HWCAP_ASIMDHP) == 0) {
        __android_log_print(ANDROID_LOG_WARN, TAG, "CPU sem dotprod/fp16: LLM desligado");
        return 0;
    }
    static const bool iniciado = [] {
        llama_log_set(log_llama, nullptr);
        llama_backend_init();
        return true;
    }();
    (void) iniciado;

    const char *c = env->GetStringUTFChars(caminho, nullptr);
    if (c == nullptr) return 0;  // OutOfMemoryError pendente sobe para o Kotlin
    llama_model_params mp = llama_model_default_params();
    mp.n_gpu_layers = 0;
    llama_model *model = llama_model_load_from_file(c, mp);
    env->ReleaseStringUTFChars(caminho, c);
    if (model == nullptr) return 0;

    auto *m = new Motor();
    m->model = model;
    m->vocab = llama_model_get_vocab(model);
    llama_context_params cp = llama_context_default_params();
    cp.n_ctx = static_cast<uint32_t>(contexto);
    cp.n_batch = static_cast<uint32_t>(contexto);
    // lote físico menor que o padrão (512): no 4B a memória de trabalho cai ~380 MB, sem mudar a resposta
    cp.n_ubatch = 128;
    cp.n_threads = threads;
    cp.n_threads_batch = threads;
    cp.no_perf = true;
    if (kvQuantizado) {  // metade da RAM do KV; V quantizado exige flash attention
        cp.type_k = GGML_TYPE_Q8_0;
        cp.type_v = GGML_TYPE_Q8_0;
        cp.flash_attn_type = LLAMA_FLASH_ATTN_TYPE_ENABLED;
    }
    // cancela também no meio do processamento do prompt
    cp.abort_callback = [](void *dados) { return cancelado(static_cast<Motor *>(dados)); };
    cp.abort_callback_data = m;
    m->ctx = llama_init_from_model(model, cp);
    if (m->ctx == nullptr && kvQuantizado) {  // alguns modelos (arquiteturas híbridas) rejeitam KV q8_0 + FA: tenta f16 e FA automático
        __android_log_print(ANDROID_LOG_WARN, TAG, "contexto com KV q8_0 + flash attention falhou: tentando KV f16");
        cp.type_k = GGML_TYPE_F16;
        cp.type_v = GGML_TYPE_F16;
        cp.flash_attn_type = LLAMA_FLASH_ATTN_TYPE_AUTO;
        m->ctx = llama_init_from_model(model, cp);
    }
    if (m->ctx == nullptr) {
        llama_model_free(model);
        delete m;
        return 0;
    }
    if (adaptador != nullptr) {  // o adaptador é liberado junto com o modelo
        const char *a = env->GetStringUTFChars(adaptador, nullptr);
        llama_adapter_lora *lora = a == nullptr ? nullptr : llama_adapter_lora_init(model, a);
        if (a != nullptr) env->ReleaseStringUTFChars(adaptador, a);
        float escala = 1.0f;
        if (lora == nullptr || llama_set_adapters_lora(m->ctx, &lora, 1, &escala) != 0) {
            __android_log_print(ANDROID_LOG_WARN, TAG, "adaptador não abriu");
            llama_free(m->ctx);
            llama_model_free(model);
            delete m;
            return 0;
        }
    }
    return reinterpret_cast<jlong>(m);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_financacelular_ia_llm_MotorLlm_nativeCancelar(JNIEnv *, jclass, jlong handle, jlong geracao) {
    auto *m = reinterpret_cast<Motor *>(handle);
    if (geracao == INT64_MAX) m->cancelar_tudo.store(true);
    else m->cancelar_id.store(geracao);
}

/**
 * Gera com decodificação gulosa (e gramática GBNF, se houver). Devolve os bytes UTF-8 do texto, ou null em erro.
 * `receptor.pedaco(byte[])` recebe só UTF-8 completo. `estatisticas` = [tokens do prompt, µs do prompt, tokens gerados,
 * µs da geração, 1 se parou por cancelamento, tokens do prefixo que vieram do cache]; "tokens do prompt" não conta os do cache.
 * Os primeiros `tamanhoPrefixo` bytes do prompt são um prefixo fixo (0 = nenhum): o estado logo depois dele fica guardado
 * e a próxima geração com o mesmo prefixo só processa o resto. Se `pedaco` lançar exceção, solta tudo e volta na hora
 * (a exceção sobe). Erro se prompt + maxTokens não couber no contexto.
 *
 * Com `conversa`, a seq 0 continua entre gerações: se o prompt começa exatamente pelo texto que já está nela (o que
 * foi processado mais o que o modelo gerou), só o pedaço novo é processado. Senão volta ao estado do prefixo, como acima.
 * A amostragem é a da conversa e a gramática fica desligada até o modelo abrir uma chamada de função (<tool_call>).
 */
extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_example_financacelular_ia_llm_MotorLlm_nativeGerar(
        JNIEnv *env, jclass, jlong handle, jlong geracao, jbyteArray promptUtf8, jint tamanhoPrefixo, jbyteArray gramaticaUtf8,
        jint maxTokens, jobject receptor, jlongArray estatisticas, jboolean conversa) {
    auto *m = reinterpret_cast<Motor *>(handle);
    m->geracao = geracao;
    llama_memory_t memoria = llama_get_memory(m->ctx);
    std::string vivo;
    vivo.swap(m->vivo);  // só volta a valer se esta geração terminar bem

    const std::string prompt = texto_de(env, promptUtf8);
    const size_t corte = std::min(static_cast<size_t>(std::max(tamanhoPrefixo, 0)), prompt.size());
    const std::string prefixo = prompt.substr(0, corte);

    // A conversa continua de onde parou quando o prompt só acrescenta ao que já está na seq 0
    const bool continua = conversa && !vivo.empty() && prompt.size() > vivo.size() && prompt.compare(0, vivo.size(), vivo) == 0;
    if (!continua) llama_memory_clear(memoria, true);

    // prefixo já guardado: restaura o estado e processa só o resto
    Prefixo *guardado = nullptr;
    int32_t doCache = 0;
    if (!continua && !prefixo.empty()) {
        for (auto &p : m->prefixos) {
            if (p.texto == prefixo) guardado = &p;
        }
        if (guardado != nullptr && llama_state_seq_set_data(m->ctx, guardado->estado.data(), guardado->estado.size(), 0) != 0) {
            doCache = guardado->tokens;
            guardado->uso = ++m->usos;
        } else if (guardado != nullptr) {
            __android_log_print(ANDROID_LOG_WARN, TAG, "estado do prefixo não restaurou: processa de novo");
            llama_memory_clear(memoria, true);
            guardado->texto.clear();
            guardado->uso = 0;  // é o próximo a ser trocado
        }
    }
    // Prefixo e resto tokenizados separados (o resto sem tokens especiais de início), também quando o prefixo é novo:
    // assim a geração que guarda o prefixo e a que o reaproveita veem os mesmos tokens.
    std::vector<llama_token> tokensPrefixo;
    if (continua) doCache = m->tokensVivos;
    else if (!prefixo.empty() && doCache == 0) tokensPrefixo = tokenizar(m->vocab, prefixo, true);
    const std::vector<llama_token> tokens = continua
        ? tokenizar(m->vocab, prompt.substr(vivo.size()), false)
        : tokenizar(m->vocab, prompt.substr(corte), prefixo.empty());

    const int32_t nCtx = static_cast<int32_t>(llama_n_ctx(m->ctx));
    const auto nPrefixo = static_cast<int32_t>(tokensPrefixo.size()) + doCache;
    const auto n = static_cast<int32_t>(tokens.size());
    if (n <= 0) {
        __android_log_print(ANDROID_LOG_ERROR, TAG, "prompt vazio");
        return nullptr;
    }
    if (maxTokens <= 0 || static_cast<int64_t>(nPrefixo) + n + maxTokens > nCtx) {
        __android_log_print(ANDROID_LOG_ERROR, TAG, "prompt de %d tokens + %d gerados não cabe no contexto de %d", nPrefixo + n, maxTokens, nCtx);
        return nullptr;
    }

    jmethodID pedaco = env->GetMethodID(env->GetObjectClass(receptor), "pedaco", "([B)V");
    if (pedaco == nullptr) return nullptr;  // NoSuchMethodError pendente sobe para o Kotlin

    llama_sampler *amostrador = llama_sampler_chain_init(llama_sampler_chain_default_params());
    llama_sampler *sg = nullptr;
    if (gramaticaUtf8 != nullptr) {
        const std::string g = texto_de(env, gramaticaUtf8);
        if (conversa) {
            // a gramática só passa a valer quando o modelo escreve o token que abre a chamada
            const std::vector<llama_token> abre = tokenizar(m->vocab, "<tool_call>", true);
            if (abre.size() == 1) {
                sg = llama_sampler_init_grammar_lazy_patterns(m->vocab, g.c_str(), "root", nullptr, 0, abre.data(), 1);
            }
        } else {
            sg = llama_sampler_init_grammar(m->vocab, g.c_str(), "root");
        }
        if (sg == nullptr) {
            __android_log_print(ANDROID_LOG_ERROR, TAG, "gramática inválida");
            llama_sampler_free(amostrador);
            return nullptr;
        }
    }
    if (conversa && sg != nullptr) {
        // rodada de plano (com gramática): o modelo escolhe a função e os argumentos como na avaliação do treino, guloso
        // e sem penalidade (ela castigava `<parameter=` e o nome do período repetidos num plano de duas chamadas)
        llama_sampler_chain_add(amostrador, sg);
        llama_sampler_chain_add(amostrador, llama_sampler_init_greedy());
    } else if (conversa) {
        // penalidade leve contra repetição; a gramática vem antes do corte por probabilidade, para sobrar o que ela aceita
        llama_sampler_chain_add(amostrador, llama_sampler_init_penalties(llama_vocab_n_tokens(m->vocab), 64, 1.05f, 0.0f, 0.0f));
        if (sg != nullptr) llama_sampler_chain_add(amostrador, sg);
        llama_sampler_chain_add(amostrador, llama_sampler_init_min_p(0.05f, 1));
        llama_sampler_chain_add(amostrador, llama_sampler_init_temp(0.7f));
        llama_sampler_chain_add(amostrador, llama_sampler_init_dist(LLAMA_DEFAULT_SEED));
    } else if (sg != nullptr) {
        llama_sampler_chain_add(amostrador, sg);
        llama_sampler_chain_add(amostrador, llama_sampler_init_greedy());
    } else {
        // a escrita varia de uma vez para outra; os números continuam conferidos pelo app
        llama_sampler_chain_add(amostrador, llama_sampler_init_top_p(0.9f, 1));
        llama_sampler_chain_add(amostrador, llama_sampler_init_temp(0.6f));
        llama_sampler_chain_add(amostrador, llama_sampler_init_dist(LLAMA_DEFAULT_SEED));
    }

    llama_batch_ext *lote = llama_batch_ext_init(m->ctx);
    std::string texto;      // tudo o que foi gerado
    size_t entregue = 0;    // bytes de `texto` já passados ao receptor
    bool erro = false;
    jlong est[6] = {static_cast<jlong>(tokensPrefixo.size()) + n, 0, 0, 0, 0, doCache};

    auto t = std::chrono::steady_clock::now();
    if (!tokensPrefixo.empty()) {
        erro = processar(m->ctx, lote, tokensPrefixo, 0, false);
        if (!erro && !cancelado(m)) {
            // guarda no lugar vazio ou no usado há mais tempo
            Prefixo *p = &m->prefixos[0];
            for (auto &q : m->prefixos) {
                if (q.uso < p->uso) p = &q;
            }
            p->estado.resize(llama_state_seq_get_size(m->ctx, 0));
            p->estado.resize(llama_state_seq_get_data(m->ctx, p->estado.data(), p->estado.size(), 0));
            p->texto = p->estado.empty() ? std::string() : prefixo;
            p->tokens = nPrefixo;
            p->uso = ++m->usos;
            __android_log_print(ANDROID_LOG_INFO, TAG, "prefixo de %d tokens guardado (%zu bytes)", nPrefixo, p->estado.size());
        }
    }
    if (!erro) erro = processar(m->ctx, lote, tokens, nPrefixo, true);
    est[1] = micros_desde(t);
    size_t decodificado = 0;  // bytes de `texto` cujos tokens já entraram na seq 0

    t = std::chrono::steady_clock::now();
    llama_pos pos = nPrefixo + n;
    while (!erro && !cancelado(m) && est[2] < maxTokens) {
        const llama_token tok = llama_sampler_sample(amostrador, m->ctx, -1);
        if (llama_vocab_is_eog(m->vocab, tok)) break;
        est[2]++;

        std::string peca(64, '\0');
        int32_t k = llama_token_to_piece(m->vocab, tok, peca.data(), static_cast<int32_t>(peca.size()), 0, false);
        if (k < 0) {  // peça maior que o buffer: -k é o tamanho certo
            peca.resize(static_cast<size_t>(-k));
            k = llama_token_to_piece(m->vocab, tok, peca.data(), static_cast<int32_t>(peca.size()), 0, false);
        }
        if (k > 0) texto.append(peca.data(), static_cast<size_t>(k));
        const size_t completo = prefixo_utf8_completo(texto);
        if (completo > entregue) {
            jbyteArray a = bytes(env, texto.substr(entregue, completo - entregue));
            if (a == nullptr) break;  // OutOfMemoryError pendente: tratado logo abaixo
            env->CallVoidMethod(receptor, pedaco, a);
            env->DeleteLocalRef(a);
            entregue = completo;
        }
        if (env->ExceptionCheck()) break;  // exceção do aoPedaco: nenhuma outra chamada JNI antes de voltar
        if (est[2] >= maxTokens) break;

        llama_batch_ext_clear(lote);
        const int32_t idx = llama_batch_ext_add_token(lote, 0, tok);
        llama_batch_ext_set_pos(lote, idx, &pos);
        llama_batch_ext_set_output_logits(lote, idx, true);
        erro = llama_process(m->ctx, LLAMA_PROCESS_TYPE_DECODE, lote) != 0;
        if (!erro) decodificado = texto.size();
        pos++;
    }
    est[3] = micros_desde(t);

    llama_batch_ext_free(lote);
    llama_sampler_free(amostrador);
    if (env->ExceptionCheck()) return nullptr;  // a exceção pendente sobe para o Kotlin

    est[4] = cancelado(m) ? 1 : 0;
    env->SetLongArrayRegion(estatisticas, 0, 6, est);
    if (erro && !cancelado(m)) {
        __android_log_print(ANDROID_LOG_ERROR, TAG, "llama_process falhou");
        return nullptr;
    }
    // cancelada ou com erro, a seq 0 pode ter parado no meio de um lote: a próxima volta ao estado do prefixo
    // (o último token pode não ter entrado: o texto dele vem no começo do pedaço novo da próxima vez)
    if (conversa && !erro && !cancelado(m) && prefixo_utf8_completo(texto.substr(0, decodificado)) == decodificado) {
        m->vivo = prompt + texto.substr(0, decodificado);
        m->tokensVivos = static_cast<int32_t>(pos);
    }
    // final cortado no meio de um caractere fica de fora, como no receptor
    return bytes(env, texto.substr(0, entregue));
}

/**
 * Deixa o estado de `prefixo` guardado para as próximas gerações: usa o que já está na memória, o do `arquivo`, ou
 * processa, partindo do maior começo guardado que ele continua. Devolve 0 (memória), 1 (arquivo), 2 (processado) ou -1.
 * `estatisticas` = [tokens processados, µs].
 */
extern "C" JNIEXPORT jint JNICALL
Java_com_example_financacelular_ia_llm_MotorLlm_nativePreparar(
        JNIEnv *env, jclass, jlong handle, jlong geracao, jbyteArray prefixoUtf8, jbyteArray arquivoUtf8,
        jlongArray estatisticas) {
    auto *m = reinterpret_cast<Motor *>(handle);
    m->geracao = geracao;
    const auto t = std::chrono::steady_clock::now();
    const std::string prefixo = texto_de(env, prefixoUtf8);
    const std::string arquivo = arquivoUtf8 == nullptr ? std::string() : texto_de(env, arquivoUtf8);
    if (prefixo.empty()) return -1;
    jlong est[2] = {0, 0};
    const auto fim = [&](jint origem) {
        est[1] = micros_desde(t);
        env->SetLongArrayRegion(estatisticas, 0, 2, est);
        return origem;
    };
    for (auto &p : m->prefixos) {
        if (p.texto != prefixo) continue;
        p.uso = ++m->usos;
        if (!arquivo.empty() && access(arquivo.c_str(), F_OK) != 0) gravar_estado(arquivo, p);
        return fim(0);  // a seq 0 não muda: uma conversa em andamento continua
    }

    llama_memory_t memoria = llama_get_memory(m->ctx);
    llama_memory_clear(memoria, true);
    m->vivo.clear();
    // o maior começo guardado que este continua
    Prefixo *base = nullptr;
    for (auto &p : m->prefixos) {
        if (!p.texto.empty() && p.texto.size() < prefixo.size() && prefixo.compare(0, p.texto.size(), p.texto) == 0 &&
            (base == nullptr || p.texto.size() > base->texto.size())) {
            base = &p;
        }
    }
    if (!arquivo.empty()) {
        Prefixo lido;
        if (ler_estado(arquivo, prefixo.size(), lido)) {
            if (llama_state_seq_set_data(m->ctx, lido.estado.data(), lido.estado.size(), 0) != 0) {
                lido.texto = prefixo;
                lido.uso = ++m->usos;
                if (base != nullptr) base->uso = ++m->usos;
                *lugar(m, base) = std::move(lido);
                return fim(1);
            }
            __android_log_print(ANDROID_LOG_WARN, TAG, "estado gravado não restaurou: processa de novo");
            llama_memory_clear(memoria, true);
        }
    }

    int32_t pos = 0;
    if (base != nullptr) {
        if (llama_state_seq_set_data(m->ctx, base->estado.data(), base->estado.size(), 0) != 0) {
            pos = base->tokens;
            base->uso = ++m->usos;
        } else {
            llama_memory_clear(memoria, true);
            base->texto.clear();
            base = nullptr;
        }
    }
    const std::vector<llama_token> tokens =
        tokenizar(m->vocab, base == nullptr ? prefixo : prefixo.substr(base->texto.size()), base == nullptr);
    const auto n = static_cast<int32_t>(tokens.size());
    if (n <= 0 || static_cast<int64_t>(pos) + n >= static_cast<int64_t>(llama_n_ctx(m->ctx))) return fim(-1);
    llama_batch_ext *lote = llama_batch_ext_init(m->ctx);
    const bool erro = processar(m->ctx, lote, tokens, pos, false);
    llama_batch_ext_free(lote);
    if (erro || cancelado(m)) return fim(-1);
    est[0] = n;

    Prefixo *p = lugar(m, base);
    p->estado.resize(llama_state_seq_get_size(m->ctx, 0));
    p->estado.resize(llama_state_seq_get_data(m->ctx, p->estado.data(), p->estado.size(), 0));
    p->texto = p->estado.empty() ? std::string() : prefixo;
    p->tokens = pos + n;
    p->uso = ++m->usos;
    if (!arquivo.empty() && !p->texto.empty()) gravar_estado(arquivo, *p);
    __android_log_print(ANDROID_LOG_INFO, TAG, "começo de %d tokens preparado (%d processados)", p->tokens, n);
    return fim(2);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_financacelular_ia_llm_MotorLlm_nativeLiberar(JNIEnv *, jclass, jlong handle) {
    auto *m = reinterpret_cast<Motor *>(handle);
    llama_free(m->ctx);
    llama_model_free(m->model);
    delete m;
}
