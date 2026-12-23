package com.example.financacelular.telas.assistente

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import com.example.financacelular.BuildConfig
import com.example.financacelular.conteiner.MesSelecionado
import com.example.financacelular.conteiner.fabrica
import com.example.financacelular.data.repositorios.Repositorios
import com.example.financacelular.data.sugerirPelaDescricao
import com.example.financacelular.dominio.importacao.ModeloDeExtrato
import com.example.financacelular.dominio.importacao.escolherSugestao
import com.example.financacelular.dominio.modelo.CartaoEntity
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.DespesaRecorrente
import com.example.financacelular.dominio.modelo.Orcamento
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao
import com.example.financacelular.ia.calculos.AnaliseCompleta
import com.example.financacelular.ia.calculos.AnaliseDoAssistente
import com.example.financacelular.ia.calculos.DadosDaConversa
import com.example.financacelular.ia.calculos.EstadoAssistente
import com.example.financacelular.ia.calculos.Perguntas
import com.example.financacelular.ia.calculos.RespondedorDePerguntas
import com.example.financacelular.ia.conversa.Andamento
import com.example.financacelular.ia.conversa.ConversaDoAssistente
import com.example.financacelular.ia.conversa.ErrosDaIa
import com.example.financacelular.ia.conversa.GastoPedido
import com.example.financacelular.ia.conversa.Mensagem
import com.example.financacelular.ia.conversa.ModeloDaConversa
import com.example.financacelular.ia.conversa.MotorDaConversa
import com.example.financacelular.telas.comum.ERRO_AO_EXCLUIR
import com.example.financacelular.telas.comum.ERRO_AO_SALVAR
import com.example.financacelular.telas.comum.gravar
import com.example.financacelular.telas.comum.tentarGravar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

/**
 * Aba Assistente: análise (atípicos + recomendações) e conversa. Todo cálculo de IA roda em `Dispatchers.Default`.
 * A conversa fica só em memória: só é gravado, no aparelho, o que a pessoa marca com "Não era isso" ([ErrosDaIa]).
 */
