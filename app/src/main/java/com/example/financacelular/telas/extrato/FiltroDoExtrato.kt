package com.example.financacelular.telas.extrato

import com.example.financacelular.dominio.formato.arredondadoACentavos
import com.example.financacelular.dominio.formato.somaEmReais
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.FormaPagamento
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao
import com.example.financacelular.dominio.regras.Periodo
import com.example.financacelular.dominio.regras.ehCompraNoCartao
import java.time.LocalDate

/** O que a pessoa escolheu ver no Extrato; null e texto em branco não filtram. */
internal data class FiltroDoExtrato(
    val periodo: Periodo,
    val tipo: TipoTransacao? = null,
    val categoriaId: Long? = null,
    val busca: String = ""
)

internal data class DiaDoExtrato(val data: LocalDate, val transacoes: List<Transacao>) {
    /** Ganhos menos gastos do dia. */
    val saldo: Double
        get() = transacoes.somaEmReais { if (it.tipo == TipoTransacao.DESPESA) -it.valorCentavos else it.valorCentavos }
            .arredondadoACentavos()
}

/** As três partes da lista, já em dias, na ordem em que aparecem. */
internal data class SecoesDoExtrato(
    val realizados: List<DiaDoExtrato>,
    /** Crédito já comprado, com a fatura ainda não paga: separado do que tem data futura. */
    val naFatura: List<DiaDoExtrato>,
    val proximos: List<DiaDoExtrato>
)

internal fun List<DiaDoExtrato>.quantidade(): Int = sumOf { it.transacoes.size }

internal fun LancamentosDoExtrato.emSecoes(
    filtro: FiltroDoExtrato,
    categorias: List<Categoria>,
    hoje: LocalDate
): SecoesDoExtrato {
    val nomes = categorias.associate { it.id to it.nome }
    val (naFatura, proximos) = pendentes.filter { filtro.aceita(it, nomes[it.categoriaId]) }
        .partition { it.ehCompraNoCartao() && !it.data.isAfter(hoje) }
    return SecoesDoExtrato(
        realizados = realizados.filter { filtro.aceita(it, nomes[it.categoriaId]) }.sortedByDescending { it.data }.porDia(),
        naFatura = naFatura.sortedByDescending { it.data }.porDia(),
        proximos = proximos.sortedBy { it.data }.porDia()
    )
}

private fun List<Transacao>.porDia(): List<DiaDoExtrato> = groupBy { it.data }.map { (data, doDia) -> DiaDoExtrato(data, doDia) }

private fun FiltroDoExtrato.aceita(t: Transacao, nomeDaCategoria: String?): Boolean =
    (tipo == null || t.tipo == tipo) &&
        (categoriaId == null || t.categoriaId == categoriaId) &&
        (busca.isBlank() || t.descricao?.contains(busca, ignoreCase = true) == true ||
            nomeDaCategoria?.contains(busca, ignoreCase = true) == true) &&
        periodo.inclui(t)

/** Pela data do lançamento ou, no crédito, também pelo mês da fatura (que conta como o dia 1). */
private fun Periodo.inclui(t: Transacao): Boolean {
    val dataDaFatura = t.anoMes?.takeIf { t.formaPagamento == FormaPagamento.CARTAO_CREDITO }?.let(::primeiroDiaDoMes)
    return t.data in inicio..fim || (dataDaFatura != null && dataDaFatura in inicio..fim)
}

private fun primeiroDiaDoMes(anoMes: String): LocalDate? = try {
    val (ano, mes) = anoMes.split("-").map { it.toInt() }
    LocalDate.of(ano, mes, 1)
} catch (_: Exception) {
    null
}
