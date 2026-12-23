package com.example.financacelular.ui

import android.app.Application
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.financacelular.BuildConfig
import com.example.financacelular.data.AppDatabase
import com.example.financacelular.data.ClassificadorDoApp
import com.example.financacelular.data.FinancaRepository
import com.example.financacelular.data.sugerirPelaDescricao
import com.example.financacelular.dominio.importacao.escolherSugestao
import com.example.financacelular.dominio.modelo.AlertaDispensado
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
import com.example.financacelular.ia.conversa.AssistenteConversa
import com.example.financacelular.ia.conversa.AssistenteLlm
import com.example.financacelular.ia.conversa.ContratoCinco
import com.example.financacelular.ia.conversa.ContratoLlm
import com.example.financacelular.ia.conversa.ConversaDoAssistente
import com.example.financacelular.ia.conversa.ErrosDaIa
import com.example.financacelular.ia.conversa.GastoPedido
import com.example.financacelular.ia.conversa.Mensagem
import com.example.financacelular.ia.llm.ArquivosProntos
import com.example.financacelular.ia.llm.DonoDoMotor
import com.example.financacelular.ia.llm.EstadoModelo
import com.example.financacelular.ia.llm.GerenciadorDeModelo
import com.example.financacelular.ia.llm.ModeloDisponivel
import com.example.financacelular.ia.llm.MotorLlm
import com.example.financacelular.ia.llm.PedidoDeMotor
import kotlinx.coroutines.CancellationException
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
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

/**
 * Aba Assistente: análise (atípicos + recomendações) e conversa. Todo cálculo de IA roda em `Dispatchers.Default`.
 * A conversa fica só em memória: só é gravado, no aparelho, o que a pessoa marca com "Não era isso" ([ErrosDaIa]).
 */
class AssistenteViewModel(application: Application) : AndroidViewModel(application) {
    private val banco = AppDatabase.getInstance(application)
    private val repository = FinancaRepository.getInstance(banco)
    private val alertas = banco.alertaDispensadoDao()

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

