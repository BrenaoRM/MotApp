package com.example.financacelular.telas.cartao

import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class SituacaoDaFaturaTest {
    private val vencimento = LocalDate.of(2026, 10, 17)

    private fun situacao(hoje: LocalDate, paga: Boolean = false) =
        situacaoDaFatura(paga, vencimento, hoje).let { it.urgencia to it.texto }

    @Test
    fun oTextoEAUrgenciaMudamConformeOVencimentoChega() {
        assertEquals(UrgenciaDaFatura.LONGE to "Vence dia 17, em 4 dias", situacao(LocalDate.of(2026, 10, 13)))
        assertEquals(UrgenciaDaFatura.PERTO to "Vence dia 17, em 3 dias", situacao(LocalDate.of(2026, 10, 14)))
        assertEquals(UrgenciaDaFatura.PERTO to "Vence amanhã, dia 17", situacao(LocalDate.of(2026, 10, 16)))
        assertEquals(UrgenciaDaFatura.VENCIDA to "Vence hoje, dia 17", situacao(vencimento))
        assertEquals(UrgenciaDaFatura.VENCIDA to "Venceu ontem, dia 17", situacao(LocalDate.of(2026, 10, 18)))
        assertEquals(UrgenciaDaFatura.VENCIDA to "Venceu dia 17, há 2 dias", situacao(LocalDate.of(2026, 10, 19)))
        assertEquals(UrgenciaDaFatura.VENCIDA to "Venceu dia 17, há 31 dias", situacao(LocalDate.of(2026, 11, 17)))
    }

    @Test
    fun faturaPagaNaoMostraOVencimentoMesmoAtrasada() {
        assertEquals(UrgenciaDaFatura.PAGA to "Fatura paga", situacao(LocalDate.of(2026, 11, 17), paga = true))
    }

    private fun compra(id: Long, dia: Int, centavos: Long) = Transacao(
        id = id, valorCentavos = centavos, data = LocalDate.of(2026, 10, dia), categoriaId = 1, tipo = TipoTransacao.DESPESA
    )

    @Test
    fun lancamentosDoMesmoDiaFicamJuntosNaOrdemEmQueVieram() {
        val dias = lancamentosPorDia(listOf(compra(1, 10, 1_010), compra(2, 5, 500), compra(3, 10, 2_020)))

        assertEquals(listOf(10 to listOf(1L, 3L), 5 to listOf(2L)), dias.map { d -> d.dia.dayOfMonth to d.lancamentos.map { it.id } })
        assertEquals(listOf(30.3, 5.0), dias.map { it.total })
    }

    @Test
    fun tituloDoDiaTemDiaDaSemanaEMesCurtosSemPonto() {
        assertEquals("Sáb, 03 de out", tituloDoDia(LocalDate.of(2026, 10, 3)))
    }
}