class AssistenteViewModel(
    private val dados: Repositorios,
    mes: MesSelecionado,
    private val classificador: () -> ModeloDeExtrato,
    /** Abre o modelo de linguagem para o escopo dado; quem cria o ViewModel decide qual. */
    criarModelo: (CoroutineScope) -> ModeloDaConversa,
    private val errosDaIa: () -> ErrosDaIa,
    private val lerNome: () -> String
) : ViewModel() {
    private class Entradas(
        val transacoes: List<Transacao>,
        val categorias: List<Categoria>,
        val recorrentes: List<DespesaRecorrente>,
        val orcamentos: List<Orcamento>,
        val dispensados: Set<Long>,
        val mes: YearMonth,
    )

    /** Entradas e análise da mesma rodada, trocadas juntas para o chat nunca ler um par misturado. */
    @Volatile private var ultima: Pair<Entradas, AnaliseCompleta>? = null

    private val categoriasCompartilhadas = dados.categorias.listarCategorias().distinctUntilChanged()
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(5000), replay = 1)

    val categorias: StateFlow<List<Categoria>> = categoriasCompartilhadas
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val cartoes: StateFlow<List<CartaoEntity>> = dados.cartoes.listarTodosCartoes()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    // só a IA lê, pelo valor atual: precisam estar carregados mesmo sem tela coletando
    private val metas = dados.planejamento.listarMetas().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val investimentos = dados.planejamento.listarInvestimentos().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val afazeres = dados.agenda.listarAfazeres().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val estado: StateFlow<EstadoAssistente> = combine(
        dados.lancamentos.listarTransacoes().distinctUntilChanged(),
        categoriasCompartilhadas,
        dados.recorrentes.listarRecorrentes().distinctUntilChanged(),
        dados.planejamento.listarHistoricoOrcamentos("9999-12").distinctUntilChanged(),
        dados.lancamentos.listarAlertasDispensados().distinctUntilChanged(),
        mes.mes,
    ) { valores ->
        @Suppress("UNCHECKED_CAST")
        Entradas(
            valores[0] as List<Transacao>, valores[1] as List<Categoria>, valores[2] as List<DespesaRecorrente>,
            valores[3] as List<Orcamento>, (valores[4] as List<Long>).toSet(), valores[5] as YearMonth,
        )
    }.mapLatest { e ->
        val resultado = withContext(Dispatchers.Default) {
            AnaliseDoAssistente.analisar(
                e.transacoes, e.categorias, e.recorrentes, e.orcamentos, e.dispensados, e.mes, LocalDate.now(),
            )
        }
        ultima = e to resultado
        resultado.estado
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), EstadoAssistente.Carregando)

    /** "Está certo": o alerta não volta (fica gravado no banco). */
    fun dispensar(transacaoId: Long, aoErro: (String) -> Unit) {
        gravar(ERRO_AO_SALVAR, aoErro) { dados.lancamentos.dispensarAlerta(transacaoId) }
    }

    fun transacao(id: Long): Transacao? = ultima?.first?.transacoes?.firstOrNull { it.id == id }

    fun atualizar(transacao: Transacao, aoErro: (String) -> Unit) {
        if (transacao.id < 0) return
        gravar(ERRO_AO_SALVAR, aoErro) { dados.lancamentos.atualizarTransacao(transacao) }
    }

    fun excluir(transacao: Transacao, aoErro: (String) -> Unit) {
        if (transacao.id < 0) return
        gravar(ERRO_AO_EXCLUIR, aoErro) { dados.lancamentos.excluirTransacao(transacao) }
    }

    // ---------------------------------------------------------------- perguntas

    private val modeloDaConversa = criarModelo(viewModelScope)
    private val conversaDoAssistente = ConversaDoAssistente(
        scope = viewModelScope,
        llm = modeloDaConversa::assistenteLlm,
        dados = ::dadosDaConversa,
        sistemaAtual = ::responder,
        textoNaoEntendi = TEXTO_NAO_ENTENDI,
        nome = ::nomeDaPessoa,
        conversaCinco = modeloDaConversa::assistenteConversa,
    )
    val conversa: StateFlow<List<Mensagem>> = conversaDoAssistente.conversa
    val pensando: StateFlow<Boolean> = conversaDoAssistente.pensando
    val andamento: StateFlow<Andamento?> = conversaDoAssistente.andamento
    val opcoes: StateFlow<List<String>> = conversaDoAssistente.opcoes

    fun perguntar(texto: String) = conversaDoAssistente.perguntar(texto)

    fun parar() = conversaDoAssistente.parar()

    fun novaConversa() = conversaDoAssistente.novaConversa()

    /** "Não era isso" na resposta [indice]: guarda no aparelho a pergunta e o que a IA tentou. */
    fun naoEraIsso(indice: Int, queria: String) {
        val erro = conversaDoAssistente.marcarErro(indice) ?: return
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                errosDaIa().guardar(erro.copy(queria = queria, data = LocalDate.now().toString(), versao = BuildConfig.VERSION_NAME))
            }
        }
    }

    fun sugestoesIniciais(): List<String> = conversaDoAssistente.sugestoesIniciais()

    fun nomeDaPessoa(): String = lerNome()

    /** Categoria para um gasto anotado no chat: a usada antes nessa descrição ou, sem ela, a da IA. */
    suspend fun categoriaDoGasto(descricao: String): Categoria? {
        if (descricao.isBlank()) return null
        val memoria = dados.categorias.sugerirCategoria(descricao, TipoTransacao.DESPESA)
        val pelaDescricao = sugerirPelaDescricao(dados, descricao, TipoTransacao.DESPESA, classificador)
        return escolherSugestao(memoria, pelaDescricao, categorias.value, null)
    }

    /** Grava o gasto confirmado no chat, uma vez só. Se o banco recusar, o cartão volta a oferecer "Registrar". */
    fun registrarGasto(indice: Int, transacao: Transacao, aoErro: (String) -> Unit) {
        val gravado = GastoPedido(transacao.descricao.orEmpty(), transacao.valorCentavos)
        val original = conversaDoAssistente.marcarRegistrado(indice, gravado) ?: return
        val mes = String.format(Locale.ROOT, "%04d-%02d", transacao.data.year, transacao.data.monthValue)
        viewModelScope.launch {
            val gravou = tentarGravar(ERRO_AO_SALVAR, aoErro) {
                dados.lancamentos.salvarTransacao(transacao.copy(anoMes = transacao.anoMes ?: mes))
            }
            if (!gravou) conversaDoAssistente.desmarcarRegistrado(indice, original)
        }
    }

    /** Carrega o modelo ao abrir o chat, para a primeira pergunta não esperar por isso. */
    fun prepararModelo() {
        viewModelScope.launch {
            modeloDaConversa.preparar {
                estado.first { ultima != null }
                // com uma conversa em andamento, preparar de novo jogaria fora o que o motor já processou dela
                if (conversa.value.isNotEmpty()) null else dadosDaConversa()
            }
        }
    }

    private fun dadosDaConversa(): DadosDaConversa? {
        val (e, analise) = ultima ?: return null
        val pronto = analise.estado as? EstadoAssistente.Pronto
        return DadosDaConversa(
            e.transacoes, e.categorias, e.recorrentes, e.orcamentos,
            // na conversa "este mês" e "mês passado" são os de hoje, não o mês que está aberto na tela
            pronto?.recomendacoes.orEmpty(), analise.atipicos, YearMonth.from(LocalDate.now()), LocalDate.now(), cartoes.value,
            metas.value, investimentos.value, afazeres.value, nomeDaPessoa(),
        )
    }

    override fun onCleared() {
        modeloDaConversa.encerrar()
    }

    /** Sem a IA avançada (ou quando ela falha), só as perguntas prontas têm resposta. */
    private suspend fun responder(texto: String): Pair<String, List<String>> {
        val (e, analiseAtual) = ultima ?: return TEXTO_NAO_ENTENDI to Perguntas.SUGESTOES_INICIAIS
        val entendida = Perguntas.pronta(texto, e.mes)
        if (entendida == null) {
            return Perguntas.textoSemResposta(modeloDaConversa.temModelo()) to Perguntas.SUGESTOES_INICIAIS
        }
        val pronto = analiseAtual.estado as? EstadoAssistente.Pronto
        val r = RespondedorDePerguntas.responderEmSegundoPlano(
            entendida, e.transacoes, e.categorias, e.recorrentes, e.orcamentos,
            pronto?.recomendacoes.orEmpty(), analiseAtual.atipicos, LocalDate.now(),
        )
        return r.texto to r.sugestoes
    }

    companion object {
        val Fabrica = fabrica {
            val app = checkNotNull(this[APPLICATION_KEY])
            AssistenteViewModel(
                it.dados, it.mes, it::classificador,
                criarModelo = { escopo -> MotorDaConversa(app, escopo, BuildConfig.VERSION_CODE) },
                errosDaIa = { ErrosDaIa.doApp(app) },
                lerNome = {
                    app.getSharedPreferences("financacelular_prefs", Context.MODE_PRIVATE).getString("nome_utilizador", "").orEmpty()
                },
            )
        }

        const val TEXTO_NAO_ENTENDI = "Ainda não sei responder isso."
    }
}