    private val categoriasCompartilhadas = repository.listarCategorias().distinctUntilChanged()
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(5000), replay = 1)

    val categorias: StateFlow<List<Categoria>> = categoriasCompartilhadas
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val cartoes: StateFlow<List<CartaoEntity>> = repository.listarTodosCartoes()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    // só a IA lê, pelo valor atual: precisam estar carregados mesmo sem tela coletando
    private val metas = repository.listarMetas().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val investimentos = repository.listarInvestimentos().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val afazeres = repository.listarAfazeres().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val estado: StateFlow<EstadoAssistente> = combine(
        repository.listarTransacoes().distinctUntilChanged(),
        categoriasCompartilhadas,
        repository.listarRecorrentes().distinctUntilChanged(),
        repository.listarHistoricoOrcamentos("9999-12").distinctUntilChanged(),
        alertas.listarIds().distinctUntilChanged(),
        MesGlobal.mes,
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
    fun dispensar(transacaoId: Long) {
        viewModelScope.launch(Dispatchers.IO) { alertas.dispensar(AlertaDispensado(transacaoId, System.currentTimeMillis())) }
    }

    fun transacao(id: Long): Transacao? = ultima?.first?.transacoes?.firstOrNull { it.id == id }

    fun atualizar(transacao: Transacao) {
        if (transacao.id < 0) return
        viewModelScope.launch { repository.atualizarTransacao(transacao) }
    }

    fun excluir(transacao: Transacao) {
        if (transacao.id < 0) return
        viewModelScope.launch { repository.excluirTransacao(transacao) }
    }

    // ---------------------------------------------------------------- perguntas

    private val conversaDoAssistente = ConversaDoAssistente(
        scope = viewModelScope,
        llm = ::assistenteLlm,
        dados = ::dadosDaConversa,
        sistemaAtual = ::responder,
        textoNaoEntendi = TEXTO_NAO_ENTENDI,
        nome = ::nomeDaPessoa,
        conversaCinco = ::assistenteConversa,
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
                ErrosDaIa.doApp(getApplication())
                    .guardar(erro.copy(queria = queria, data = LocalDate.now().toString(), versao = BuildConfig.VERSION_NAME))
            }
        }
    }

    fun sugestoesIniciais(): List<String> = conversaDoAssistente.sugestoesIniciais()

    fun nomeDaPessoa(): String =
        getApplication<Application>().getSharedPreferences("financacelular_prefs", Context.MODE_PRIVATE)
            .getString("nome_utilizador", "").orEmpty()

    /** Categoria para um gasto anotado no chat: a usada antes nessa descrição ou, sem ela, a da IA. */
    suspend fun categoriaDoGasto(descricao: String): Categoria? {
        if (descricao.isBlank()) return null
        val memoria = repository.sugerirCategoria(descricao, TipoTransacao.DESPESA)
        val pelaDescricao = sugerirPelaDescricao(repository, descricao, TipoTransacao.DESPESA) { ClassificadorDoApp.abrir(getApplication()) }
        return escolherSugestao(memoria, pelaDescricao, categorias.value, null)
    }

    /** Grava o gasto confirmado no chat, uma vez só. */
    fun registrarGasto(indice: Int, transacao: Transacao) {
        val gravado = GastoPedido(transacao.descricao.orEmpty(), transacao.valorCentavos)
        if (!conversaDoAssistente.marcarRegistrado(indice, gravado)) return
        val mes = String.format(Locale.ROOT, "%04d-%02d", transacao.data.year, transacao.data.monthValue)
        viewModelScope.launch {
            repository.salvarTransacao(transacao.copy(anoMes = transacao.anoMes ?: mes))
        }
    }

    // ---------------------------------------------------------------- IA avançada (LLM local)

    private val donoDoMotor = DonoDoMotor { arquivos, contexto ->
        MotorLlm.carregar(arquivos.modelo, arquivos.adaptador, contexto = contexto)
    }
    private val contratoLlm by lazy { ContratoLlm.doAsset(getApplication()) }
    private val contratoCinco by lazy { ContratoCinco.doAsset(getApplication()) }

    private val aoFaltarMemoria = object : ComponentCallbacks2 {
        override fun onTrimMemory(level: Int) {
            if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
                viewModelScope.launch(Dispatchers.Default) { donoDoMotor.liberar() }
            }
        }
        override fun onConfigurationChanged(newConfig: Configuration) = Unit
        @Deprecated("Sem uso", ReplaceWith("Unit"))
        override fun onLowMemory() = Unit
    }

    init {
        // O estado do download nasce Desativado a cada processo: reconstrói do WorkManager e do disco
        GerenciadorDeModelo.restaurar(application)
        application.registerComponentCallbacks(aoFaltarMemoria)
        // Desativar solta o motor aberto; baixar de novo ou trocar de modo dá outra chance ao que tinha falhado
        viewModelScope.launch(Dispatchers.Default) {
            GerenciadorDeModelo.estado.collect {
                if (it is EstadoModelo.Pronto) return@collect
                val soltou = donoDoMotor.aoMudarModelo { GerenciadorDeModelo.arquivosProntos(application) }
                // uma resposta em andamento pode ter gravado o começo da conversa de novo antes de o motor parar
                if (soltou && it is EstadoModelo.Desativado) GerenciadorDeModelo.pastaDoComeco(application).deleteRecursively()
            }
        }
        // Vê se há modelo novo (só baixa o catálogo, no máximo uma vez por hora). Também sem modelo instalado: num
        // aparelho que ainda não tem nenhum modelo possível, é o catálogo que faz a IA avançada aparecer
        viewModelScope.launch(Dispatchers.IO) {
            if (Build.SUPPORTED_ABIS.contains("arm64-v8a")) GerenciadorDeModelo.consultarCatalogo(application)
        }
    }

    /**
     * Carrega o modelo ao abrir o chat, para a primeira pergunta não esperar por isso; no contrato 5, também processa o
     * começo da conversa. Sem modelo pronto não faz nada.
     */
    fun prepararModelo() {
        viewModelScope.launch {
            val pronto = motorDoModelo() ?: return@launch
            if (pronto.modelo?.contrato != contratoCinco.versao) return@launch
            estado.first { ultima != null }
            // com uma conversa em andamento, preparar de novo jogaria fora o que o motor já processou dela
            if (conversa.value.isNotEmpty()) return@launch
            val dados = dadosDaConversa() ?: return@launch
            try {
                conversaCom(pronto, pronto.modelo).preparar(dados)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // a primeira pergunta processa o começo
            }
        }
    }

    private fun conversaCom(pronto: MotorPronto, modelo: ModeloDisponivel): AssistenteConversa {
        val app = getApplication<Application>()
        // o estado guardado só vale para este app, estes arquivos de modelo e este contexto
        val identidade = listOfNotNull(pronto.arquivos.modelo, pronto.arquivos.adaptador)
            .joinToString("|") { File(it).let { f -> "$it:${f.length()}:${f.lastModified()}" } } +
            "|${BuildConfig.VERSION_CODE}|$CONTEXTO_DA_CONVERSA"
        return AssistenteConversa(
            pronto.motor, contratoCinco, modelo.tempoLimiteMs, GerenciadorDeModelo.pastaDoComeco(app), identidade,
        )
    }

    /** Antes de abrir o motor: carregar 1,3 GB só para descobrir que o modelo é do outro contrato custa tempo e memória. */
    private suspend fun instaladoEDoCinco(): Boolean = withContext(Dispatchers.IO) {
        GerenciadorDeModelo.modeloInstalado(getApplication())?.contrato == contratoCinco.versao
    }

    /** A conversa do contrato 5; null = sem modelo dele pronto. */
    private suspend fun assistenteConversa(): AssistenteConversa? {
        if (!instaladoEDoCinco()) return null
        val pronto = motorDoModelo() ?: return null
        if (pronto.modelo?.contrato != contratoCinco.versao) return null
        return conversaCom(pronto, pronto.modelo)
    }

    /** O pipeline do contrato 4; null = sem modelo pronto, o motor não abriu ou o modelo é do contrato 5. */
    private suspend fun assistenteLlm(): AssistenteLlm? {
        if (instaladoEDoCinco()) return null
        val pronto = motorDoModelo() ?: return null
        if (pronto.modelo?.contrato == contratoCinco.versao) return null
        return AssistenteLlm(pronto.motor, contratoLlm, pronto.modelo?.tempoLimiteMs ?: TEMPO_LIMITE_PADRAO_MS)
    }

    private class MotorPronto(val motor: MotorLlm, val arquivos: ArquivosProntos, val modelo: ModeloDisponivel?)

    /** O motor com o modelo ativo, carregando se preciso; null = sem modelo pronto ou o motor não abriu. */
    private suspend fun motorDoModelo(): MotorPronto? = withContext(Dispatchers.Default) {
        val app = getApplication<Application>()
        var arquivos: ArquivosProntos? = null
        var modelo: ModeloDisponivel? = null
        val motor = donoDoMotor.motorCom {
            modelo = GerenciadorDeModelo.modeloInstalado(app)
            arquivos = GerenciadorDeModelo.arquivosProntos(app)
            val contexto = if (modelo?.contrato == contratoCinco.versao) CONTEXTO_DA_CONVERSA else CONTEXTO_PADRAO
            arquivos?.let { PedidoDeMotor(it, contexto) }
        }
        arquivos?.let { a -> motor?.let { MotorPronto(it, a, modelo) } }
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
        getApplication<Application>().unregisterComponentCallbacks(aoFaltarMemoria)
        donoDoMotor.encerrar()
    }

    /** Sem a IA avançada (ou quando ela falha), só as perguntas prontas têm resposta. */
    private suspend fun responder(texto: String): Pair<String, List<String>> {
        val (e, analiseAtual) = ultima ?: return TEXTO_NAO_ENTENDI to Perguntas.SUGESTOES_INICIAIS
        val entendida = Perguntas.pronta(texto, e.mes)
        if (entendida == null) {
            val pronta = withContext(Dispatchers.IO) { GerenciadorDeModelo.arquivosProntos(getApplication()) != null }
            return Perguntas.textoSemResposta(pronta) to Perguntas.SUGESTOES_INICIAIS
        }
        val pronto = analiseAtual.estado as? EstadoAssistente.Pronto
        val r = RespondedorDePerguntas.responderEmSegundoPlano(
            entendida, e.transacoes, e.categorias, e.recorrentes, e.orcamentos,
            pronto?.recomendacoes.orEmpty(), analiseAtual.atipicos, LocalDate.now(),
        )
        return r.texto to r.sugestoes
    }

    private companion object {
        const val TEXTO_NAO_ENTENDI = "Ainda não sei responder isso."
        const val TEMPO_LIMITE_PADRAO_MS = 60_000L
        const val CONTEXTO_PADRAO = 2048
        const val CONTEXTO_DA_CONVERSA = 4096
    }
}
