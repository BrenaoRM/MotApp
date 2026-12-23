package com.example.financacelular.design.componentes

import com.example.financacelular.dominio.regras.HorarioDoEvento
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class TextoDoFimDoEventoTest {
    private val dia10 = LocalDate.of(2026, 12, 10)
    private fun texto(inicio: Int, fim: Int, dias: Long = 0, data: LocalDate = dia10) =
        textoDoFimEmOutroDia(data, HorarioDoEvento(LocalTime.of(inicio, 0), LocalTime.of(fim, 0), dias))

    @Test fun eventoCurtoContinuaComOMesmoTexto() {
        assertNull(texto(9, 10))
        assertEquals("Termina no dia seguinte.", texto(22, 1))
    }

    @Test fun eventoDeVariosDiasDizODiaEmQueTermina() {
        assertEquals("Termina no dia seguinte.", texto(14, 16, dias = 1))
        assertEquals("Termina em 12 de dez.", texto(14, 16, dias = 2))
        // Hora do fim antes da do início não é "dia seguinte" quando o evento dura mais
        assertEquals("Termina em 12 de dez.", texto(14, 9, dias = 2))
        assertEquals("Termina em 1 de jan.", texto(14, 16, dias = 2, data = LocalDate.of(2026, 12, 30)))
    }
}
