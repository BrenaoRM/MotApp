package com.example.financacelular.ia

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

/** [porDia] = filtra pela data da compra; senão, pelo mês de competência. */
data class Intervalo(val inicio: LocalDate, val fim: LocalDate, val porDia: Boolean, val rotulo: String) {
    val meses: List<YearMonth>
        get() = generateSequence(YearMonth.from(inicio)) { it.plusMonths(1) }.takeWhile { it <= YearMonth.from(fim) }.toList()

    /** O começo de frase que cita o período ("Em novembro", "Na semana passada"). */
    val abertura: String
        get() = when {
            rotulo == "hoje" || rotulo == "ontem" || rotulo == "esta semana" -> rotulo.replaceFirstChar { it.uppercase() }
            rotulo == "semana passada" -> "Na $rotulo"
            rotulo.startsWith("últimos") -> "Nos $rotulo"
            else -> "Em $rotulo"
        }
}

/** Códigos do contrato 2. Dias contam a partir de [hoje]; meses, a partir de [mesAtual] (o mês aberto no app). */
fun resolverPeriodo(codigo: String, mesAtual: YearMonth, hoje: LocalDate): Intervalo? {
    fun dias(inicio: LocalDate, fim: LocalDate, rotulo: String) = Intervalo(inicio, fim, true, rotulo)
    fun meses(de: YearMonth, ate: YearMonth, rotulo: String) = Intervalo(de.atDay(1), ate.atEndOfMonth(), false, rotulo)
    fun mes(m: YearMonth): Intervalo {
        val nome = Perguntas.NOMES_DOS_MESES[m.monthValue - 1]
        return meses(m, m, if (m.year == hoje.year) nome else "$nome de ${m.year}")
    }
    val segunda = hoje.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    return when (codigo) {
        "hoje" -> dias(hoje, hoje, "hoje")
        "ontem" -> dias(hoje.minusDays(1), hoje.minusDays(1), "ontem")
        "semana" -> dias(segunda, hoje, "esta semana")
        "semana_anterior" -> dias(segunda.minusWeeks(1), segunda.minusDays(1), "semana passada")
        "atual" -> mes(mesAtual)
        "anterior" -> mes(mesAtual.minusMonths(1))
        "ultimos_3", "ultimos_6", "ultimos_12" -> {
            val n = codigo.substringAfter('_').toLong()
            meses(mesAtual.minusMonths(n - 1), mesAtual, "últimos $n meses")
        }
        "ano" -> meses(YearMonth.of(mesAtual.year, 1), mesAtual, mesAtual.year.toString())
        "ano_anterior" -> (mesAtual.year - 1).let { meses(YearMonth.of(it, 1), YearMonth.of(it, 12), it.toString()) }
        else -> runCatching { mes(YearMonth.parse(codigo)) }.getOrNull()
    }
}
