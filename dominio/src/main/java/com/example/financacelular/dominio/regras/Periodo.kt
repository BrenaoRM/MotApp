package com.example.financacelular.dominio.regras

import com.example.financacelular.dominio.formato.FORMATO_DATA_CURTA
import com.example.financacelular.dominio.formato.FORMATO_DIA_MES
import com.example.financacelular.dominio.formato.LocalePtBr
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit

/** Intervalo de datas (inclusive) analisado na tela de Análise. */
data class Periodo(val inicio: LocalDate, val fim: LocalDate) {
    val dias: Int get() = (ChronoUnit.DAYS.between(inicio, fim) + 1).toInt()
    val mesesFechados: Boolean get() = inicio.dayOfMonth == 1 && fim == YearMonth.from(fim).atEndOfMonth()
    val quantidadeDeMeses: Int get() = (fim.year - inicio.year) * 12 + fim.monthValue - inicio.monthValue + 1
    val ehMesUnico: Boolean get() = mesesFechados && quantidadeDeMeses == 1

    /** Período vizinho do mesmo tamanho: meses fechados andam de mês em mês; o resto anda pelo número de dias. */
    fun deslocar(direcao: Int): Periodo =
        if (mesesFechados) {
            val meses = quantidadeDeMeses
            val novoInicio = inicio.plusMonths((direcao * meses).toLong())
            Periodo(novoInicio, YearMonth.from(novoInicio).plusMonths(meses - 1L).atEndOfMonth())
        } else {
            val passo = (direcao * dias).toLong()
            Periodo(inicio.plusDays(passo), fim.plusDays(passo))
        }

    companion object {
        fun mes(anoMes: YearMonth) = Periodo(anoMes.atDay(1), anoMes.atEndOfMonth())
    }
}

fun atalhosDePeriodo(hoje: LocalDate = LocalDate.now()): List<Pair<String, Periodo>> {
    val mes = YearMonth.from(hoje)
    return listOf(
        "Este mês" to Periodo.mes(mes),
        "Mês passado" to Periodo.mes(mes.minusMonths(1)),
        "Últimos 3 meses" to Periodo(mes.minusMonths(2).atDay(1), mes.atEndOfMonth()),
        "Este ano" to Periodo(LocalDate.of(hoje.year, 1, 1), LocalDate.of(hoje.year, 12, 31)),
        "Últimos 12 meses" to Periodo(mes.minusMonths(11).atDay(1), mes.atEndOfMonth())
    )
}

/** "Novembro 2026" para um mês; o nome do atalho quando é um; senão "05/11 – 15/11/26". */
fun Periodo.rotulo(): String {
    if (ehMesUnico) {
        return inicio.month.getDisplayName(TextStyle.FULL, LocalePtBr).replaceFirstChar { it.uppercase() } + " " + inicio.year
    }
    atalhosDePeriodo().firstOrNull { it.second == this }?.let { return it.first }
    return inicio.format(FORMATO_DIA_MES) + " – " + fim.format(FORMATO_DATA_CURTA)
}

private fun LocalDate.mesCurto(): String = month.getDisplayName(TextStyle.SHORT, LocalePtBr).removeSuffix(".")

/** Linha grande do cabeçalho: "Novembro" para um mês; "3 meses" para meses fechados; senão "05–15 nov" ou "05/11 – 03/12". */
fun Periodo.tituloCurto(): String = when {
    ehMesUnico -> inicio.month.getDisplayName(TextStyle.FULL, LocalePtBr).replaceFirstChar { it.uppercase() }
    mesesFechados -> "$quantidadeDeMeses meses"
    inicio == fim -> "%02d %s".format(inicio.dayOfMonth, inicio.mesCurto())
    YearMonth.from(inicio) == YearMonth.from(fim) -> "%02d–%02d %s".format(inicio.dayOfMonth, fim.dayOfMonth, inicio.mesCurto())
    else -> inicio.format(FORMATO_DIA_MES) + " – " + fim.format(FORMATO_DIA_MES)
}

/** Linha pequena do cabeçalho: o ano ("2026", ou "2025–2026"); para vários meses fechados, "set–nov 2026". */
fun Periodo.subtituloCurto(): String {
    val anos = if (inicio.year == fim.year) inicio.year.toString() else "${inicio.year}–${fim.year}"
    return when {
        !mesesFechados || ehMesUnico -> anos
        inicio.year == fim.year -> "${inicio.mesCurto()}–${fim.mesCurto()} ${inicio.year}"
        else -> "${inicio.mesCurto()} ${inicio.year} – ${fim.mesCurto()} ${fim.year}"
    }
}
