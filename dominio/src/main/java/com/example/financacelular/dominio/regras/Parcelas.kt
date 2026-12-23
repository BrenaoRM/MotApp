package com.example.financacelular.dominio.regras

import com.example.financacelular.dominio.formato.FORMATO_ANO_MES
import com.example.financacelular.dominio.formato.reaisEmCentavos
import com.example.financacelular.dominio.modelo.CartaoEntity
import com.example.financacelular.dominio.modelo.FormaPagamento
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao
import java.time.LocalDate
import java.time.YearMonth

/**
 * Data em que o pagamento de uma fatura aparece no calendário/extrato.
 * - Fatura paga dentro do próprio mês dela (mês da fatura ou mês do vencimento): vale o dia em que foi paga.
 * - Fatura de outro mês paga fora do mês dela: vale o dia de vencimento da fatura.
 * Se o cartão não for encontrado, usa o dia em que foi paga.
 */
fun dataDoPagamentoDeFatura(cartao: CartaoEntity?, anoMes: String, hoje: LocalDate): LocalDate {
    if (cartao == null) return hoje
    val mesDaFatura = runCatching { YearMonth.parse(anoMes) }.getOrNull() ?: return hoje
    val vencimento = calcularVencimentoFatura(mesDaFatura, cartao.diaVencimento, cartao.diaFechamento)
    val mesDeHoje = YearMonth.from(hoje)
    val pagouNoMesDela = mesDeHoje == mesDaFatura || mesDeHoje == YearMonth.from(vencimento)
    return if (pagouNoMesDela) hoje else vencimento
}

/**
 * Divide [total] em [n] parcelas em centavos, de modo que a soma seja exatamente o total.
 * A primeira parcela absorve o resto da divisão (ex.: 100,00 em 3x = 33,34 / 33,33 / 33,33).
 */
fun dividirEmParcelas(total: Double, n: Int): List<Double> {
    if (n <= 0) return emptyList()
    val centavos = Math.round(total * 100)
    val base = centavos / n
    val resto = centavos % n
    return List(n) { i -> (if (i == 0) base + resto else base) / 100.0 }
}

/**
 * As parcelas de uma compra no cartão, uma por fatura a partir de [primeiraFatura]. Cada uma leva a data do vencimento
 * da sua fatura; o dia da compra fica em [dataCompra].
 */
fun montarCompraParcelada(
    descricaoBase: String,
    valorTotal: Double,
    numeroParcelas: Int,
    categoriaId: Long,
    cartaoId: Long?,
    diaVencimento: Int,
    diaFechamento: Int,
    primeiraFatura: YearMonth,
    dataCompra: LocalDate,
    grupoId: String,
): List<Transacao> = dividirEmParcelas(valorTotal, numeroParcelas).mapIndexed { i, valor ->
    val fatura = primeiraFatura.plusMonths(i.toLong())
    Transacao(
        valorCentavos = reaisEmCentavos(valor),
        data = calcularVencimentoFatura(fatura, diaVencimento, diaFechamento),
        categoriaId = categoriaId,
        tipo = TipoTransacao.DESPESA,
        descricao = "$descricaoBase (${i + 1}/$numeroParcelas)",
        formaPagamento = FormaPagamento.CARTAO_CREDITO,
        cartaoId = cartaoId,
        anoMes = fatura.format(FORMATO_ANO_MES),
        numeroParcela = i + 1,
        totalParcelas = numeroParcelas,
        grupoParcelamentoId = grupoId,
        dataCompra = dataCompra
    )
}
