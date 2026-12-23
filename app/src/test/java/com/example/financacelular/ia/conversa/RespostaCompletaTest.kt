package com.example.financacelular.ia.conversa

import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao
import com.example.financacelular.ia.GoldenIa
import com.example.financacelular.ia.calculos.Consulta
import com.example.financacelular.ia.calculos.Consultas
import com.example.financacelular.ia.calculos.DadosDaConversa
import com.example.financacelular.ia.calculos.Fato
import com.example.financacelular.ia.calculos.ItemDoFato
import com.example.financacelular.ia.calculos.Medida
import com.example.financacelular.ia.calculos.TipoValor
import com.example.financacelular.ia.llm.MotorDeTexto
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** Etapa 3, parte 2: resposta mais completa (comparação e conselho calculados) e conversa com memória. */
class RespostaCompletaTest {
    private val contrato = ContratoLlm(GoldenIa.asset("llm/contrato.json").readText(Charsets.UTF_8))
    private val mes = YearMonth.of(2026, 11)
    private val categorias = listOf(Categoria(1, "Comida", TipoTransacao.DESPESA))
    private var id = 0L
    private fun g(reais: Long, m: Int) = Transacao(
        id = ++id, valorCentavos = reais * 100, data = LocalDate.of(2026, m, 5), categoriaId = 1, tipo = TipoTransacao.DESPESA,
    )

    private fun dados(t: List<Transacao> = listOf(g(600, 8), g(700, 9), g(800, 10), g(910, 11))) = DadosDaConversa(
        t, categorias, emptyList(), emptyList(), emptyList(), emptyList(), mes, LocalDate.of(2026, 11, 20),
    )

    @Test fun totalDeUmMesVemComMediaEConselho() {
        val f = Consultas.contexto(Consulta(categoriaId = 1), dados())
        assertEquals(
            listOf(
                "Para comparar, a média em Comida nos 3 meses anteriores foi de R$ 700.",
                "Cortar 10% do que foi gasto em Comida economizaria R$ 91.",
            ),
            f.map { it.frase },
        )
        f.forEach { assertTrue(it.frase, Verificador.verificarFrase(it.frase, f, null).first) }
    }

    @Test fun abaixoDaMediaNaoTemConselho() =
        assertEquals(1, Consultas.contexto(Consulta(categoriaId = 1), dados(listOf(g(700, 10), g(500, 11)))).size)

    @Test fun semHistoricoOuComRecorteNaoHaContexto() {
        assertTrue(Consultas.contexto(Consulta(), dados(listOf(g(500, 11)))).isEmpty())
        listOf(
            Consulta(medida = Medida.MAIOR), Consulta(dia = 5), Consulta(compararCom = "anterior"), Consulta(periodo = "ultimos_3"),
            Consulta(texto = "uber"), Consulta(tipo = TipoTransacao.RECEITA), Consulta(acimaDe = 100),
        ).forEach { assertTrue(it.toString(), Consultas.contexto(it, dados()).isEmpty()) }
    }

    private fun motor(plano: String, resposta: String, prompts: MutableList<String> = ArrayList()) = object : MotorDeTexto {
        override suspend fun gerar(prompt: String, gramatica: String?, maxTokens: Int, prefixo: String, aoPedaco: (String) -> Unit): String {
            prompts += prompt
            if (gramatica != null) return plano
            aoPedaco(resposta)
            return resposta
        }

        override fun liberar() = Unit
    }

    private val plano = """{"chamadas":[{"f":"consultar","categoria":"Comida"}]}"""

    private suspend fun frases(a: AssistenteLlm, pergunta: String, memoria: List<Troca> = emptyList()) =
        a.responder(pergunta, emptyList(), dados(), memoria = memoria).toList().filterIsInstance<EventoResposta.Frase>().map { it.texto }

    @Test fun aMediaDosMesesAnterioresNaoEntraSemSerPedida() = runTest {
        val prompts = ArrayList<String>()
        val a = AssistenteLlm(motor(plano, "Em novembro você gastou R$ 910 em Comida. ", prompts), contrato, 30_000)
        assertEquals(listOf("Em novembro você gastou R$ 910 em Comida."), frases(a, "quanto gastei com comida?"))
        assertFalse(prompts.last(), "Para comparar" in prompts.last())
    }

    private val anterior = Troca(
        "quanto gastei em outubro?", "Em outubro foram R$ 800.", """{"chamadas":[]}""",
        listOf(Fato(com.example.financacelular.ia.calculos.Intencao.CONSULTAR, "outubro", "Em outubro você gastou R$ 800.",
            listOf(ItemDoFato(null, TipoValor.REAIS, "800")))),
    )

    @Test fun continuacaoLevaAConversaEAceitaNumeroDeAntes() = runTest {
        val prompts = ArrayList<String>()
        val resposta = "Em novembro foram R$ 910 em Comida, acima dos R$ 800 de outubro. "
        val a = AssistenteLlm(motor(plano, resposta, prompts), contrato, 30_000)
        val ditas = frases(a, "e esse mês?", listOf(anterior))
        assertEquals(resposta.trim(), ditas.first())
        assertTrue(prompts.last(), "<|im_start|>assistant\nEm outubro foram R$ 800.<|im_end|>" in prompts.last())
    }

    @Test fun perguntaNovaNaoLevaAConversa() = runTest {
        val prompts = ArrayList<String>()
        val a = AssistenteLlm(motor(plano, "Em novembro foram R$ 910 em Comida. ", prompts), contrato, 30_000)
        frases(a, "quanto gastei com comida neste mês?", listOf(anterior))
        assertFalse(prompts.last(), "R$ 800" in prompts.last())
    }

    @Test fun promptDaRespostaGuardaSoAsDuasUltimasTrocas() {
        val trocas = (1..3).map { "p$it" to "r$it" }
        val p = contrato.promptResposta("agora", emptyList(), trocas)
        assertFalse(p, "p1" in p)
        assertTrue(p, "Pergunta: p2<|im_end|>" in p && "r3<|im_end|>" in p)
        assertTrue("No máximo 6 frases" in p)
    }
}
