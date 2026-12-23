package com.example.financacelular.ui

import android.app.Application
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.financacelular.data.AppDatabase
import com.example.financacelular.data.ClassificadorDoApp
import com.example.financacelular.data.FinancaRepository
import com.example.financacelular.data.sugerirPelaDescricao
import com.example.financacelular.dominio.deteccao.TransacaoDetectada
import com.example.financacelular.dominio.deteccao.valorParaCampo
import com.example.financacelular.dominio.formato.reaisEmCentavos
import com.example.financacelular.dominio.importacao.chaveDoEstabelecimento
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.FormaPagamento
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao
import com.example.financacelular.dominio.regras.mesDaFaturaDaCompra
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

/** Espera depois da última letra digitada antes de pedir a sugestão. */
private const val ATRASO_SUGESTAO_MS = 400L
private const val MINIMO_DE_LETRAS = 3

/**
 * Categoria a pré-selecionar: a escolha da pessoa nunca muda; depois a memória exata do estabelecimento;
 * por último a sugestão pela descrição, e só se a categoria sugerida ainda existe em [categorias].
 */
fun escolherSugestao(memoria: Categoria?, ia: Long?, categorias: List<Categoria>, jaEscolhida: Categoria?): Categoria? =
    jaEscolhida ?: memoria ?: ia?.let { sugerida -> categorias.firstOrNull { it.id == sugerida } }

class NovaTransacaoViewModel(application: Application) : AndroidViewModel(application) {
    private val repository: FinancaRepository

    init {
        val database = AppDatabase.getInstance(application)
        repository = FinancaRepository.getInstance(database)
    }

    val categorias: StateFlow<List<Categoria>> = repository.listarCategorias()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val listaCartoes = repository.listarTodosCartoes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Armazena o ID do cartão selecionado no formulário
    var cartaoIdSelecionado by mutableStateOf<Long?>(null)
        private set

    var valor by mutableStateOf("")
        private set

    var data by mutableStateOf(LocalDate.now())
        private set

    var categoriaSelecionada by mutableStateOf<Categoria?>(null)
        private set

    var tipo by mutableStateOf(TipoTransacao.DESPESA)
        private set

    var descricao by mutableStateOf("")
        private set

    /** Ids das categorias do tipo, da mais provável para a menos provável, para a grade; vazio = ordem de sempre. */
    var rankingIa by mutableStateOf<List<Long>>(emptyList())
        private set

    /** Id da categoria que a IA (não a memória, nem a pessoa) pré-selecionou; a grade mostra o ✦ nela. */
    var sugeridaPelaIaId by mutableStateOf<Long?>(null)
        private set

    private var jobSugestao: Job? = null

    var formaPagamento by mutableStateOf(FormaPagamento.DEBITO)
        private set

    var ehParcelado by mutableStateOf(false)
        private set

    var numeroParcelas by mutableStateOf("2")
        private set

    val parcelasInvalidas: Boolean
        get() = ehParcelado && (numeroParcelas.toIntOrNull() ?: 0) !in 2..60

    var ehRecorrente by mutableStateOf(false)
        private set

    var salvando by mutableStateOf(false)
        private set

    /** O lançamento já foi gravado: a tela está saindo e nenhum toque grava de novo. */
    var concluido by mutableStateOf(false)
        private set

    // Nome original do estabelecimento vindo da notificação; nunca aparece na tela (a descrição pode ser renomeada)
    private var estabelecimentoDetectado: String? = null

    private var argumentosAplicados = false

    /**
     * Aplica o que veio na rota, uma vez só: a tela recriada (giro, troca de tema) chama de novo e não pode desfazer
     * o que a pessoa já escolheu.
     */
    fun aplicarArgumentos(tipoInicial: TipoTransacao, parcelado: Boolean, recorrente: Boolean) {
        if (argumentosAplicados) return
        argumentosAplicados = true
        definirTipoInicial(tipoInicial)
        if (parcelado) {
            onFormaPagamentoChange(FormaPagamento.CARTAO_CREDITO)
            onParceladoChange(true)
        }
        if (recorrente) {
            if (tipoInicial == TipoTransacao.DESPESA) onFormaPagamentoChange(FormaPagamento.CARTAO_CREDITO)
            onRecorrenteChange(true)
        }
    }

    fun definirTipoInicial(novoTipo: TipoTransacao) {
        tipo = novoTipo
        if (novoTipo == TipoTransacao.RECEITA) {
            formaPagamento = FormaPagamento.DEBITO
            ehParcelado = false
        }
    }

