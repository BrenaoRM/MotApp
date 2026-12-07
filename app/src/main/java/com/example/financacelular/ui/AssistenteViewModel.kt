package com.example.financacelular.ui

import android.app.Application
import android.os.Build
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.financacelular.categoria.sugerirPelaDescricao
import com.example.financacelular.data.AppDatabase
import com.example.financacelular.data.CartaoEntity
import com.example.financacelular.data.Categoria
import com.example.financacelular.data.DespesaRecorrente
import com.example.financacelular.data.FinancaRepository
import com.example.financacelular.data.Orcamento
import com.example.financacelular.data.TipoTransacao
import com.example.financacelular.data.Transacao
import com.example.financacelular.ia.AlertaDispensado
import com.example.financacelular.ia.AnaliseCompleta
import com.example.financacelular.ia.AnaliseDoAssistente
import com.example.financacelular.ia.ErrosDaIa
import com.example.financacelular.ia.EstadoAssistente
import com.example.financacelular.ia.GastoPedido
import com.example.financacelular.ia.Mensagem
import com.example.financacelular.ia.Perguntas
import com.example.financacelular.ia.RespondedorDePerguntas
import com.example.financacelular.BuildConfig
import com.example.financacelular.ia.llm.ArquivosProntos
import com.example.financacelular.ia.llm.AssistenteConversa
import com.example.financacelular.ia.llm.ContratoCinco
import com.example.financacelular.ia.llm.ModeloDisponivel
import com.example.financacelular.ia.llm.AssistenteLlm
import com.example.financacelular.ia.llm.ContratoLlm
import com.example.financacelular.ia.llm.DadosDaConversa
import com.example.financacelular.ia.llm.EstadoModelo
import com.example.financacelular.ia.llm.GerenciadorDeModelo
import com.example.financacelular.ia.llm.MotorLlm
import com.example.financacelular.importacao.ModeloDeExtrato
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
        val pelaDescricao = sugerirPelaDescricao(repository, descricao, TipoTransacao.DESPESA) { ModeloDeExtrato.doAsset(getApplication()) }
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

    private val travaDoMotor = Mutex()
    private var motor: MotorLlm? = null
    private var arquivosDoMotor: ArquivosProntos? = null
    private var arquivosQueFalharam: ArquivosProntos? = null
    private val contratoLlm by lazy { ContratoLlm.doAsset(getApplication()) }
    private val contratoCinco by lazy { ContratoCinco.doAsset(getApplication()) }
    private val fechamento = Any()
    @Volatile private var encerrado = false

    private val aoFaltarMemoria = object : ComponentCallbacks2 {
        override fun onTrimMemory(level: Int) {
            if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
                viewModelScope.launch(Dispatchers.Default) { travaDoMotor.withLock { liberarMotor() } }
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
        // Desativar, baixar de novo ou trocar de modo dá outra chance ao motor que tinha falhado (ex.: falta de memória passageira)
        viewModelScope.launch {
            GerenciadorDeModelo.estado.collect { if (it !is EstadoModelo.Pronto) travaDoMotor.withLock { arquivosQueFalharam = null } }
        }
        // Vê se há modelo novo (só baixa o catálogo, no máximo uma vez por hora). Também sem modelo instalado: num
        // aparelho que ainda não tem nenhum modelo possível, é o catálogo que faz a IA avançada aparecer
        viewModelScope.launch(Dispatchers.IO) {
            if (Build.SUPPORTED_ABIS.contains("arm64-v8a")) GerenciadorDeModelo.consultarCatalogo(application)
        }
    }

    private fun liberarMotor() {
        motor?.liberar()
        motor = null
        arquivosDoMotor = null
    }

    /**
     * Carrega o modelo ao abrir o chat, para a primeira pergunta não esperar por isso; no contrato 5, também processa o
     * começo da conversa. Sem modelo pronto não faz nada.
     */
    fun prepararModelo() {
        viewModelScope.launch {
            val (motorPronto, modelo) = motorDoModelo() ?: return@launch
            if (modelo?.contrato != contratoCinco.versao) return@launch
            estado.first { ultima != null }
            // com uma conversa em andamento, preparar de novo jogaria fora o que o motor já processou dela
            if (conversa.value.isNotEmpty()) return@launch
            val dados = dadosDaConversa() ?: return@launch
            try {
                conversaCom(motorPronto, modelo).preparar(dados)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // a primeira pergunta processa o começo
            }
        }
    }

    private fun conversaCom(motor: MotorLlm, modelo: ModeloDisponivel): AssistenteConversa {
        val app = getApplication<Application>()
        // o estado guardado só vale para este app, estes arquivos de modelo e este contexto
        val identidade = listOfNotNull(arquivosDoMotor?.modelo, arquivosDoMotor?.adaptador)
            .joinToString("|") { File(it).let { f -> "$it:${f.length()}:${f.lastModified()}" } } +
            "|${BuildConfig.VERSION_CODE}|$CONTEXTO_DA_CONVERSA"
        return AssistenteConversa(
            motor, contratoCinco, modelo.tempoLimiteMs, File(app.cacheDir, "ia-comeco"), identidade,
        )
    }

    /** A conversa do contrato 5; null = sem modelo dele pronto. */
    private suspend fun assistenteConversa(): AssistenteConversa? {
        // antes de carregar: com um modelo de outro contrato, os atalhos não podem esperar o motor abrir
        val instalado = withContext(Dispatchers.IO) { GerenciadorDeModelo.modeloInstalado(getApplication()) }
        if (instalado?.contrato != contratoCinco.versao) return null
        val (motorPronto, modelo) = motorDoModelo() ?: return null
        if (modelo?.contrato != contratoCinco.versao) return null
        return conversaCom(motorPronto, modelo)
    }

    /** O pipeline do contrato 4; null = sem modelo pronto, o motor não abriu ou o modelo é do contrato 5. */
    private suspend fun assistenteLlm(): AssistenteLlm? {
        val (motorPronto, modelo) = motorDoModelo() ?: return null
        if (modelo?.contrato == contratoCinco.versao) return null
        return AssistenteLlm(motorPronto, contratoLlm, modelo?.tempoLimiteMs ?: TEMPO_LIMITE_PADRAO_MS)
    }

    /** O motor com o modelo ativo, carregando se preciso; null = sem modelo pronto ou o motor não abriu. */
    private suspend fun motorDoModelo(): Pair<MotorLlm, ModeloDisponivel?>? = withContext(Dispatchers.Default) {
        travaDoMotor.withLock {
            val app = getApplication<Application>()
            val arquivos = GerenciadorDeModelo.arquivosProntos(app)
            if (arquivos == null || encerrado) {
                liberarMotor()
                return@withLock null
            }
            if (arquivosDoMotor != arquivos) liberarMotor()
            if (arquivos == arquivosQueFalharam) return@withLock null
            val modelo = GerenciadorDeModelo.modeloInstalado(app)
            val contexto = if (modelo?.contrato == contratoCinco.versao) CONTEXTO_DA_CONVERSA else CONTEXTO_PADRAO
            val atual = motor ?: try {
                MotorLlm.carregar(arquivos.modelo, arquivos.adaptador, contexto = contexto)
            } catch (e: Throwable) {
                null // UnsatisfiedLinkError, OutOfMemoryError…: cai no sistema atual
            }
            if (atual == null) {
                arquivosQueFalharam = arquivos
                return@withLock null
            }
            // Checar e guardar juntos, sob o mesmo lock do onCleared: o motor carregado nunca fica sem dono
            synchronized(fechamento) {
                if (encerrado) {
                    atual.liberar()
                    return@withLock null
                }
                motor = atual
                arquivosDoMotor = arquivos
            }
            atual to modelo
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
        getApplication<Application>().unregisterComponentCallbacks(aoFaltarMemoria)
        synchronized(fechamento) {
            encerrado = true
            motor?.liberar()
            motor = null
        }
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
