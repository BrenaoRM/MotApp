package com.example.financacelular.ui

import com.example.financacelular.ia.Atalhos
import com.example.financacelular.ia.GastoPedido
import com.example.financacelular.ia.Mensagem
import com.example.financacelular.ia.Perguntas
import com.example.financacelular.ia.llm.AssistenteLlm
import com.example.financacelular.ia.llm.DadosDaConversa
import com.example.financacelular.ia.llm.EventoResposta
import com.example.financacelular.ia.llm.Fato
import com.example.financacelular.ia.llm.Troca
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlin.coroutines.CoroutineContext

/**
 * Conversa da aba Assistente. Com a IA avançada pronta, as frases verificadas do [AssistenteLlm] vão sendo anexadas à mesma
 * mensagem de resposta; sem ela (ou se falhar antes de mostrar algo), responde o [sistemaAtual]. Só uma pergunta por vez.
 * O histórico (pergunta, plano) das 2 últimas trocas, que o modelo do contrato atual recebe, e a [Troca] completa das
 * 4 últimas ficam só em memória.
 */
class ConversaDoAssistente(
    private val scope: CoroutineScope,
    /** null = IA avançada indisponível agora (sem modelo, sem suporte ou falha ao carregar). */
    private val llm: suspend () -> AssistenteLlm?,
    private val dados: () -> DadosDaConversa?,
    private val sistemaAtual: suspend (String) -> Pair<String, List<String>>,
    private val textoNaoEntendi: String,
    private val contexto: CoroutineContext = Dispatchers.Default,
) {
    private val _conversa = MutableStateFlow<List<Mensagem>>(emptyList())
    val conversa: StateFlow<List<Mensagem>> = _conversa
    private val _sugestoes = MutableStateFlow(Perguntas.SUGESTOES_INICIAIS)
    val sugestoes: StateFlow<List<String>> = _sugestoes
    private val _pensando = MutableStateFlow(false)
    val pensando: StateFlow<Boolean> = _pensando
    private val historico = ArrayList<Pair<String, String>>()
    /** Gasto pedido sem valor: a próxima mensagem pode completá-lo. */
    private var gastoPendente: GastoPedido? = null

    /** Conversa recente com respostas e números, para a IA que conversa (etapa 3); o modelo atual ainda não a recebe. */
    private val memoria = ArrayList<Troca>()

    internal fun historicoParaTeste(): List<Pair<String, String>> = historico.toList()

    internal fun memoriaParaTeste(): List<Troca> = memoria.toList()

    fun perguntar(texto: String) {
        val pergunta = texto.trim()
        if (pergunta.isEmpty() || _pensando.value) return
        _conversa.value = _conversa.value + Mensagem(true, pergunta)
        _pensando.value = true
        scope.launch {
            try {
                var fatos = emptyList<Fato>()
                val fim = responder(pergunta) { fatos = it }
                lembrar(pergunta, fim?.planoJson, fatos)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                colocar(textoNaoEntendi, anexar = false)
            } finally {
                _pensando.value = false
            }
        }
    }

    /** Marca o cartão da mensagem [indice] como gravado; false = não há gasto ali ou ele já foi gravado. */
    fun marcarRegistrado(indice: Int, gravado: GastoPedido): Boolean {
        val m = _conversa.value.getOrNull(indice)
        if (m?.gasto == null || m.registrado) return false
        _conversa.value = _conversa.value.toMutableList().also { it[indice] = m.copy(gasto = gravado, registrado = true) }
        return true
    }

    /** [planoJson] nulo = a resposta veio de outro caminho ou o modelo parou no meio. */
    private fun lembrar(pergunta: String, planoJson: String?, fatos: List<Fato>) {
        val resposta = _conversa.value.lastOrNull()?.takeUnless { it.deUsuario } ?: return
        memoria += Troca(pergunta, resposta.texto, planoJson, fatos)
        while (memoria.size > TROCAS_NA_MEMORIA) memoria.removeAt(0)
    }

    /** Devolve como o modelo terminou a resposta, se foi ele quem respondeu até o fim. */
    private suspend fun responder(pergunta: String, aoCalcular: (List<Fato>) -> Unit): EventoResposta.Fim? {
        // Vale só para a mensagem seguinte ao pedido
        val pendente = gastoPendente
        gastoPendente = null
        // Falha ao ler os dados não derruba a pergunta: segue o caminho normal, que trata o erro
        val atalho = runCatching {
            dados()?.let { d ->
                pendente?.let { Atalhos.completar(it, pergunta, d.categorias, d.hoje) }
                    ?: Atalhos.responder(pergunta, d.transacoes, d.categorias, d.mesAtual, d.hoje)
            }
        }.getOrNull()
        // A recusa da regra não vale antes da IA avançada ler a pergunta: ela entende o que a lista de palavras não pega
        if (atalho != null && !atalho.recusa) {
            gastoPendente = atalho.gasto?.takeIf { it.valorCentavos == null }
            _conversa.value = _conversa.value + Mensagem(false, atalho.texto, atalho.gasto)
            return null
        }
        var mostrou = false
        var fim: EventoResposta.Fim? = null
        try {
            val assistente = llm()
            val d = dados()
            if (assistente != null && d != null) {
                assistente.responder(pergunta, historico.toList(), d, aoCalcular, memoria.toList()).flowOn(contexto).collect { evento ->
                    when (evento) {
                        is EventoResposta.Frase -> {
                            colocar(evento.texto, anexar = mostrou)
                            mostrou = true
                        }
                        is EventoResposta.Fim -> if (mostrou) {
                            fim = evento
                            historico += pergunta to evento.planoJson
                            while (historico.size > 2) historico.removeAt(0)
                            _sugestoes.value = evento.sugestoes
                        }
                        EventoResposta.UsarSistemaAtual -> Unit
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            // Exception ou Error (UnsatisfiedLinkError, OutOfMemoryError, E/S): o que já saiu fica; senão responde o sistema atual
        }
        if (mostrou) return fim
        if (atalho != null) {
            colocar(atalho.texto, anexar = false)
            return null
        }
        val (texto, sugestoes) = sistemaAtual(pergunta)
        colocar(texto, anexar = false)
        _sugestoes.value = sugestoes
        return null
    }

    /** [anexar] = a resposta desta pergunta já existe (é a última mensagem): a frase entra no fim dela. */
    private fun colocar(texto: String, anexar: Boolean) {
        val lista = _conversa.value
        _conversa.value =
            if (anexar) lista.dropLast(1) + Mensagem(false, lista.last().texto + " " + texto) else lista + Mensagem(false, texto)
    }

    private companion object {
        const val TROCAS_NA_MEMORIA = 4
    }
}
