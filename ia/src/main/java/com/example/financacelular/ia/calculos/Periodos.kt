package com.example.financacelular.ia.calculos

import com.example.financacelular.dominio.formato.NormalizacaoTexto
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
            rotulo.startsWith("últimos") -> "Nos $rotulo" + quaisMeses()
            " a " in rotulo -> "De $rotulo"
            porDia && UM_DIA.containsMatchIn(rotulo) -> "No dia $rotulo"
            else -> "Em $rotulo"
        }

    /** " (setembro a novembro)": quem pergunta "quais meses?" tem a resposta no próprio fato. */
    private fun quaisMeses(): String {
        val de = YearMonth.from(inicio)
        val ate = YearMonth.from(fim)
        if (de == ate) return ""
        fun nome(m: YearMonth, comAno: Boolean) =
            Perguntas.NOMES_DOS_MESES[m.monthValue - 1] + if (comAno) " de ${m.year}" else ""
        val comAno = de.year != ate.year
        return " (${nome(de, comAno)} a ${nome(ate, comAno)})"
    }

    private companion object {
        val UM_DIA = Regex("^\\d{1,2} de ")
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

/**
 * Do mês do intervalo, a partir de [dia], até o mês [ateMes], até [ateDia]. Sem nenhum dia, os meses inteiros, por
 * competência; com algum, pela data da compra (a ponta sem dia vai ao começo ou ao fim do mês). Pontas trocadas são
 * ordenadas. Sem [ateMes], ou com o mesmo mês nas duas pontas, vale como [recortarDias].
 */
fun Intervalo.recortar(dia: Int?, ateMes: YearMonth?, ateDia: Int?, hoje: LocalDate): Intervalo {
    if (ateMes == null || porDia || meses.size != 1) return recortarDias(dia, ateDia, hoje)
    val primeiro = meses.single()
    if (primeiro == ateMes) return recortarDias(dia ?: ateDia?.let { 1 }, ateDia, hoje)
    val (de, ate) = listOf(primeiro to dia, ateMes to ateDia).sortedBy { it.first }
    fun nome(m: YearMonth) = Perguntas.NOMES_DOS_MESES[m.monthValue - 1] + if (m.year == hoje.year) "" else " de ${m.year}"
    if (dia == null && ateDia == null) {
        return Intervalo(de.first.atDay(1), ate.first.atEndOfMonth(), false, "${nome(de.first)} a ${nome(ate.first)}")
    }
    val inicio = de.first.atDay((de.second ?: 1).coerceIn(1, de.first.lengthOfMonth()))
    val fim = ate.first.atDay((ate.second ?: 31).coerceIn(1, ate.first.lengthOfMonth()))
    val rotulo = "${inicio.dayOfMonth} de ${nome(de.first)} a ${fim.dayOfMonth} de ${nome(ate.first)}"
    return Intervalo(inicio, fim, true, rotulo)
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
        "ano" -> meses(YearMonth.of(mesAtual.year, 1), mesAtual, mesAtual.year.toString())
        "ano_anterior" -> (mesAtual.year - 1).let { meses(YearMonth.of(it, 1), YearMonth.of(it, 12), it.toString()) }
        // um ano ("2025"): inteiro, ou até o mês aberto se for o ano dele
        else -> if (codigo.startsWith("ultimos_")) {
            // o plano usa 3, 6 e 12; a pergunta pode pedir outro número
            codigo.substringAfter('_').toLongOrNull()?.takeIf { it in 1..60 }
                ?.let { meses(mesAtual.minusMonths(it - 1), mesAtual, "últimos $it meses") }
        } else if (codigo.length == 4 && codigo.all { it.isDigit() }) {
            val ano = codigo.toInt()
            meses(YearMonth.of(ano, 1), if (ano == mesAtual.year) mesAtual else YearMonth.of(ano, 12), codigo)
        } else {
            runCatching { mes(YearMonth.parse(codigo)) }.getOrNull()
        }
    }
}

/** Período "todo o histórico". O plano do modelo não o produz: o app o aplica quando a pergunta pede. */
const val TODO_O_HISTORICO = "tudo"

private val PEDE_TUDO = Regex(
    """\b(desde sempre|de todos os tempos|vida (toda|inteira)|todo o (meu )?(periodo|historico)|""" +
        """(periodo|historico) (todo|inteiro|completo)|desde o (comeco|inicio)(?! d)|""" +
        """desde o primeiro (registro|lancamento)|desde que (comecei|instalei|uso|baixei))\b""",
)

/** Um período específico dito junto vale mais que o "desde sempre". */
private val PERIODO_DITO = Regex(
    """\b(janeiro|fevereiro|marco|abril|maio|junho|julho|agosto|setembro|outubro|novembro|dezembro|20\d\d|""" +
        """hoje|ontem|semana|passad[oa]|ultim\w*|(esse|este|neste|nesse|deste|desse|do|no) (mes|ano))\b""",
)

fun pedeTodoOHistorico(pergunta: String): Boolean {
    val t = NormalizacaoTexto.semAcento(pergunta.lowercase()).replace(Regex("[^a-z0-9]+"), " ")
    return PEDE_TUDO.containsMatchIn(t) && !PERIODO_DITO.containsMatchIn(t.replace(Regex("ate (hoje|agora)"), " "))
}
