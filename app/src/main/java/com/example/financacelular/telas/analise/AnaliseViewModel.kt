package com.example.financacelular.telas.analise

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.financacelular.conteiner.MesSelecionado
import com.example.financacelular.conteiner.fabrica
import com.example.financacelular.data.repositorios.Repositorios
import com.example.financacelular.dominio.formato.somaEmReais
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao
import com.example.financacelular.dominio.regras.AportesDoPeriodo
import com.example.financacelular.dominio.regras.FluxoDoPeriodo
import com.example.financacelular.dominio.regras.Periodo
import com.example.financacelular.dominio.regras.acumuladoPorDia
import com.example.financacelular.dominio.regras.calcularAportes
import com.example.financacelular.dominio.regras.calcularFluxo
import com.example.financacelular.dominio.regras.lancamentosRealizados
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

class AnaliseViewModel(private val dados: Repositorios, private val mes: MesSelecionado) : ViewModel() {
    /** Intervalo personalizado; `null` = a Análise segue o mês global do cabeçalho. */
    private val _personalizado = MutableStateFlow<Periodo?>(null)

    private val _periodo: StateFlow<Periodo> = combine(mes.mes, _personalizado) { mes, custom ->
        custom ?: Periodo.mes(mes)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, Periodo.mes(mes.mes.value))
    val periodo: StateFlow<Periodo> = _periodo

    /** Transações que entram nas contas da Análise para o [periodo]: sem pagamento de fatura, sem futuras nem fatura em aberto. */
    private fun transacoesValidas(periodo: Periodo, todas: List<Transacao>, categorias: List<Categoria>): List<Transacao> =
        lancamentosRealizados(periodo, todas, categorias, LocalDate.now())

    private val transacoesValidasDoPeriodo = combine(
        _periodo,
        dados.lancamentos.listarTransacoes(),
        dados.categorias.listarCategorias()
    ) { periodo, todas, categorias ->
        transacoesValidas(periodo, todas, categorias)
    }.flowOn(Dispatchers.Default)
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 1)

    val despesasPorCategoria: StateFlow<List<ItemGastoCategoria>> = combine(transacoesValidasDoPeriodo, dados.categorias.listarCategorias()) { transacoes, categorias ->
        totaisPorCategoria(transacoes, categorias, TipoTransacao.DESPESA)
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val receitasPorCategoria: StateFlow<List<ItemGastoCategoria>> = combine(transacoesValidasDoPeriodo, dados.categorias.listarCategorias()) { transacoes, categorias ->
        totaisPorCategoria(transacoes, categorias, TipoTransacao.RECEITA)
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val totalDespesasPeriodo: StateFlow<Double> = transacoesValidasDoPeriodo.map { transacoes ->
        transacoes.filter { it.tipo == TipoTransacao.DESPESA }.somaEmReais { it.valorCentavos }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    val totalReceitasPeriodo: StateFlow<Double> = transacoesValidasDoPeriodo.map { transacoes ->
        transacoes.filter { it.tipo == TipoTransacao.RECEITA }.somaEmReais { it.valorCentavos }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    /** Fluxo de caixa do período escolhido na tela, com o período anterior do mesmo tamanho para a variação; `null` enquanto carrega. */
    val fluxo: StateFlow<FluxoDoPeriodo?> = combine(
        _periodo,
        dados.lancamentos.listarTransacoes(),
        dados.categorias.listarCategorias()
    ) { periodo, todas, categorias ->
        calcularFluxo(
            transacoes = transacoesValidas(periodo, todas, categorias),
            transacoesAnteriores = transacoesValidas(periodo.deslocar(-1), todas, categorias),
            periodo = periodo
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val topDespesas: StateFlow<List<TopDespesaItem>> = combine(transacoesValidasDoPeriodo, dados.categorias.listarCategorias()) { transacoes, categorias ->
        maioresDespesas(transacoes, categorias)
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Aportes do período escolhido na tela; `null` enquanto carrega. */
    val aportes: StateFlow<AportesDoPeriodo?> = combine(_periodo, dados.planejamento.listarInvestimentos()) { periodo, lista ->
        calcularAportes(lista, periodo)
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** Acumulado por dia, do início do período até hoje (ou o fim); o último valor é igual ao total exibido. */
    data class SerieDoPeriodo(
        val entradas: List<Float> = emptyList(),
        val saidas: List<Float> = emptyList()
    )

    val serieDoPeriodo: StateFlow<SerieDoPeriodo> = combine(_periodo, transacoesValidasDoPeriodo) { periodo, lista ->
        val ultimoDia = minOf(periodo.fim, LocalDate.now())
        if (ultimoDia.isBefore(periodo.inicio)) return@combine SerieDoPeriodo()
        val quantidade = (ChronoUnit.DAYS.between(periodo.inicio, ultimoDia) + 1).toInt()
        fun acumular(tipo: TipoTransacao) = acumuladoPorDia(lista, tipo, periodo.inicio, quantidade)

        SerieDoPeriodo(acumular(TipoTransacao.RECEITA), acumular(TipoTransacao.DESPESA))
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SerieDoPeriodo())

    /** Mês global: anda o mês de todas as telas. Intervalo personalizado: anda só o intervalo da Análise. */
    fun periodoAnterior() {
        val custom = _personalizado.value
        if (custom == null) mes.anterior() else _personalizado.value = custom.deslocar(-1)
    }

    fun periodoSeguinte() {
        val custom = _personalizado.value
        if (custom == null) mes.seguinte() else _personalizado.value = custom.deslocar(1)
    }

    /** Um mês inteiro vira o mês global (vale para todas as telas); qualquer outro intervalo fica só na Análise. */
    fun definirPeriodo(novo: Periodo) {
        if (novo.ehMesUnico) {
            _personalizado.value = null
            mes.definir(YearMonth.from(novo.inicio))
        } else {
            _personalizado.value = novo
        }
    }

    companion object {
        val Fabrica = fabrica { AnaliseViewModel(it.dados, it.mes) }
    }
}
