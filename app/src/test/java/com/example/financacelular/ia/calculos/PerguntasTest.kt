package com.example.financacelular.ia.calculos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class PerguntasTest {
    private val hoje = LocalDate.of(2026, 11, 26)
    private val global = YearMonth.of(2026, 11)

    private fun intencao(texto: String) = Perguntas.pronta(texto, global)?.intencao

    @Test
    fun extrairMesSemDataOuEsteMesUsaOMesGlobal() {
        assertEquals(global, Perguntas.extrairMes("quanto gastei", global, hoje))
        assertEquals(global, Perguntas.extrairMes("quanto gastei este mês", global, hoje))
        assertEquals(YearMonth.of(2026, 8), Perguntas.extrairMes("quanto gastei este mês", YearMonth.of(2026, 8), hoje))
    }

    @Test
    fun extrairMesPassadoEMesGlobalMenosUm() {
        assertEquals(YearMonth.of(2026, 10), Perguntas.extrairMes("Quanto gastei no mês passado?", global, hoje))
        assertEquals(YearMonth.of(2026, 9), Perguntas.extrairMes("quanto gastei no mes passado", YearMonth.of(2026, 10), hoje))
    }

    @Test
    fun extrairMesPeloNomeDoMes() {
        assertEquals(YearMonth.of(2026, 10), Perguntas.extrairMes("quanto gastei em outubro", global, hoje))
        assertEquals(YearMonth.of(2026, 11), Perguntas.extrairMes("quanto gastei em Novembro", global, hoje))
        assertEquals(YearMonth.of(2026, 3), Perguntas.extrairMes("gastos de março", global, hoje))
        assertEquals(YearMonth.of(2026, 3), Perguntas.extrairMes("gastos de marco", global, hoje))
    }

    @Test
    fun extrairMesFuturoNoAnoVaiParaOAnoPassado() {
        assertEquals(YearMonth.of(2025, 12), Perguntas.extrairMes("quanto gastei em dezembro", global, hoje))
    }

    @Test
    fun extrairMesComAnoExplicito() {
        assertEquals(YearMonth.of(2025, 10), Perguntas.extrairMes("quanto gastei em outubro de 2025", global, hoje))
        assertEquals(YearMonth.of(2027, 1), Perguntas.extrairMes("janeiro 2027", global, hoje))
    }

    @Test
    fun asPerguntasIniciaisSaoReconhecidas() {
        assertEquals(
            listOf(
                Intencao.RANKING_CATEGORIAS, Intencao.TOTAL_DO_MES, Intencao.COMPARAR_MES_ANTERIOR, Intencao.COMO_ECONOMIZAR,
            ),
            Perguntas.SUGESTOES_INICIAIS.map(::intencao),
        )
    }

    @Test
    fun asDemaisPerguntasProntasSaoReconhecidas() {
        assertEquals(Intencao.TOTAL_DO_MES, intencao("Quanto gastei esse mês?"))
        assertEquals(Intencao.MAIOR_GASTO, intencao("Qual foi meu maior gasto?"))
        assertEquals(Intencao.ORCAMENTO_RESTANTE, intencao("Quanto ainda posso gastar?"))
        assertEquals(Intencao.POUPANCA, intencao("Quanto sobrou esse mês?"))
        assertEquals(Intencao.RECEITAS, intencao("Quanto recebi esse mês?"))
        assertEquals(Intencao.ATIPICOS, intencao("Tem algum gasto fora do padrão?"))
        assertEquals(Intencao.ASSINATURAS, intencao("Quais são minhas assinaturas?"))
    }

    @Test
    fun caixaAcentoEPontuacaoNaoImportam() {
        assertEquals(Intencao.RANKING_CATEGORIAS, intencao("  ONDE estou gastando mais!! "))
        assertEquals(Intencao.TOTAL_DO_MES, intencao("quanto gastei este mes"))
    }

    @Test
    fun aPerguntaProntaValeParaOMesAbertoSemCategoria() {
        val p = Perguntas.pronta("Gastei mais que no mês passado?", YearMonth.of(2026, 8))!!
        assertEquals(YearMonth.of(2026, 8), p.mes)
        assertNull(p.categoriaId)
    }

    @Test
    fun textoLivreNaoEhRespondido() {
        assertNull(intencao("quanto gastei com mercado?"))
        assertNull(intencao("Quanto gastei em outubro?"))
        assertNull(intencao(""))
    }

    @Test
    fun osExemplosDoAvisoSaoPerguntasQueRespondemos() {
        for (ativa in listOf(true, false)) {
            val exemplos = Regex("\"([^\"]+)\"").findAll(Perguntas.textoSemResposta(ativa)).map { it.groupValues[1] }.toList()
            assertEquals(if (ativa) 1 else 3, exemplos.size)
            exemplos.forEach { assertNotNull(it, intencao(it)) }
        }
    }
}
