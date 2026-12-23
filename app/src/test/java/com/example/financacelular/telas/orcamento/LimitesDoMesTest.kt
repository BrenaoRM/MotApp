package com.example.financacelular.telas.orcamento

import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.GastoCategoria
import com.example.financacelular.dominio.modelo.Orcamento
import com.example.financacelular.dominio.modelo.TipoTransacao
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.YearMonth

class LimitesDoMesTest {
    private val mercado = Categoria(id = 1, nome = "Mercado", tipo = TipoTransacao.DESPESA)
    private val lazer = Categoria(id = 2, nome = "Lazer", tipo = TipoTransacao.DESPESA)
    private val fatura = Categoria(id = 3, nome = "Fatura", tipo = TipoTransacao.DESPESA)

    private fun item(gasto: Double, limite: Double?) = ItemOrcamento(mercado, limite, limiteHerdado = false, gasto = gasto)

    @Test
    fun valeOLimiteMaisNovoEOQueVeioDeOutroMesEHerdado() {
        val historico = listOf(
            Orcamento(id = 3, categoriaId = 1, anoMes = "2026-10", valorLimiteCentavos = 30_000),
            Orcamento(id = 2, categoriaId = 2, anoMes = "2026-09", valorLimiteCentavos = 4_050),
            Orcamento(id = 1, categoriaId = 1, anoMes = "2026-08", valorLimiteCentavos = 99_900)
        )
        val gastos = listOf(GastoCategoria(categoriaId = 1, totalCentavos = 17_000), GastoCategoria(categoriaId = 3, totalCentavos = 5_000))

        assertEquals(
            listOf(
                ItemOrcamento(mercado, limite = 300.0, limiteHerdado = false, gasto = 170.0),
                ItemOrcamento(lazer, limite = 40.5, limiteHerdado = true, gasto = 0.0)
            ),
            limitesDoMes(listOf(mercado, lazer, fatura), historico, gastos, "2026-10")
        )
    }

    @Test
    fun limiteZeroDesligaOLimiteAntigoENaoContaComoHerdado() {
        val historico = listOf(Orcamento(2, 1, "2026-09", 0), Orcamento(1, 1, "2026-08", 30_000))
        assertEquals(listOf(item(0.0, null)), limitesDoMes(listOf(mercado), historico, emptyList(), "2026-10"))
    }

    @Test
    fun soUltrapassaAcimaDoLimite() {
        assertEquals(listOf(false, false, true, false), listOf(item(50.0, 100.0), item(100.0, 100.0), item(100.01, 100.0), item(5.0, null)).map { it.ultrapassou })
        assertEquals(listOf(50, 100, 250, 0), listOf(item(50.0, 100.0), item(100.0, 100.0), item(250.0, 100.0), item(5.0, null)).map { it.percentualUsado })
        assertEquals(listOf(0.5f, 1f, 0f), listOf(item(50.0, 100.0), item(250.0, 100.0), item(5.0, null)).map { it.progresso })
    }

    @Test
    fun oTopoSomaOGastoDeTodasAsCategoriasInclusiveSemLimite() {
        val resumo = resumoDoOrcamento(listOf(item(80.0, 100.0), item(30.0, null)))
        assertEquals(ResumoDoOrcamento(gasto = 110.0, limite = 100.0), resumo)
        assertEquals(true, resumo.ultrapassou)
        assertEquals(false, resumoDoOrcamento(listOf(item(30.0, null))).ultrapassou)
    }

    @Test
    fun definirLimiteSugereAPrimeiraCategoriaSemLimite() {
        val com = item(0.0, 10.0)
        val sem = item(0.0, null)
        assertEquals(sem, categoriaSugerida(listOf(com, sem)))
        assertEquals(com, categoriaSugerida(listOf(com)))
        assertNull(categoriaSugerida(emptyList()))
    }

    @Test
    fun textosDaFolha() {
        assertEquals(listOf("", "", "300", "40,5"), listOf(null, 0.0, 300.0, 40.5).map { limiteParaTexto(it) })
        assertEquals("Outubro 2026", nomeDoMes(YearMonth.of(2026, 10)))
    }
}