    /** Preenche o que veio da notificação do banco; categoria e cartão ficam para a pessoa escolher. */
    fun aplicarDetectada(detectada: TransacaoDetectada) {
        estabelecimentoDetectado = detectada.descricao
        // A compra detectada é avulsa: uma marca ligada antes criaria cobranças que não existem
        ehRecorrente = false
        ehParcelado = false
        definirTipoInicial(detectada.tipo)
        valor = detectada.valorParaCampo()
        descricao = detectada.descricao.orEmpty()
        data = LocalDate.now()
        if (detectada.tipo == TipoTransacao.DESPESA) onFormaPagamentoChange(detectada.formaPagamento)
        sugerirCategoria(descricao, detectada.tipo, atrasoMs = 0, usarMemoria = detectada.descricao != null)
    }

    /**
     * Pré-seleciona a categoria da memória do estabelecimento ou, sem memória, a da IA, se a pessoa ainda não
     * escolheu. Roda fora da thread principal; um pedido novo cancela o anterior.
     */
    private fun sugerirCategoria(texto: String, tipoAlvo: TipoTransacao, atrasoMs: Long, usarMemoria: Boolean) {
        jobSugestao?.cancel()
        jobSugestao = viewModelScope.launch {
            if (atrasoMs > 0) delay(atrasoMs)
            val comLetras = chaveDoEstabelecimento(texto).count { it.isLetter() } >= MINIMO_DE_LETRAS
            if (!usarMemoria && !comLetras) {
                rankingIa = emptyList()
                limparPreSelecaoDaIa()
                return@launch
            }
            var memoria: Categoria? = null
            var ia: Long? = null
            coroutineScope {
                if (usarMemoria) launch { memoria = repository.sugerirCategoria(texto, tipoAlvo) }
                if (comLetras) {
                    launch { ia = sugerirPelaDescricao(repository, texto, tipoAlvo) { ClassificadorDoApp.abrir(getApplication()) } }
                }
            }
            // A descrição ou o tipo mudou enquanto esperava: esta resposta é velha
            if (tipo != tipoAlvo || descricao != texto) return@launch
            // A sugerida vem primeiro na grade; o resto segue o critério de sempre (uso, nome)
            rankingIa = listOfNotNull(ia)
            // O que a própria IA pôs antes não é escolha da pessoa e pode ser trocado
            val atual = categoriaSelecionada
            val daPessoa = atual?.takeIf { it.id != sugeridaPelaIaId }
            val escolhida = escolherSugestao(memoria, ia, categorias.value, daPessoa)
            if (daPessoa == null && escolhida != null) {
                categoriaSelecionada = escolhida
                sugeridaPelaIaId = if (memoria == null) escolhida.id else null
            } else if (daPessoa == null && escolhida == null) {
                limparPreSelecaoDaIa()
            }
        }
    }

    /** Tira a pré-seleção (e o ✦) só se a categoria atual ainda é a que a IA pôs; escolha da pessoa nunca sai. */
    private fun limparPreSelecaoDaIa() {
        val idDaIa = sugeridaPelaIaId ?: return
        if (categoriaSelecionada?.id == idDaIa) categoriaSelecionada = null
        sugeridaPelaIaId = null
    }

    fun onValorChange(novoValor: String) {
        valor = novoValor
    }

    fun onDataChange(novaData: LocalDate) {
        data = novaData
    }

    fun onCategoriaChange(categoria: Categoria?) {
        categoriaSelecionada = categoria
        sugeridaPelaIaId = null
    }

    fun onDescricaoChange(novaDescricao: String) {
        descricao = novaDescricao
        sugerirCategoria(novaDescricao, tipo, ATRASO_SUGESTAO_MS, usarMemoria = false)
    }

    fun onCartaoSelecionado(id: Long) {
        cartaoIdSelecionado = id
    }

    fun onFormaPagamentoChange(novaForma: FormaPagamento) {
        formaPagamento = novaForma
        // Só o crédito parcela; a recorrência vale no débito também
        if (novaForma != FormaPagamento.CARTAO_CREDITO) ehParcelado = false
    }

    fun onParceladoChange(parcelado: Boolean) {
        ehParcelado = parcelado
        if (parcelado) ehRecorrente = false
    }

    fun onNumeroParcelasChange(parcelas: String) {
        numeroParcelas = parcelas.filter { it.isDigit() }.take(2)
    }

    fun onRecorrenteChange(recorrente: Boolean) {
        ehRecorrente = recorrente
        if (recorrente) ehParcelado = false
    }

