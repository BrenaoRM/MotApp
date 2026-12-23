package com.example.financacelular.telas.cartao

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.financacelular.conteiner.MesSelecionado
import com.example.financacelular.conteiner.fabrica
import com.example.financacelular.data.repositorios.Repositorios
import com.example.financacelular.dominio.formato.FORMATO_ANO_MES
import com.example.financacelular.dominio.modelo.CartaoEntity
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.telas.comum.ERRO_AO_EXCLUIR
import com.example.financacelular.telas.comum.ERRO_AO_SALVAR
import com.example.financacelular.telas.comum.gravar
import com.example.financacelular.telas.comum.tentarGravar
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.YearMonth

/** Quanto o botão da fatura continua ignorando toques depois de pagar ou cancelar. */
private const val PAUSA_DO_BOTAO_MS = 1_000L

class CartaoViewModel(private val dados: Repositorios, mes: MesSelecionado) : ViewModel() {
    // Lista de todos os cartões cadastrados
    // null enquanto carrega
    val listaCartoes: StateFlow<List<CartaoEntity>?> = dados.cartoes.listarTodosCartoes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    // Categorias, para mostrar o ícone da categoria em cada lançamento
    val categorias: StateFlow<List<Categoria>> = dados.categorias.listarCategorias()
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

    private val _mesSelecionado: StateFlow<YearMonth> = mes.mes
    val mesSelecionado: StateFlow<YearMonth> = _mesSelecionado

    /**
     * A fatura do cartão e do mês escolhidos. Um fluxo só: ao trocar de mês ou de cartão, a anterior fica inteira até a
     * nova chegar inteira, sem o total de uma com a situação da outra. null = carregando.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val fatura: StateFlow<FaturaDoCartao?> = combine(_cartaoSelecionadoId, _mesSelecionado) { cartaoId, ym ->
        cartaoId to ym
    }.flatMapLatest { (cartaoId, ym) ->
        if (cartaoId == null) {
            flowOf(FaturaDoCartao(cartaoId = null, mes = ym, lancamentos = emptyList(), paga = false))
        } else {
            val anoMesStr = ym.format(FORMATO_ANO_MES)
            combine(
                dados.cartoes.listarTransacoesFatura(cartaoId, anoMesStr),
                dados.cartoes.verificarFaturaPagaCartao(cartaoId, anoMesStr)
            ) { lancamentos, paga -> FaturaDoCartao(cartaoId, ym, lancamentos, paga) }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val faturaPaga: StateFlow<Boolean> = fatura.map { it?.paga == true }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    // Habilita o botão "Pagar/Cancelar fatura": só num cartão real e com fatura paga ou com valor a pagar
    val podePagarFatura: StateFlow<Boolean> = combine(_naPaginaAdicionar, _cartaoSelecionadoId, fatura) { naPaginaAdicionar, cartaoId, fatura ->
        !naPaginaAdicionar && cartaoId != null && fatura != null && (fatura.paga || fatura.total > 0.0)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    /** Cartão e mês com operação em andamento ou na pausa: a pausa de uma fatura não segura o botão de outra. */
    private val faturasOcupadas = mutableSetOf<Pair<Long?, YearMonth>>()

    /**
     * Toque no botão da fatura: paga ou, se ela já está [paga], cancela o pagamento. Ignora os toques durante a
     * operação e por [PAUSA_DO_BOTAO_MS] depois: assim que paga, o botão vira "Cancelar Pagamento", e o segundo toque
     * de um toque duplo desfaria o pagamento. Também ignora o toque dado logo depois de trocar de mês ou cartão, com o
     * botão ainda mostrando a situação da fatura anterior.
     */
    fun tocarBotaoDaFatura(paga: Boolean, aoErro: (String) -> Unit, aoPagar: () -> Unit, aoCancelar: () -> Unit) {
        val fatura = _cartaoSelecionadoId.value to _mesSelecionado.value
        if (this.fatura.value?.let { it.cartaoId to it.mes } != fatura) return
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
            paga = dados.cartoes.pagarFaturaCartao(cartaoId, anoMesStr)
        }
        if (paga) onSucesso()
    }

    fun cancelarPagamentoFatura(onSucesso: () -> Unit, aoErro: (String) -> Unit = {}): Job = viewModelScope.launch {
        if (_naPaginaAdicionar.value) return@launch
        val anoMesStr = _mesSelecionado.value.format(FORMATO_ANO_MES)
        val cartaoId = _cartaoSelecionadoId.value ?: return@launch
        val cancelou = tentarGravar("Não foi possível cancelar o pagamento. Tente de novo", aoErro) {
            dados.cartoes.cancelarPagamentoFaturaCartao(cartaoId, anoMesStr)
        }
        if (cancelou) onSucesso()
    }

    fun excluirCartao(cartao: CartaoEntity, onSucesso: () -> Unit, aoErro: (String) -> Unit = {}) {
        val aoConcluir = {
            if (_cartaoSelecionadoId.value == cartao.id) _cartaoSelecionadoId.value = null
            onSucesso()
        }
        gravar(ERRO_AO_EXCLUIR, aoErro, aoConcluir) { dados.cartoes.excluirCartao(cartao) }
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
                dados.cartoes.salvarCartao(novo)
            } else {
                val atual = dados.cartoes.obterCartaoSync(cartaoId)
                if (atual != null) {
                    dados.cartoes.salvarCartao(atual.copy(nome = nome, diaFechamento = diaFechamento, diaVencimento = diaVencimento))
                }
            }
        }.invokeOnCompletion { salvandoCartao = false }
    }

    companion object {
        val Fabrica = fabrica { CartaoViewModel(it.dados, it.mes) }
    }
}
