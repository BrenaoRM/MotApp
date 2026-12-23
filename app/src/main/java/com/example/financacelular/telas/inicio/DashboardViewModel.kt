package com.example.financacelular.telas.inicio

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.financacelular.conteiner.MesSelecionado
import com.example.financacelular.conteiner.fabrica
import com.example.financacelular.data.repositorios.Repositorios
import com.example.financacelular.dominio.formato.FORMATO_ANO_MES
import com.example.financacelular.dominio.formato.somaEmReais
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao
import com.example.financacelular.dominio.regras.Periodo
import com.example.financacelular.dominio.regras.acumuladoPorDia
import com.example.financacelular.dominio.regras.faturasProximasDoVencimento
import com.example.financacelular.dominio.regras.lancamentosRealizados
import com.example.financacelular.telas.graficos.TotalMensalInvestimento
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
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

class DashboardViewModel(private val dados: Repositorios, private val mes: MesSelecionado) : ViewModel() {
    private val _mesSelecionado: StateFlow<YearMonth> = mes.mes
    val mesSelecionado: StateFlow<YearMonth> = _mesSelecionado

    private var alertaJaExibidoNestaSessao = false
    private val _triggerVerificacao = MutableStateFlow(0)

    // Alerta se QUALQUER cartão tem fatura em aberto (com valor) vencendo em até 2 dias
    val alertaFaturaPendente: StateFlow<Boolean> = combine(
        dados.cartoes.listarTodosCartoes(),
        dados.lancamentos.listarTransacoes(),
        _triggerVerificacao
    ) { cartoes, transacoes, _ ->
        if (alertaJaExibidoNestaSessao) return@combine false
        faturasProximasDoVencimento(cartoes, transacoes).isNotEmpty()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    fun marcarAlertaComoExibido() {
        alertaJaExibidoNestaSessao = true
        _triggerVerificacao.value += 1
    }

    private val transacoesFiltradasDoMes: Flow<List<Transacao>> = combine(
        _mesSelecionado,
        dados.lancamentos.listarTransacoes(),
        dados.categorias.listarCategorias()
    ) { mes, todas, categorias ->
        lancamentosRealizados(Periodo.mes(mes), todas, categorias, LocalDate.now())
    }.flowOn(Dispatchers.Default)
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 1)

    val totalDespesas: StateFlow<Double> = transacoesFiltradasDoMes
        .map { lista -> lista.filter { it.tipo == TipoTransacao.DESPESA }.somaEmReais { it.valorCentavos } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    val totalReceitas: StateFlow<Double> = transacoesFiltradasDoMes
        .map { lista -> lista.filter { it.tipo == TipoTransacao.RECEITA }.somaEmReais { it.valorCentavos } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.0)

    /** Acumulado por dia (índice 0 = dia 1) até [ultimoDia]; o último valor é igual ao total exibido. */
    data class SerieDoMes(
        val entradas: List<Float> = emptyList(),
        val saidas: List<Float> = emptyList()
    )

    val serieDoMes: StateFlow<SerieDoMes> = combine(_mesSelecionado, transacoesFiltradasDoMes) { mes, lista ->
        val hoje = LocalDate.now()
        val ultimoDia = if (mes == YearMonth.from(hoje)) hoje.dayOfMonth else mes.lengthOfMonth()
        fun acumular(tipo: TipoTransacao) = acumuladoPorDia(lista, tipo, mes.atDay(1), ultimoDia)

        SerieDoMes(acumular(TipoTransacao.RECEITA), acumular(TipoTransacao.DESPESA))
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SerieDoMes())

    /** Aportes dos 6 meses que terminam no mês selecionado (meses sem aporte valem 0); o último item é o mês exibido. */
    val aportesDosUltimosMeses: StateFlow<List<TotalMensalInvestimento>> = combine(
        _mesSelecionado,
        dados.planejamento.listarInvestimentos()
    ) { mes, investimentos ->
        val totaisPorMes = investimentos.groupBy { it.anoMes }.mapValues { (_, invs) -> invs.somaEmReais { it.valorInvestidoCentavos } }
        (5 downTo 0).map { atras ->
            val anoMes = mes.minusMonths(atras.toLong()).format(FORMATO_ANO_MES)
            TotalMensalInvestimento(anoMes, totaisPorMes[anoMes] ?: 0.0)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val categorias: StateFlow<List<Categoria>> = dados.categorias.listarCategorias()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val resumoDoMes: StateFlow<List<ResumoMovimentacao>> = combine(
        transacoesFiltradasDoMes,
        categorias
    ) { transacoesMes, listaCategorias ->
        resumirPorCategoria(transacoesMes, listaCategorias)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    companion object {
        val Fabrica = fabrica { DashboardViewModel(it.dados, it.mes) }
    }
}
