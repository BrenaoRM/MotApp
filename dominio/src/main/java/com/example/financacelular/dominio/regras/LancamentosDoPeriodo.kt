package com.example.financacelular.dominio.regras

import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/**
 * Lançamentos que entram nas contas do Início e da Análise para o [periodo]: sem pagamento de fatura, sem futuros nem
 * fatura em aberto. A compra no cartão aparece na categoria "Fatura", se ela existir.
 */
fun lancamentosRealizados(
    periodo: Periodo,
    todas: List<Transacao>,
    categorias: List<Categoria>,
    hoje: LocalDate
): List<Transacao> {
    val primeiroAnoMes = YearMonth.from(periodo.inicio).toString()
    val ultimoAnoMes = YearMonth.from(periodo.fim).toString()
    val faturasPagas = conjuntoFaturasPagas(todas)
    val categoriaFaturaId = idDaCategoriaFatura(categorias)

    return todas.filter { t ->
        // Meses fechados seguem o mês de competência (fatura do cartão); intervalo livre segue a data
        val ehDoPeriodo = if (periodo.mesesFechados) {
            val anoMesTransacao = t.anoMes ?: t.data.toString().take(7)
            anoMesTransacao >= primeiroAnoMes && anoMesTransacao <= ultimoAnoMes
        } else {
            !t.data.isBefore(periodo.inicio) && !t.data.isAfter(periodo.fim)
        }
        if (!ehDoPeriodo) return@filter false
        t.estaRealizada(faturasPagas, hoje)
    }.map { t ->
        t.comCategoriaDaFatura(categoriaFaturaId)
    }
}

/**
 * Soma acumulada dos lançamentos do [tipo] em cada um dos [dias] a partir de [inicio] (índice 0 = primeiro dia); o último
 * valor é igual ao total. Compra no crédito pode ter data fora do período da fatura: conta no dia mais próximo.
 */
fun acumuladoPorDia(lancamentos: List<Transacao>, tipo: TipoTransacao, inicio: LocalDate, dias: Int): List<Float> {
    val porDia = DoubleArray(dias)
    lancamentos.filter { it.tipo == tipo }.forEach { t ->
        val indice = ChronoUnit.DAYS.between(inicio, t.data).toInt().coerceIn(0, dias - 1)
        porDia[indice] += t.valor
    }
    var soma = 0.0
    return porDia.map { soma += it; soma.toFloat() }
}
