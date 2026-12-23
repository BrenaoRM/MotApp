package com.example.financacelular.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.financacelular.data.AppDatabase
import com.example.financacelular.data.FinancaRepository
import com.example.financacelular.dominio.formato.FORMATO_ANO_MES
import com.example.financacelular.dominio.formato.somaEmReais
import com.example.financacelular.dominio.modelo.CartaoEntity
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.Transacao
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.YearMonth

/** Quanto o botão da fatura continua ignorando toques depois de pagar ou cancelar. */
private const val PAUSA_DO_BOTAO_MS = 1_000L

class CartaoViewModel(application: Application) : AndroidViewModel(application) {
    private val repository: FinancaRepository = FinancaRepository.getInstance(AppDatabase.getInstance(application))

    // Lista de todos os cartões cadastrados
    // null enquanto carrega
    val listaCartoes: StateFlow<List<CartaoEntity>?> = repository.listarTodosCartoes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    // Categorias, para mostrar o ícone da categoria em cada lançamento
    val categorias: StateFlow<List<Categoria>> = repository.listarCategorias()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // ID do cartão atualmente selecionado no carrossel (null até o carrossel selecionar o primeiro)
    private val _cartaoSelecionadoId = MutableStateFlow<Long?>(null)
    val cartaoSelecionadoId: StateFlow<Long?> = _cartaoSelecionadoId

    fun selecionarCartao(id: Long) {
        _cartaoSelecionadoId.value = id
    }

    // True quando o carrossel está na página "Adicionar cartão" (não há fatura para pagar)
    private val _naPaginaAdicionar = MutableStateFlow(false)
    val naPaginaAdicionar: StateFlow<Boolean> = _naPaginaAdicionar

    fun definirNaPaginaAdicionar(valor: Boolean) {
        _naPaginaAdicionar.value = valor
    }

    // Pedido vindo da barra inferior (botão "Adicionar cartão") para a tela abrir o formulário
    private val _pedidoAdicionarCartao = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val pedidoAdicionarCartao: SharedFlow<Unit> = _pedidoAdicionarCartao

    fun solicitarAdicionarCartao() {
        _pedidoAdicionarCartao.tryEmit(Unit)
    }

    private val _mesSelecionado: StateFlow<YearMonth> = MesGlobal.mes
    val mesSelecionado: StateFlow<YearMonth> = _mesSelecionado

