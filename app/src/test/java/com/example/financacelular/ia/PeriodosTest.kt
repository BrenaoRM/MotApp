package com.example.financacelular.ia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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

    @Test fun invalido() = assertNull(resolverPeriodo("amanha", YearMonth.of(2026, 11), hoje))
}
