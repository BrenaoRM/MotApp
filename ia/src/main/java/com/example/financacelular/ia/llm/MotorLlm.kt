package com.example.financacelular.ia.llm

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.util.concurrent.CancellationException
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

interface MotorDeTexto {
    /**
     * Bloqueante; chamar fora da Main. aoPedaco recebe só UTF-8 completo. Para quando a coroutine for cancelada.
     * `prefixo`: início fixo do prompt cujo processamento fica guardado entre gerações ("" = sem cache).
     */
    suspend fun gerar(prompt: String, gramatica: String?, maxTokens: Int, prefixo: String = "", aoPedaco: (String) -> Unit): String

    /**
     * Como [gerar], dentro de uma conversa: o que já foi processado continua valendo quando o prompt só acrescenta ao
     * anterior, a amostragem é a de conversa e a [gramatica] só vale depois que o modelo abre uma chamada de função.
     */
    suspend fun continuar(prompt: String, gramatica: String?, maxTokens: Int, prefixo: String, aoPedaco: (String) -> Unit): String =
        gerar(prompt, gramatica, maxTokens, prefixo, aoPedaco)

    /**
     * Processa um começo de conversa e guarda o estado, aproveitando o de um começo menor ou o gravado no [arquivo]
     * (que é escrito quando foi preciso processar). Sem isso, a primeira geração processa o começo inteiro.
     */
    suspend fun preparar(prefixo: String, arquivo: File?) {}

    fun liberar()

    /** Como [liberar], mas só volta quando a memória do modelo já foi devolvida: para abrir outro em seguida. */
    suspend fun liberarEEsperar() = liberar()
}

/** De onde veio o estado do último [MotorDeTexto.preparar] e quanto custou. */
data class Preparo(val origem: Origem, val tokensProcessados: Long, val micros: Long) {
    enum class Origem { MEMORIA, ARQUIVO, PROCESSADO }
}

/** Tokens e tempos da última geração (prompt processado, sem o prefixo que veio do cache, e tokens gerados). */
data class EstatisticasGeracao(
    val tokensPrompt: Long,
    val microsPrompt: Long,
    val tokensGerados: Long,
    val microsGeracao: Long,
    val tokensDoCache: Long,
)

/**
 * llama.cpp via JNI (libmotor_llm.so), KV cache em q8_0. [gerar] com gramática é guloso; [continuar] é o da conversa. Guarda o estado depois dos dois últimos
 * prefixos usados (plano e resposta), então só o resto do prompt é processado. As gerações rodam uma de cada vez numa
 * thread própria; [liberar] entra na mesma fila, então nunca solta o modelo no meio de uma geração.
 *
 * `aoPedaco` roda nessa thread interna, não no dispatcher de quem chamou: para mexer na UI, trocar para a Main.
 * Sem [liberar], a thread e o modelo (1–3 GB) ficam presos até o processo morrer; quem carrega é dono do ciclo de vida.
 */
class MotorLlm private constructor(handle: Long) : MotorDeTexto {
    private val trava = Any()
    private var handle = handle // 0 depois de liberar; lido e zerado só com `trava`
    private val geracoes = AtomicLong(0)
    private val emAndamento = AtomicLong(0) // id da geração que está no llama.cpp agora (0 = nenhuma)
    private val fila = Executors.newSingleThreadExecutor { r -> Thread(null, r, "MotorLlm", 8L shl 20) }

    private val solto = CompletableDeferred<Unit>()

    @Volatile
    private var liberado = false

    @Volatile
    var ultimaGeracao: EstatisticasGeracao? = null
        private set

    @Volatile
    var ultimoPreparo: Preparo? = null
        private set

    override suspend fun gerar(prompt: String, gramatica: String?, maxTokens: Int, prefixo: String, aoPedaco: (String) -> Unit) =
        executar(prompt, gramatica, maxTokens, prefixo, conversa = false, aoPedaco)

    override suspend fun continuar(prompt: String, gramatica: String?, maxTokens: Int, prefixo: String, aoPedaco: (String) -> Unit) =
        executar(prompt, gramatica, maxTokens, prefixo, conversa = true, aoPedaco)

    private suspend fun executar(
        prompt: String, gramatica: String?, maxTokens: Int, prefixo: String, conversa: Boolean, aoPedaco: (String) -> Unit,
    ): String {
        // resto nunca vazio: a geração precisa dos logits do último token processado
        require(prefixo.isEmpty() || (prompt.length > prefixo.length && prompt.startsWith(prefixo))) { "prefixo não é início do prompt" }
        val tamanhoPrefixo = prefixo.toByteArray().size
        return naFila { h, id ->
            val est = LongArray(6)
            val resultado = runCatching {
                nativeGerar(
                    h, id, prompt.toByteArray(), tamanhoPrefixo, gramatica?.toByteArray(), maxTokens, Receptor(aoPedaco),
                    est, conversa,
                )
            }
            ultimaGeracao = EstatisticasGeracao(est[0], est[1], est[2], est[3], est[5])
            val bytes = resultado.getOrThrow()
            // parou por cancelamento: nunca devolve o texto cortado como se tivesse terminado
            if (est[4] != 0L) throw CancellationException("geração cancelada")
            String(checkNotNull(bytes) { "falha na geração do llama.cpp" }, Charsets.UTF_8)
        }
    }

