package com.example.financacelular.ui

import com.example.financacelular.ia.Atalhos
import com.example.financacelular.ia.ErroDaIa
import com.example.financacelular.ia.GastoPedido
import com.example.financacelular.ia.Mensagem
import com.example.financacelular.ia.Perguntas
import com.example.financacelular.ia.Sugestoes
import com.example.financacelular.data.TipoTransacao
import com.example.financacelular.ia.llm.AssistenteConversa
import com.example.financacelular.ia.llm.ChamadaCinco
import com.example.financacelular.ia.llm.EventoConversa
import com.example.financacelular.ia.llm.TrocaCinco
import com.example.financacelular.ia.llm.textoDaConsulta
import com.example.financacelular.ia.llm.AssistenteLlm
import com.example.financacelular.ia.llm.DadosDaConversa
import com.example.financacelular.ia.llm.EventoResposta
import com.example.financacelular.ia.llm.Fato
import com.example.financacelular.ia.llm.Troca
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.coroutines.CoroutineContext

/** A resposta que está sendo gerada: a consulta que o app está fazendo e a frase ainda não conferida. */
data class Andamento(val consultando: String? = null, val parcial: String = "")

/**
 * Conversa da aba Assistente. Com a IA avançada pronta, as frases verificadas do [AssistenteLlm] vão sendo anexadas à mesma
 * mensagem de resposta; sem ela (ou se falhar antes de mostrar algo), responde o [sistemaAtual]. Só uma pergunta por vez.
 * O histórico (pergunta, plano) das 2 últimas trocas, que o modelo do contrato atual recebe, e a [Troca] completa das
 * 4 últimas ficam só em memória.
 *
 * Com o modelo do contrato 5, responde o [AssistenteConversa]: a conversa inteira vai com cada pergunta e os atalhos
 * ficam só como reserva, quando não há modelo ou ele falha antes de mostrar algo.
 */