    fun salvar(
        nomeCategoriaDigitada: String,
        iconeNovaCategoria: String? = null,
        aoErro: (String) -> Unit = {},
        aoSalvarComSucesso: () -> Unit
    ) {
        if (salvando || concluido) return
        val valorNumerico = valor.replace(".", "").replace(',', '.').toDoubleOrNull() ?: 0.0
        if (valorNumerico <= 0.0) {
            aoErro("Informe o valor")
            return
        }
        if (descricao.isBlank()) {
            aoErro("Informe a descrição")
            return
        }
        if (parcelasInvalidas) return

        val ehCredito = formaPagamento == FormaPagamento.CARTAO_CREDITO
        if (ehCredito && cartaoIdSelecionado == null) {
            aoErro("Escolha um cartão")
            return
        }
        if (categoriaSelecionada?.let { it.tipo != tipo } == true) {
            aoErro(if (tipo == TipoTransacao.DESPESA) "Escolha uma categoria de gasto" else "Escolha uma categoria de ganho")
            return
        }

        salvando = true
        viewModelScope.launch {
            try {
                // Compra no crédito sempre precisa de um cartão válido, senão ficaria fora de qualquer fatura
                val cartaoIdAsLong = if (ehCredito) cartaoIdSelecionado else null
                val cartao = if (cartaoIdAsLong != null) repository.obterCartaoSync(cartaoIdAsLong) else null
                if (ehCredito && cartao == null) {
                    aoErro("Cartão não encontrado")
                    return@launch
                }

                var catId = categoriaSelecionada?.id
                if (catId == null && nomeCategoriaDigitada.isNotBlank()) {
                    val nomeTratado = nomeCategoriaDigitada.trim()
                    val novaCat = Categoria(nome = nomeTratado, tipo = tipo, icone = iconeNovaCategoria)
                    catId = repository.salvarCategoria(novaCat)
                }
                if (catId == null) {
                    aoErro("Escolha uma categoria")
                    return@launch
                }
                val nomeFinal = descricao.trim()

                val diaFechamento = cartao?.diaFechamento ?: 31
                val mesFatura = if (ehCredito) {
                    mesDaFaturaDaCompra(data, diaFechamento)
                } else {
                    YearMonth.from(data)
                }
                val anoBase = mesFatura.year
                val mesBase = mesFatura.monthValue
                val anoMesFormatado = String.format(Locale.ROOT, "%04d-%02d", anoBase, mesBase)

                if (ehRecorrente) {
                    repository.salvarAssinaturaCartao(
                        nome = nomeFinal,
                        valor = valorNumerico,
                        categoriaId = catId,
                        diaDoMes = data.dayOfMonth,
                        cartaoId = cartaoIdAsLong,
                        tipo = tipo,
                        // A cobrança fica na data escolhida; o gerador põe na fatura pelo fechamento
                        dataInicio = data,
                        formaPagamento = formaPagamento
                    )
                } else if (formaPagamento == FormaPagamento.CARTAO_CREDITO && ehParcelado) {
                    val totalParcelasInt = numeroParcelas.toIntOrNull() ?: 1
                    repository.salvarCompraParcelada(
                        descricaoBase = nomeFinal,
                        valorTotalOuParcela = valorNumerico,
                        tipoCalculo = "TOTAL",
                        numeroParcelas = totalParcelasInt,
                        categoriaId = catId,
                        cartaoId = cartaoIdAsLong,
                        diaVencimento = cartao?.diaVencimento ?: data.dayOfMonth,
                        diaFechamento = diaFechamento,
                        anoInicio = anoBase,
                        mesInicio = mesBase,
                        dataCompra = data
                    )
                } else {
                    val transacao = Transacao(
                        valorCentavos = reaisEmCentavos(valorNumerico),
                        data = data,
                        categoriaId = catId,
                        tipo = tipo,
                        descricao = nomeFinal,
                        formaPagamento = formaPagamento,
                        cartaoId = cartaoIdAsLong,
                        anoMes = anoMesFormatado,
                        numeroParcela = 1,
                        totalParcelas = 1,
                        grupoParcelamentoId = null
                    )
                    repository.salvarTransacao(transacao)
                }
                // O lançamento já entrou: se só a memória falhar, avisar erro levaria a pessoa a gravar em dobro
                estabelecimentoDetectado?.let {
                    tentarGravar("Falha ao lembrar a categoria", aoErro = {}) { repository.lembrarCategoria(it, tipo, catId) }
                }
                concluido = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("NovaTransacao", ERRO_AO_SALVAR, e)
                aoErro(ERRO_AO_SALVAR)
            } finally {
                salvando = false
            }
            if (concluido) aoSalvarComSucesso()
        }
    }
}