    override suspend fun preparar(prefixo: String, arquivo: File?) {
        naFila { h, id ->
            val est = LongArray(2)
            val origem = nativePreparar(h, id, prefixo.toByteArray(), arquivo?.absolutePath?.toByteArray(), est)
            check(origem >= 0) { "não foi possível preparar o começo da conversa" }
            ultimoPreparo = Preparo(Preparo.Origem.entries[origem], est[0], est[1])
        }
    }

    /** Roda [trabalho] (handle, id) na thread do motor, uma tarefa por vez, cancelável pela coroutine. */
    private suspend fun <T> naFila(trabalho: (Long, Long) -> T): T = suspendCancellableCoroutine { cont ->
        val tarefa = fun(id: Long) = Runnable {
            val h = synchronized(trava) { handle }
            if (h == 0L) {
                cont.resumeWithException(IllegalStateException("MotorLlm já liberado"))
                return@Runnable
            }
            // marca antes de olhar isActive: ou o cancelamento vê este id, ou esta tarefa vê o cancelamento
            emAndamento.set(id)
            try {
                if (!cont.isActive) return@Runnable
                val resultado = runCatching { trabalho(h, id) }
                if (liberado) cont.resumeWithException(IllegalStateException("MotorLlm liberado durante a geração"))
                else cont.resumeWith(resultado)
            } finally {
                emAndamento.set(0)
            }
        }
        // id e lugar na fila juntos: a ordem dos ids é a ordem de execução
        val id = synchronized(trava) {
            val id = geracoes.incrementAndGet()
            try {
                fila.execute(tarefa(id))
            } catch (_: RejectedExecutionException) {
                cont.resumeWithException(IllegalStateException("MotorLlm já liberado"))
                return@suspendCancellableCoroutine
            }
            id
        }
        cont.invokeOnCancellation { cancelar(id) }
    }

    /** Cancela só a geração `id`, e só se ela já estiver no llama.cpp (na fila, a própria tarefa vê o cancelamento e não roda). */
    private fun cancelar(id: Long) = synchronized(trava) {
        if (handle != 0L && emAndamento.get() == id) nativeCancelar(handle, id)
    }

    /** Cancela o que estiver gerando e solta o modelo assim que a geração atual parar. Pode chamar mais de uma vez. */
    override fun liberar() {
        synchronized(trava) {
            if (liberado) return
            liberado = true
            if (handle != 0L) nativeCancelar(handle, Long.MAX_VALUE)
            fila.execute {
                val h = synchronized(trava) { handle.also { handle = 0L } }
                try {
                    if (h != 0L) nativeLiberar(h)
                } finally {
                    solto.complete(Unit)
                }
            }
            fila.shutdown()
        }
    }

    override suspend fun liberarEEsperar() {
        liberar()
        solto.await()
    }

    /** Chamado pelo JNI a cada pedaço de UTF-8 completo. */
    private class Receptor(private val aoPedaco: (String) -> Unit) {
        @Suppress("unused")
        fun pedaco(bytes: ByteArray) = aoPedaco(String(bytes, Charsets.UTF_8))
    }

    companion object {
        /**
         * Abre o GGUF (leva segundos: chamar fora da Main). null se o arquivo não abrir ou a CPU não tiver dotprod/fp16.
         * `kvQuantizado` = false deixa o KV cache em f16 (só para comparar).
         * `adaptador` = ajuste LoRA aplicado sobre o modelo; se ele não abrir, nada é carregado (a base sozinha não serve).
         */
        fun carregar(
            caminho: String, adaptador: String? = null, threads: Int = 4, contexto: Int = 2048, kvQuantizado: Boolean = true,
        ): MotorLlm? {
            System.loadLibrary("motor_llm")
            val h = nativeCarregar(caminho, adaptador, threads, contexto, kvQuantizado)
            return if (h == 0L) null else MotorLlm(h)
        }

        @JvmStatic private external fun nativeCarregar(
            caminho: String, adaptador: String?, threads: Int, contexto: Int, kvQuantizado: Boolean,
        ): Long

        @JvmStatic private external fun nativeCancelar(handle: Long, geracao: Long)

        @JvmStatic private external fun nativeGerar(
            handle: Long,
            geracao: Long,
            prompt: ByteArray,
            tamanhoPrefixo: Int,
            gramatica: ByteArray?,
            maxTokens: Int,
            receptor: Any,
            estatisticas: LongArray,
            conversa: Boolean,
        ): ByteArray?

        @JvmStatic private external fun nativePreparar(
            handle: Long, geracao: Long, prefixo: ByteArray, arquivo: ByteArray?, estatisticas: LongArray,
        ): Int

        @JvmStatic private external fun nativeLiberar(handle: Long)
    }
}
