package com.example.financacelular.dominio.regras

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class HorarioDoEventoTest {
    private val dia10 = LocalDate.of(2026, 12, 10)
    private fun dez(dia: Int, hora: Int, minuto: Int = 0): LocalDateTime = LocalDateTime.of(2026, 12, dia, hora, minuto)
    private fun h(hora: Int, minuto: Int = 0): LocalTime = LocalTime.of(hora, minuto)

    private val doisDias = HorarioDoEvento.entre(dez(10, 14), dez(12, 16))

    // ---- mais de 24 h ----

    @Test fun mudarOInicioMantemADuracaoInteira() =
        assertEquals(dez(12, 17), doisDias.comInicio(h(15)).fimEm(dia10))

    @Test fun inicioTardeEmpurraOFimParaODiaSeguinte() =
        assertEquals(dez(13, 1), doisDias.comInicio(h(23)).fimEm(dia10))

    @Test fun inicioMaisCedoPuxaOFimParaODiaAnterior() {
        val ateMadrugada = HorarioDoEvento.entre(dez(10, 14), dez(12, 1))
        assertEquals(dez(11, 20), ateMadrugada.comInicio(h(9)).fimEm(dia10))
    }

    @Test fun mudarOTerminoMantemODiaDoFim() {
        assertEquals(dez(12, 18), doisDias.comFim(h(18)).fimEm(dia10))
        assertEquals(dez(12, 9), doisDias.comFim(h(9)).fimEm(dia10))
        // Passar por menos de 24 h não faz o dia do fim se perder na troca seguinte
        val umDia = HorarioDoEvento.entre(dez(10, 14), dez(11, 16))
        assertEquals(dez(11, 18), umDia.comFim(h(10)).comFim(h(18)).fimEm(dia10))
    }

    @Test fun mudarSoADataMantemADuracaoNaViradaDoAno() =
        assertEquals(LocalDateTime.of(2027, 1, 2, 17, 0), doisDias.comInicio(h(15)).fimEm(LocalDate.of(2026, 12, 31)))

    @Test fun mesmaHoraEmOutroDiaNaoEDuracaoZero() =
        assertEquals(2 * 1440L, doisDias.comFim(h(14)).duracaoMin)

    @Test fun atalhoDeDuracaoEncurtaOEventoLongo() {
        assertEquals(50 * 60L, doisDias.duracaoMin)
        assertEquals(dez(10, 16), doisDias.comDuracao(120).fimEm(dia10))
    }

    // ---- novo ou de até 24 h: como antes ----

    @Test fun eventoCurtoContinuaIgual() {
        val umaHora = HorarioDoEvento(h(9), h(10))
        assertEquals(dez(10, 10), umaHora.fimEm(dia10))
        assertEquals(HorarioDoEvento(h(23, 30), h(0, 30)), umaHora.comInicio(h(23, 30)))
        assertEquals(dez(11, 0, 30), umaHora.comInicio(h(23, 30)).fimEm(dia10))
        assertEquals(dez(11, 8), umaHora.comFim(h(8)).fimEm(dia10))
    }

    @Test fun das22A1TerminaNoDiaSeguinte() {
        val noite = HorarioDoEvento.entre(dez(10, 22), dez(11, 1))
        assertEquals(HorarioDoEvento(h(22), h(1)), noite)
        assertEquals(180L, noite.duracaoMin)
        assertEquals(dez(11, 1), noite.fimEm(dia10))
        assertEquals(dez(10, 23), noite.comInicio(h(20)).fimEm(dia10))
        assertEquals(dez(10, 23), noite.comFim(h(23)).fimEm(dia10))
    }

    @Test fun exatas24HorasContinuamComoAntes() {
        val umDia = HorarioDoEvento.entre(dez(10, 14), dez(11, 14))
        assertEquals(0L, umDia.duracaoMin)
        assertEquals(dez(10, 16), umDia.comInicio(h(15)).fimEm(dia10))
    }
}
