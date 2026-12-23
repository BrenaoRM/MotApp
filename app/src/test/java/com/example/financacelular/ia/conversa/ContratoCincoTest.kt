package com.example.financacelular.ia.conversa

import com.example.financacelular.ia.GoldenIa
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.YearMonth

/** Os goldens são escritos por `ia/llm/test_contrato5.py`: o app tem de dar os mesmos bytes. */
class ContratoCincoTest {
    private val contrato = ContratoCinco(GoldenIa.asset("llm/contrato5.json").readText(Charsets.UTF_8))
    private val mes = YearMonth.of(2026, 11)
    private val nomes = NomesDaPessoa(listOf("Comida", "Lazer"), listOf("Salário"), listOf("Nubank", "Inter"))
    private val resumo = "RESUMO (valores em reais)\nHoje: 20/11/2026. Mês aberto: novembro."

    @Test fun conversaIgualAoGolden() {
        val chamadas = listOf(ChamadaCinco("fatura", mapOf("cartao" to "Nubank")), ChamadaCinco("metas", emptyMap()))
        val resultados = listOf("Fatura de novembro: Nubank R$ 120.", "Suas metas: Viagem R$ 1.200 de R$ 5.000.")
        val conversa = contrato.prefixo(resumo) +
            contrato.turnoDoUsuario("como tá meu mês?") +
            contrato.turnoDoAssistente("", chamadas) +
            contrato.turnoDosResultados(resultados) +
            contrato.turnoDoAssistente("A fatura é de R$ 120.") +
            ContratoCinco.ABRE_RESPOSTA
        assertEquals(GoldenIa.recurso("llm/prompt5.txt"), conversa)
    }

    @Test fun oComecoFixoEOInicioDeQualquerPrefixo() {
        val fixo = contrato.comecoFixo()
        assertTrue(contrato.prefixo(resumo).startsWith(fixo))
        assertTrue(contrato.prefixo("outro resumo").startsWith(fixo))
        assertTrue(fixo.endsWith("\n\n") && "RESUMO" !in fixo && "<function=example_function_name>" in fixo)
    }

    @Test fun gramaticaIgualAoGolden() =
        assertEquals(GoldenIa.recurso("llm/gramatica5.gbnf"), contrato.gramatica(mes, nomes))

    @Test fun semNomesOCampoSome() {
        val g = contrato.gramatica(mes, NomesDaPessoa(emptyList(), emptyList(), emptyList()))
        assertTrue("categoria ::=" !in g && "cartao ::=" !in g && "parameter=cartao" !in g)
    }

    @Test fun leitorNosCasosCompartilhados() {
        val casos = GoldenIa.recurso("llm/chamadas5.jsonl").lines().filter { it.isNotBlank() }.map { JSONObject(it) }
        for (caso in casos) {
            val nome = caso.getString("nome")
            val esperado = caso.getJSONArray("esperado")
            val lidas = contrato.lerChamadas(caso.getString("texto"))
            assertEquals(nome, esperado.length(), lidas.size)
            lidas.forEachIndexed { i, c ->
                val e = esperado.getJSONObject(i)
                val args = e.getJSONObject("args")
                assertEquals(nome, e.getString("f"), c.funcao)
                assertEquals(nome, args.keys().asSequence().associateWith { args.getString(it) }, c.args)
                val problema = if (e.isNull("problema")) null else e.getString("problema")
                assertEquals(nome, problema, contrato.problema(c, nomes))
            }
        }
    }

    @Test fun faturaSemCartaoValeQuandoSoHaUm() =
        assertNull(contrato.problema(ChamadaCinco("fatura", emptyMap()), nomes.copy(cartoes = listOf("Nubank"))))
}
