package com.example.financacelular.dominio.regras

import com.example.financacelular.dominio.modelo.CartaoEntity
import java.time.LocalDate
import java.time.YearMonth

/**
 * Data em que o pagamento de uma fatura aparece no calendário/extrato.
 * - Fatura paga dentro do próprio mês dela (mês da fatura ou mês do vencimento): vale o dia em que foi paga.
 * - Fatura de outro mês paga fora do mês dela: vale o dia de vencimento da fatura.
 * Se o cartão não for encontrado, usa o dia em que foi paga.
 */
internal fun dataDoPagamentoDeFatura(cartao: CartaoEntity?, anoMes: String, hoje: LocalDate): LocalDate {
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
internal fun dividirEmParcelas(total: Double, n: Int): List<Double> {
    if (n <= 0) return emptyList()
    val centavos = Math.round(total * 100)
    val base = centavos / n
    val resto = centavos % n
    return List(n) { i -> (if (i == 0) base + resto else base) / 100.0 }
}
