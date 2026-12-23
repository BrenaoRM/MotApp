package com.example.financacelular.ia.conversa

import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.ia.GoldenIa
import com.example.financacelular.ia.calculos.Agrupamento
import com.example.financacelular.ia.calculos.Consulta
import com.example.financacelular.ia.calculos.Fato
import com.example.financacelular.ia.calculos.Intencao
import com.example.financacelular.ia.calculos.ItemDoFato
import com.example.financacelular.ia.calculos.Medida
import com.example.financacelular.ia.calculos.TipoValor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.YearMonth

class ContratoLlmTest {
    private val contrato = ContratoLlm(GoldenIa.asset("llm/contrato.json").readText(Charsets.UTF_8))
    private val nov = YearMonth.of(2026, 11)
    private val categorias = listOf("Alimentação", "Lazer", "Pet \"Rex\"")
    private val cartoes = listOf("Inter", "Cartão \"da casa\"")
    private val fatos = listOf(
        Fato(
            Intencao.RANKING_CATEGORIAS, "novembro", "Em novembro, Alimentação foi a categoria com mais gastos: R$ 1.200.",
            listOf(ItemDoFato("Alimentação", TipoValor.REAIS, "1.200"), ItemDoFato("Lazer", TipoValor.REAIS, "350")),
        ),
        Fato(
            Intencao.COMPARAR_MES_ANTERIOR, null, "Os gastos subiram 12% em relação a outubro.",
            listOf(ItemDoFato(null, TipoValor.PORCENTO, "12")),
        ),
    )
    private val mapa = mapOf(1L to "Alimentação", 2L to "Lazer", 3L to "Pet \"Rex\"")

    @Test fun promptPlanoGolden() {
        val h = listOf("Quanto gastei em Lazer?" to "{\"chamadas\":[{\"f\":\"gasto_categoria\",\"mes\":\"atual\",\"categoria\":\"Lazer\"}]}")
        assertEquals(
            GoldenIa.recurso("llm/prompt_plano.txt"),
            contrato.promptPlano("Onde gastei mais este mês e no anterior?", nov, categorias, h, cartoes),
        )
    }

    @Test fun promptRespostaGolden() {
        assertEquals(
            GoldenIa.recurso("llm/prompt_resposta.txt"),
            contrato.promptResposta("Onde gastei mais?", fatos, listOf("Quanto gastei em outubro?" to "Em outubro foram R$ 900.")),
        )
    }

    @Test fun gramaticaGolden() =
        assertEquals(GoldenIa.recurso("llm/gramatica_plano.gbnf"), contrato.gramaticaPlano(nov, categorias, cartoes))

    @Test fun gramaticaSemCategoriasGolden() {
        val g = contrato.gramaticaPlano(nov, emptyList())
        assertEquals(GoldenIa.recurso("llm/gramatica_plano_sem_categorias.gbnf"), g)
        assertTrue("categoria ::=" !in g && "categoria\\\":" !in g)
    }

    @Test fun gramaticaNomesEspeciais() {
        val g = contrato.gramaticaPlano(nov, listOf("Bar\\Café", "🍔 Lanche", "A\nB"))
        val esperado = "categoria ::= \"\\\"Bar\\\\\\\\Café\\\"\" | \"\\\"🍔 Lanche\\\"\" | \"\\\"A\\\\nB\\\"\""
        assertTrue(g, esperado in g)
    }

    @Test fun historicoUsaSoOsDoisUltimosPares() {
        val h = (1..3).map { "p$it" to "r$it" }
        val t = contrato.promptPlano("q", nov, categorias, h)
        assertTrue("p1" !in t && "p2" in t && "p3" in t)
    }

    private fun ler(chamada: String) = contrato.lerPlano("{\"chamadas\":[$chamada]}", nov, mapa)

    @Test fun lerPlanoResolveMeses() {
        val r = ler("{\"f\":\"orcamento_restante\",\"mes\":\"anterior\"},{\"f\":\"explicar_mudanca\",\"mes\":\"2026-08\"}")
        assertEquals(
            listOf(Chamada("orcamento_restante", YearMonth.of(2026, 10), null), Chamada("explicar_mudanca", YearMonth.of(2026, 8), null)), r,
        )
    }

    @Test fun consultaGanhaOsPadroes() = assertEquals(
        listOf(Chamada("consultar", null, 2L, Consulta(categoriaId = 2L, medida = Medida.MAIOR))),
        ler("{\"f\":\"consultar\",\"categoria\":\"Lazer\",\"medida\":\"maior\"}"),
    )

    @Test fun consultaCompleta() = assertEquals(
        Consulta(TipoTransacao.RECEITA, "ultimos_3", null, "uber", Agrupamento.NOME, Medida.QUANTIDADE, "ano_anterior"),
        ler(
            "{\"f\":\"consultar\",\"tipo\":\"receita\",\"periodo\":\"ultimos_3\",\"texto\":\"uber\"," +
                "\"agrupar\":\"nome\",\"medida\":\"quantidade\",\"comparar_com\":\"ano_anterior\"}",
        )!!.single().consulta,
    )

    @Test fun possoGastarEmCentavos() {
        assertEquals(listOf(Chamada("posso_gastar", null, null, valorCentavos = 8000)), ler("{\"f\":\"posso_gastar\",\"valor\":80}"))
        assertEquals(8050L, ler("{\"f\":\"posso_gastar\",\"valor\":80.50}")!!.single().valorCentavos)
    }

    @Test fun campoInvalidoDescartaSoAquela() {
        for (ruim in listOf(
            "{\"f\":\"posso_gastar\"}", "{\"f\":\"consultar\",\"periodo\":\"amanha\"}",
            "{\"f\":\"consultar\",\"categoria\":\"Nada\"}", "{\"f\":\"consultar\",\"medida\":\"soma\"}",
        )) {
            assertEquals(ruim, listOf(Chamada("assinaturas", null, null)), ler("$ruim,{\"f\":\"assinaturas\"}"))
        }
    }

    @Test fun lerPlanoResolveCategoriaComAspas() = assertEquals(
        listOf(Chamada("orcamento_restante", nov, 3L)),
        ler("{\"f\":\"orcamento_restante\",\"mes\":\"atual\",\"categoria\":\"Pet \\\"Rex\\\"\"}"),
    )

    @Test fun listaVaziaEJsonInvalido() {
        assertEquals(emptyList<Chamada>(), contrato.lerPlano("{\"chamadas\":[]}", nov, mapa))
        assertNull(contrato.lerPlano("lixo", nov, mapa))
    }

    @Test fun intencaoPorFerramenta() {
        assertEquals(Intencao.CONSULTAR, contrato.intencao("consultar"))
        assertEquals(4, contrato.versao)
        assertEquals("Só consigo falar sobre os seus gastos e receitas.", contrato.textoRecusa)
    }
}
