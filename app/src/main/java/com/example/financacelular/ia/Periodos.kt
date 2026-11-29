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
            porDia && UM_DIA.containsMatchIn(rotulo) -> "No dia $rotulo"
            porDia && VARIOS_DIAS.containsMatchIn(rotulo) -> "De $rotulo"
            else -> "Em $rotulo"
        }

    private companion object {
        val UM_DIA = Regex("^\\d{1,2} de ")
        val VARIOS_DIAS = Regex("^\\d{1,2} a ")
    }
}

/**
 * Os dias [dia]..[ateDia] do mês do intervalo, filtrando pela data da compra. Dia além do fim do mês vira o último.
 * Sem [dia], ou num intervalo que não é um mês só, devolve o próprio intervalo.
 */
fun Intervalo.recortarDias(dia: Int?, ateDia: Int?, hoje: LocalDate): Intervalo {
    if (dia == null || porDia || meses.size != 1) return this
    val mes = meses.single()
    val de = dia.coerceIn(1, mes.lengthOfMonth())
    val ate = (ateDia ?: de).coerceIn(de, mes.lengthOfMonth())
    val nome = Perguntas.NOMES_DOS_MESES[mes.monthValue - 1] + if (mes.year == hoje.year) "" else " de ${mes.year}"
    return Intervalo(mes.atDay(de), mes.atDay(ate), true, if (de == ate) "$de de $nome" else "$de a $ate de $nome")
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
        // um ano ("2025"): inteiro, ou até o mês aberto se for o ano dele
        else -> if (codigo.length == 4 && codigo.all { it.isDigit() }) {
            val ano = codigo.toInt()
            meses(YearMonth.of(ano, 1), if (ano == mesAtual.year) mesAtual else YearMonth.of(ano, 12), codigo)
        } else {
            runCatching { mes(YearMonth.parse(codigo)) }.getOrNull()
        }
    }
}