class ConversaDoAssistente(
    private val scope: CoroutineScope,
    /** null = IA avançada indisponível agora (sem modelo, sem suporte ou falha ao carregar). */
    private val llm: suspend () -> AssistenteLlm?,
    private val dados: () -> DadosDaConversa?,
    private val sistemaAtual: suspend (String) -> Pair<String, List<String>>,
    private val textoNaoEntendi: String,
    private val contexto: CoroutineContext = Dispatchers.Default,
    /** Nome que a pessoa informou, para o cumprimento; vazio = sem nome. */
    private val nome: () -> String = { "" },
    /** null = não há modelo do contrato 5 pronto. */
    private val conversaCinco: suspend () -> AssistenteConversa? = { null },
) {
    private val _conversa = MutableStateFlow<List<Mensagem>>(emptyList())
    val conversa: StateFlow<List<Mensagem>> = _conversa
    private val _sugestoes = MutableStateFlow(Perguntas.SUGESTOES_INICIAIS)
    val sugestoes: StateFlow<List<String>> = _sugestoes
    private val _pensando = MutableStateFlow(false)
    val pensando: StateFlow<Boolean> = _pensando
    private val _andamento = MutableStateFlow<Andamento?>(null)
    val andamento: StateFlow<Andamento?> = _andamento
    private val _opcoes = MutableStateFlow<List<String>>(emptyList())
    /** Respostas prontas quando a IA perguntou o que faltava. */
    val opcoes: StateFlow<List<String>> = _opcoes
    /** A conversa do contrato 5, como o modelo a vê. */
    private val trocas = ArrayList<TrocaCinco>()
    private var resposta: Job? = null
    /** Muda a cada pergunta e ao parar: uma resposta cancelada não mexe no estado da seguinte. */
    private var vez = 0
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
        _opcoes.value = emptyList()
        val minha = ++vez
        resposta = scope.launch {
            try {
                var fatos = emptyList<Fato>()
                val fim = responder(pergunta) { fatos = it }
                lembrar(pergunta, fim?.planoJson, fatos)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                colocar(textoNaoEntendi, anexar = false)
            } finally {
                if (minha == vez) {
                    _pensando.value = false
                    _andamento.value = null
                }
            }
        }
    }

    /** Interrompe a resposta em andamento; o que já apareceu fica. */
    fun parar() {
        vez++
        resposta?.cancel()
        _pensando.value = false
        _andamento.value = null
    }

    fun novaConversa() {
        parar()
        _conversa.value = emptyList()
        _opcoes.value = emptyList()
        _sugestoes.value = Perguntas.SUGESTOES_INICIAIS
        trocas.clear()
        memoria.clear()
        historico.clear()
        gastoPendente = null
    }

    /** As sugestões da conversa vazia, conforme os dados da pessoa. */
    fun sugestoesIniciais(): List<String> = runCatching {
        dados()?.let { Sugestoes.doContexto(null, Perguntas.SUGESTOES_INICIAIS, it) }
    }.getOrNull() ?: Perguntas.SUGESTOES_INICIAIS

    /** Responde pelo contrato 5; false = não há modelo dele, ou falhou antes de mostrar algo. */
    private suspend fun responderComConversa(pergunta: String): Boolean {
        var mostrou = false
        var gasto: GastoPedido? = null
        val tentou = ArrayList<String>()
        try {
            val assistente = conversaCinco() ?: return false
            val d = dados() ?: return false
            _andamento.value = Andamento()
            fun andando(mudar: (Andamento) -> Andamento) {
                _andamento.value = mudar(_andamento.value ?: Andamento())
            }
            assistente.responder(pergunta, trocas.toList(), d).flowOn(contexto).collect { evento ->
                when (evento) {
                    is EventoConversa.Frase -> {
                        colocar(evento.texto, anexar = mostrou, novaLinha = evento.novaLinha)
                        mostrou = true
                        andando { it.copy(consultando = null) }
                    }
                    is EventoConversa.Parcial -> andando { it.copy(parcial = evento.texto) }
                    is EventoConversa.Consultando -> {
                        tentou += emTexto(evento.chamada)
                        andando { it.copy(consultando = textoDaConsulta(evento.chamada)) }
                    }
                    is EventoConversa.RegistrarGasto -> {
                        tentou += emTexto(evento.chamada)
                        gasto = gastoDaChamada(evento.chamada, d)
                    }
                    is EventoConversa.Fim -> {
                        repeat(minOf(evento.descartadas, trocas.size)) { trocas.removeAt(0) }
                        trocas += evento.troca
                        _opcoes.value = evento.opcoes
                        if (mostrou) alterarResposta { it.copy(fontes = evento.fatos) }
                    }
                    EventoConversa.UsarSistemaAtual -> Unit
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            // como na IA anterior: o que já saiu fica; senão responde a reserva
        }
        gasto?.let { g ->
            if (mostrou) alterarResposta { it.copy(gasto = g) } else _conversa.value = _conversa.value + Mensagem(false, "", g)
            mostrou = true
        }
        if (mostrou) alterarResposta { it.copy(tentou = tentou.distinct()) }
        return mostrou
    }

    private fun emTexto(c: ChamadaCinco) = (listOf(c.funcao) + c.args.map { "${it.key}=${it.value}" }).joinToString(" ")

    /** Marca a resposta [indice] com "Não era isso" e devolve o que guardar; null = não é resposta ou já foi marcada. */
    fun marcarErro(indice: Int): ErroDaIa? {
        val lista = _conversa.value
        val m = lista.getOrNull(indice)?.takeUnless { it.deUsuario || it.marcada } ?: return null
        val perguntas = lista.take(indice).filter { it.deUsuario }.map { it.texto }
        val pergunta = perguntas.lastOrNull() ?: return null
        _conversa.value = lista.toMutableList().also { it[indice] = m.copy(marcada = true) }
        return ErroDaIa(pergunta, m.texto, m.tentou, perguntas.dropLast(1).takeLast(PERGUNTAS_ANTERIORES))
    }

    private fun alterarResposta(mudar: (Mensagem) -> Mensagem) {
        val lista = _conversa.value
        val ultima = lista.lastOrNull()?.takeUnless { it.deUsuario } ?: return
        _conversa.value = lista.dropLast(1) + mudar(ultima)
    }

    private fun gastoDaChamada(c: ChamadaCinco, d: DadosDaConversa) = GastoPedido(
        descricao = c.args["descricao"].orEmpty(),
        valorCentavos = c.args["valor"]?.toBigDecimalOrNull()?.movePointRight(2)?.toLong(),
        data = c.args["data"]?.let { quando ->
            when (quando) {
                "hoje" -> d.hoje
                "ontem" -> d.hoje.minusDays(1)
                else -> runCatching { LocalDate.parse(quando) }.getOrNull()
            }
        },
        categoriaId = c.args["categoria"]?.let { nome ->
            d.categorias.firstOrNull { it.nome == nome && it.tipo == TipoTransacao.DESPESA }?.id
        },
    )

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
        if (responderComConversa(pergunta)) return null
        // Falha ao ler os dados não derruba a pergunta: segue o caminho normal, que trata o erro
        val atalho = runCatching {
            dados()?.let { d ->
                pendente?.let { Atalhos.completar(it, pergunta, d.categorias, d.hoje) }
                    ?: Atalhos.responder(pergunta, d.transacoes, d.categorias, d.mesAtual, d.hoje, nome(), (0..99).random())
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
    private fun colocar(texto: String, anexar: Boolean, novaLinha: Boolean = false) {
        if (!anexar) {
            _conversa.value = _conversa.value + Mensagem(false, texto)
            return
        }
        val entre = if (novaLinha) "\n" else " "
        alterarResposta { it.copy(texto = it.texto + entre + texto) }
    }

    private companion object {
        const val TROCAS_NA_MEMORIA = 4
        const val PERGUNTAS_ANTERIORES = 3
    }
}
