package com.example.financacelular.ia.conversa

import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.ia.calculos.Agrupamento
import com.example.financacelular.ia.calculos.Consulta
import org.junit.Assert.assertEquals
import org.junit.Test

class AjustesDaPerguntaTest {
    private val categorias = mapOf(1L to "🚗 Transporte", 2L to "Lazer", 3L to "Contas")
    private fun consulta(c: Consulta = Consulta()) = Chamada("consultar", null, c.categoriaId, c)
    private fun ajustar(pergunta: String, vararg c: Chamada) = ajustarAoPedido(pergunta, c.toList(), categorias)

    @Test fun `ultimos N meses ditos na pergunta valem`() {
        val atipicos = Chamada("atipicos", null, null, periodo = "ultimos_3")
        assertEquals("ultimos_4", ajustar("E nos 4 ultimos meses?", atipicos).single().periodo)
        assertEquals("ultimos_5", ajustar("gastos dos últimos cinco meses", consulta()).single().consulta!!.periodo)
        assertEquals("ultimos_6", ajustar("nos últimos 6 meses", consulta(Consulta(periodo = "ultimos_6"))).single().consulta!!.periodo)
        // com duas consultas, só a que já falava de "últimos" muda
        val duas = ajustar("gastos dos últimos 4 meses e esse mês", consulta(Consulta(periodo = "ultimos_3")), consulta())
        assertEquals(listOf("ultimos_4", "atual"), duas.map { it.consulta!!.periodo })
        assertEquals("atual", ajustar("quanto gastei", consulta()).single().consulta!!.periodo)
    }

    @Test fun `quem pergunta o que ganhou recebe os ganhos`() {
        fun tipo(p: String, c: Consulta = Consulta()) = ajustar(p, consulta(c)).single().consulta!!.tipo
        assertEquals(TipoTransacao.RECEITA, tipo("quanto ganhei no ano", Consulta(periodo = "ano")))
        assertEquals(TipoTransacao.RECEITA, tipo("recebi quanto?"))
        assertEquals(TipoTransacao.DESPESA, tipo("quanto gastei do que ganhei"))
        assertEquals(TipoTransacao.DESPESA, tipo("quanto recebi de Lazer", Consulta(categoriaId = 2)))
    }

    @Test fun `categorias citadas viram uma consulta cada`() {
        val agrupada = consulta(Consulta(periodo = "2026-10", agrupar = Agrupamento.CATEGORIA))
        val r = ajustar("quanto foi de transporte e de lazer em outubro", agrupada)
        assertEquals(listOf(1L, 2L), r.map { it.categoriaId })
        assertEquals(listOf(1L, 2L), r.map { it.consulta!!.categoriaId })
        assertEquals(listOf(null, null), r.map { it.consulta!!.agrupar })
        assertEquals(listOf("2026-10", "2026-10"), r.map { it.consulta!!.periodo })
        assertEquals(listOf(agrupada), ajustar("ranking por categoria de transporte e lazer", agrupada))
        assertEquals(listOf(agrupada), ajustar("quanto foi de lazer", agrupada))
        assertEquals(listOf(consulta()), ajustar("transporte e lazer", consulta()))
    }

    @Test fun `desde sempre vale para o historico inteiro`() {
        assertEquals("tudo", ajustar("quanto gastei desde sempre", consulta()).single().consulta!!.periodo)
    }
}
