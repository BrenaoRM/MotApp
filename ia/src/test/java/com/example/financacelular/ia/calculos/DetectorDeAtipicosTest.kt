package com.example.financacelular.ia.calculos

import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class DetectorDeAtipicosTest {
    private val inicio = LocalDate.of(2026, 6, 1)

    private fun gasto(id: Long, dia: Int, centavos: Long, chave: String = "padaria", categoria: Long = 1) =
        GastoParaAnalise(id, inicio.plusDays(dia.toLong()), centavos, categoria, chave)

    /** 20 gastos sem nada de estranho: cada um num lugar, abaixo de R$ 30. */
    private val fundo = (1..20).map { gasto(1000L + it, it, 1000, "lugar $it") }

    /** Três visitas à padaria, de R$ 40, R$ 50 e R$ 60 (mediana R$ 50). */
    private val visitas = listOf(gasto(1, 30, 4000), gasto(2, 40, 5000), gasto(3, 50, 6000))

    private fun detectar(vararg gastos: GastoParaAnalise, dispensados: Set<Long> = emptySet()) =
        DetectorDeAtipicos.detectar(fundo + gastos, dispensados)

    @Test
    fun menosDe20GastosNaoMarcaNada() {
        val poucos = listOf(gasto(1, 10, 5000), gasto(2, 11, 5000))
        assertTrue(DetectorDeAtipicos.detectar(poucos, emptySet()).isEmpty())
    }

    @Test
    fun mesmoValorNoMesmoLugarEmAte3DiasEhCobrancaRepetida() {
        val achados = detectar(gasto(1, 40, 5000), gasto(2, 43, 5000))
        assertEquals(listOf(2L), achados.map { it.transacaoId })
        assertEquals(MotivoAtipico.DUPLICADO, achados.single().motivo)
        assertEquals(null, achados.single().valorReferenciaCentavos)
    }

    @Test
    fun depoisDe3DiasNaoEhRepetida() {
        assertTrue(detectar(gasto(1, 40, 5000), gasto(2, 44, 5000)).isEmpty())
    }

    @Test
    fun repetidaAbaixoDe30ReaisNaoAparece() {
        assertTrue(detectar(gasto(1, 40, 2999), gasto(2, 41, 2999)).isEmpty())
    }

    @Test
    fun valorQueSeRepeteMaisDe3VezesEhHabitoENaoCobrancaRepetida() {
        val almocos = (0..3).map { gasto(1L + it, 40 + it, 3500, "restaurante") }
        assertTrue(DetectorDeAtipicos.detectar(fundo + almocos, emptySet()).isEmpty())
    }

    @Test
    fun semDescricaoNaoHaLugarParaComparar() {
        assertTrue(detectar(gasto(1, 40, 5000, "#cat1"), gasto(2, 41, 5000, "#cat1")).isEmpty())
    }

    @Test
    fun tresVezesAMedianaDoLugarEhValorAlto() {
        val achados = detectar(*visitas.toTypedArray(), gasto(4, 60, 15000))
        val a = achados.single()
        assertEquals(4L, a.transacaoId)
        assertEquals(MotivoAtipico.VALOR_ALTO_NO_LOCAL, a.motivo)
        assertEquals(5000L, a.valorReferenciaCentavos)
    }

    @Test
    fun abaixoDeTresVezesNaoAparece() {
        assertTrue(detectar(*visitas.toTypedArray(), gasto(4, 60, 14999)).isEmpty())
    }

    @Test
    fun comMenosDeTresVisitasAnterioresNaoHaCostume() {
        assertTrue(detectar(visitas[0], visitas[1], gasto(4, 60, 90000)).isEmpty())
    }

    @Test
    fun soContaOQueVeioAntes() {
        // O caro é a primeira visita: as baratas de depois não fazem dele um valor fora do costume
        assertTrue(detectar(gasto(4, 20, 90000), *visitas.toTypedArray()).isEmpty())
    }

    @Test
    fun repetidasVemPrimeiroDepoisOsMaiores() {
        val achados = detectar(
            *visitas.toTypedArray(), gasto(4, 60, 20000),
            gasto(5, 70, 7000, "posto"), gasto(6, 71, 7000, "posto"),
        )
        assertEquals(listOf(6L, 4L), achados.map { it.transacaoId })
    }

    @Test
    fun respeitaDispensados() {
        assertTrue(detectar(gasto(1, 40, 5000), gasto(2, 41, 5000), dispensados = setOf(2L)).isEmpty())
    }

    @Test
    fun usaSoOsUltimos6Meses() {
        val antigos = listOf(gasto(1, -210, 5000), gasto(2, -209, 5000))
        assertTrue(DetectorDeAtipicos.detectar(fundo + antigos, emptySet()).isEmpty())
    }

    @Test
    fun gastosParaAnaliseComHojeSoTemORealizado() {
        fun t(id: Long, data: LocalDate) = Transacao(
            id = id, valorCentavos = 1000, data = data, categoriaId = 1, tipo = TipoTransacao.DESPESA, descricao = "Padaria",
        )
        val hoje = LocalDate.of(2026, 11, 20)
        val transacoes = listOf(t(1, LocalDate.of(2026, 11, 19)), t(2, LocalDate.of(2026, 11, 20)), t(3, LocalDate.of(2026, 12, 5)))
        assertEquals(setOf(1L, 2L), DetectorDeAtipicos.gastosParaAnalise(transacoes, null, hoje = hoje).map { it.transacaoId }.toSet())
        assertEquals(setOf(1L, 2L, 3L), DetectorDeAtipicos.gastosParaAnalise(transacoes, null).map { it.transacaoId }.toSet())
    }
}