    @OptIn(ExperimentalCoroutinesApi::class)
    val transacoesFatura: StateFlow<List<Transacao>?> = combine(_cartaoSelecionadoId, _mesSelecionado) { cartaoId, ym ->
        cartaoId to ym
    }.flatMapLatest { (cartaoId, ym) ->
        if (cartaoId == null) {
            flowOf(emptyList())
        } else {
            val anoMesStr = ym.format(FORMATO_ANO_MES)
            repository.listarTransacoesFatura(cartaoId, anoMesStr)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val faturaPaga: StateFlow<Boolean> = combine(_cartaoSelecionadoId, _mesSelecionado) { cartaoId, ym ->
        cartaoId to ym
    }.flatMapLatest { (cartaoId, ym) ->
        if (cartaoId == null) {
            flowOf(false)
        } else {
            val anoMesStr = ym.format(FORMATO_ANO_MES)
            repository.verificarFaturaPagaCartao(cartaoId, anoMesStr)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    // Habilita o botão "Pagar/Cancelar fatura": só num cartão real e com fatura paga ou com valor a pagar
    val podePagarFatura: StateFlow<Boolean> = combine(
        _naPaginaAdicionar, _cartaoSelecionadoId, transacoesFatura, faturaPaga
    ) { naPaginaAdicionar, cartaoId, transacoes, paga ->
        !naPaginaAdicionar && cartaoId != null && (paga || (transacoes?.somaEmReais { it.valorCentavos } ?: 0.0) > 0.0)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    @OptIn(ExperimentalCoroutinesApi::class)

    fun mesAnterior() {
        MesGlobal.anterior()
    }

    fun mesSeguinte() {
        MesGlobal.seguinte()
    }

    /** Cartão e mês com operação em andamento ou na pausa: a pausa de uma fatura não segura o botão de outra. */
    private val faturasOcupadas = mutableSetOf<Pair<Long?, YearMonth>>()

    /**
     * Toque no botão da fatura: paga ou, se ela já está [paga], cancela o pagamento. Ignora os toques durante a
     * operação e por [PAUSA_DO_BOTAO_MS] depois: assim que paga, o botão vira "Cancelar Pagamento", e o segundo toque
     * de um toque duplo desfaria o pagamento.
     */
    fun tocarBotaoDaFatura(paga: Boolean, aoErro: (String) -> Unit, aoPagar: () -> Unit, aoCancelar: () -> Unit) {
        val fatura = _cartaoSelecionadoId.value to _mesSelecionado.value
        if (!faturasOcupadas.add(fatura)) return
        val operacao = if (paga) cancelarPagamentoFatura(aoCancelar, aoErro) else pagarFatura(aoPagar, aoErro)
        viewModelScope.launch {
            operacao.join()
            delay(PAUSA_DO_BOTAO_MS)
            faturasOcupadas -= fatura
        }
    }

    /** [onSucesso] só é chamado se a fatura ficou paga; sem valor a pagar, nada acontece. */
    fun pagarFatura(onSucesso: () -> Unit, aoErro: (String) -> Unit = {}): Job = viewModelScope.launch {
        if (_naPaginaAdicionar.value) return@launch
        val anoMesStr = _mesSelecionado.value.format(FORMATO_ANO_MES)
        val cartaoId = _cartaoSelecionadoId.value ?: return@launch
        var paga = false
        tentarGravar("Não foi possível pagar a fatura. Tente de novo", aoErro) {
            paga = repository.pagarFaturaCartao(cartaoId, anoMesStr)
        }
        if (paga) onSucesso()
    }

    fun cancelarPagamentoFatura(onSucesso: () -> Unit, aoErro: (String) -> Unit = {}): Job = viewModelScope.launch {
        if (_naPaginaAdicionar.value) return@launch
        val anoMesStr = _mesSelecionado.value.format(FORMATO_ANO_MES)
        val cartaoId = _cartaoSelecionadoId.value ?: return@launch
        val cancelou = tentarGravar("Não foi possível cancelar o pagamento. Tente de novo", aoErro) {
            repository.cancelarPagamentoFaturaCartao(cartaoId, anoMesStr)
        }
        if (cancelou) onSucesso()
    }

    fun excluirCartao(cartao: CartaoEntity, onSucesso: () -> Unit, aoErro: (String) -> Unit = {}) {
        val aoConcluir = {
            if (_cartaoSelecionadoId.value == cartao.id) _cartaoSelecionadoId.value = null
            onSucesso()
        }
        gravar(ERRO_AO_EXCLUIR, aoErro, aoConcluir) { repository.excluirCartao(cartao) }
    }

    private var salvandoCartao = false

    /** Ignora toques repetidos até a gravação terminar: cada um criaria um cartão igual. */
    fun criarOuAtualizarCartao(
        cartaoId: Long?,
        nome: String,
        diaFechamento: Int,
        diaVencimento: Int,
        aoErro: (String) -> Unit,
        onSucesso: () -> Unit
    ) {
        if (salvandoCartao) return
        salvandoCartao = true
        gravar(ERRO_AO_SALVAR, aoErro, onSucesso) {
            if (cartaoId == null) {
                val novo = CartaoEntity(nome = nome, diaFechamento = diaFechamento, diaVencimento = diaVencimento)
                repository.salvarCartao(novo)
            } else {
                val atual = repository.obterCartaoSync(cartaoId)
                if (atual != null) {
                    repository.salvarCartao(atual.copy(nome = nome, diaFechamento = diaFechamento, diaVencimento = diaVencimento))
                }
            }
        }.invokeOnCompletion { salvandoCartao = false }
    }
}
