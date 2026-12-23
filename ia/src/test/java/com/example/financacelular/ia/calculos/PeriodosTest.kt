package com.example.financacelular.ia.calculos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class PeriodosTest {
    private val hoje = LocalDate.of(2026, 11, 28)
    private fun p(c: String, mes: YearMonth = YearMonth.of(2026, 11), h: LocalDate = hoje) = resolverPeriodo(c, mes, h)!!

    @Test fun `semana comeca na segunda`() =
        assertEquals(LocalDate.of(2026, 11, 23) to hoje, p("semana").let { it.inicio to it.fim })

    @Test fun `semana atravessa o mes`() =
        assertEquals(LocalDate.of(2026, 11, 30), p("semana", YearMonth.of(2026, 12), LocalDate.of(2026, 12, 2)).inicio)

    @Test fun `ultimos 3 atravessa o ano`() = assertEquals(
        listOf("2025-11", "2025-12", "2026-01"),
        p("ultimos_3", YearMonth.of(2026, 1), LocalDate.of(2026, 1, 10)).meses.map { it.toString() },
    )

    @Test fun rotulos() {
        assertEquals("novembro", p("atual").rotulo)
        assertEquals("outubro de 2025", p("2025-10").rotulo)
        assertEquals("2025", p("ano_anterior").rotulo)
        assertEquals("semana passada", p("semana_anterior").rotulo)
    }

    @Test fun `ultimos N meses vale para qualquer N`() {
        assertEquals(4 to "últimos 4 meses", p("ultimos_4").let { it.meses.size to it.rotulo })
        assertNull(resolverPeriodo("ultimos_0", YearMonth.of(2026, 11), hoje))
        assertNull(resolverPeriodo("ultimos_x", YearMonth.of(2026, 11), hoje))
    }

    @Test fun invalido() = assertNull(resolverPeriodo("amanha", YearMonth.of(2026, 11), hoje))

    @Test fun `reconhece quem pede o historico inteiro`() {
        listOf(
            "quanto gastei desde sempre?", "Média mensal de transporte em todo o período", "quanto gastei no histórico todo",
            "meu maior gasto de todos os tempos", "quanto recebi desde o começo", "gastos desde que comecei a usar o app",
            "quanto foi com Lazer na vida toda", "e em todo o meu histórico?",
            "desde o primeiro registro até hoje quanto gastei", "gasto por mês no período inteiro",
        ).forEach { assertTrue(it, pedeTodoOHistorico(it)) }
        // quem diz um período específico fica com ele
        listOf(
            "quanto gastei esse mês", "quanto gastei desde o começo do ano", "desde o início de outubro quanto foi",
            "quanto gastei desde sempre e em outubro", "em 2025 gastei quanto no período todo", "gastei o dia todo",
            "todos os gastos do mês passado", "média mensal de transporte", "quanto foi no período todo da semana passada",
        ).forEach { assertFalse(it, pedeTodoOHistorico(it)) }
    }
}
