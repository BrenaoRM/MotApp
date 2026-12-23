package com.example.financacelular.ia.conversa

import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao
import com.example.financacelular.ia.GoldenIa
import com.example.financacelular.ia.calculos.Atipico
import com.example.financacelular.ia.calculos.DadosDaConversa
import com.example.financacelular.ia.calculos.Fato
import com.example.financacelular.ia.calculos.MotivoAtipico
import com.example.financacelular.ia.llm.MotorDeTexto
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** Contrato 3: períodos em atípicos e sobra, e a ferramenta `perguntar`. */
class ContratoTresTest {
    private val contrato = ContratoLlm(GoldenIa.asset("llm/contrato.json").readText(Charsets.UTF_8))
    private val mes = YearMonth.of(2026, 11)
    private val categorias = listOf(Categoria(1, "Lazer", TipoTransacao.DESPESA), Categoria(9, "Salário", TipoTransacao.RECEITA))
    private var id = 0L
    private fun t(reais: Long, m: Int, cat: Long = 1, nome: String? = null) = Transacao(
        id = ++id, valorCentavos = reais * 100, data = LocalDate.of(2026, m, 5), categoriaId = cat,
        tipo = if (cat == 9L) TipoTransacao.RECEITA else TipoTransacao.DESPESA, descricao = nome,
    )

    private fun dados(lancamentos: List<Transacao>, atipicos: List<Atipico> = emptyList()) = DadosDaConversa(
        lancamentos, categorias, emptyList(), emptyList(), emptyList(), atipicos, mes, LocalDate.of(2026, 11, 20),
    )

    private fun ler(chamadas: String) = contrato.lerPlano("""{"chamadas":[$chamadas]}""", mes, mapOf(1L to "Lazer"))!!

    private fun fato(chamada: String, d: DadosDaConversa) =
        AssistenteLlm(motor(""), contrato, 1_000).executar(ler(chamada).single(), d)

    private fun motor(plano: String, prompts: MutableList<String> = ArrayList()) = object : MotorDeTexto {
        override suspend fun gerar(prompt: String, gramatica: String?, maxTokens: Int, prefixo: String, aoPedaco: (String) -> Unit): String {
            prompts += prompt
            return plano
        }

        override fun liberar() = Unit
    }

    private fun verifica(f: Fato) {
        var vigente: String? = null
        for (frase in Verificador.frases(f.frase)) {
            val (ok, novo) = Verificador.verificarFrase(frase, listOf(f), vigente)
            assertTrue("$frase ${f.itens}", ok)
            vigente = novo
        }
    }

    @Test fun periodoEPerguntaSaoLidos() {
        assertEquals("ultimos_3", ler("""{"f":"atipicos","periodo":"ultimos_3"}""").single().periodo)
        assertEquals("atual", ler("""{"f":"poupanca"}""").single().periodo)
        assertEquals("categoria", ler("""{"f":"perguntar","falta":"categoria"}""").single().falta)
        assertTrue(ler("""{"f":"perguntar","falta":"nada"}""").isEmpty())
        assertTrue(ler("""{"f":"perguntar"}""").isEmpty())
        // perguntar nunca vem junto de outra chamada
        assertEquals(listOf("assinaturas"), ler("""{"f":"perguntar","falta":"periodo"},{"f":"assinaturas"}""").map { it.ferramenta })
        assertEquals(1, ler("""{"f":"perguntar","falta":"periodo"},{"f":"perguntar","falta":"valor"}""").size)
    }

    @Test fun sobraDeVariosMeses() {
        val f = fato(
            """{"f":"poupanca","periodo":"ultimos_3"}""",
            dados(listOf(t(1000, 9, 9), t(1000, 10, 9), t(1000, 11, 9), t(500, 9), t(500, 11))),
        )
        assertEquals("Nos últimos 3 meses (setembro a novembro) você recebeu R$ 3.000 e gastou R$ 1.000: sobraram R$ 2.000 (67% da renda).", f.frase)
        verifica(f)
        val negativo = fato("""{"f":"poupanca","periodo":"ultimos_3"}""", dados(listOf(t(100, 9, 9), t(500, 10))))
        assertTrue(negativo.frase, "faltaram R$ 400" in negativo.frase)
        verifica(negativo)
        val semRenda = fato("""{"f":"poupanca","periodo":"ultimos_3"}""", dados(listOf(t(500, 10))))
        assertTrue(semRenda.frase, "não encontrei receitas" in semRenda.frase)
    }

    @Test fun foraDoPadraoDeVariosMeses() {
        val a = t(134, 9, nome = "rodízio")
        val b = t(300, 10, nome = "posto")
        val c = t(900, 3, nome = "antigo")
        val marcados = listOf(a, b, c).map { Atipico(it.id, 1.0, MotivoAtipico.DUPLICADO, it.valorCentavos, null) }
        val f = fato("""{"f":"atipicos","periodo":"ultimos_3"}""", dados(listOf(a, b, c), marcados))
        assertEquals(
            "Fora do padrão nos últimos 3 meses (setembro a novembro): posto, R$ 300 em outubro (possível duplicado); " +
                "rodízio, R$ 134 em setembro (possível duplicado).",
            f.frase,
        )
        verifica(f)
        val nada = fato("""{"f":"atipicos","periodo":"ultimos_3"}""", dados(listOf(c), listOf(marcados[2])))
        assertTrue(nada.frase, nada.frase.startsWith("Nos últimos 3 meses (setembro a novembro) não vi nada fora do padrão."))
    }

    @Test fun perguntarMostraAPerguntaDoAppSemGerarResposta() = runTest {
        val plano = """{"chamadas":[{"f":"perguntar","falta":"categoria"}]}"""
        val prompts = ArrayList<String>()
        val eventos = AssistenteLlm(motor(plano, prompts), contrato, 30_000).responder("e aquela lá?", emptyList(), dados(emptyList())).toList()
        assertEquals(EventoResposta.Frase("De qual categoria você quer saber?"), eventos[0])
        assertEquals(plano, (eventos[1] as EventoResposta.Fim).planoJson)
        assertEquals(1, prompts.size)
    }

    /** Previsão, "posso gastar" e economia: o modelo trocava o sentido dos números ao reescrever. */
    @Test fun analisesDeRiscoSaemComAFraseDoApp() = runTest {
        val d = dados(listOf(t(5000, 11, 9), t(100, 11)))
        for (chamada in listOf("""{"f":"projecao_mes"}""", """{"f":"posso_gastar","valor":50}""", """{"f":"como_economizar"}""")) {
            val prompts = ArrayList<String>()
            val assistente = AssistenteLlm(motor("""{"chamadas":[$chamada]}""", prompts), contrato, 30_000)
            val eventos = assistente.responder("pergunta", emptyList(), d).toList()
            assertEquals(EventoResposta.Frase(assistente.executar(ler(chamada).single(), d).frase), eventos[0])
            assertTrue(eventos.last() is EventoResposta.Fim)
            assertEquals(chamada, 1, prompts.size)
        }
    }

    @Test fun depoisDePerguntarARespostaLevaAConversa() = runTest {
        val prompts = ArrayList<String>()
        val historico = listOf("quanto foi naquilo" to """{"chamadas":[{"f":"perguntar","falta":"categoria"}]}""")
        // frase longa, sem cara de continuação: leva o histórico só porque o app tinha perguntado
        AssistenteLlm(motor("""{"chamadas":[]}""", prompts), contrato, 30_000)
            .responder("estou falando da categoria de Lazer mesmo", historico, dados(emptyList())).toList()
        assertTrue(prompts[0], "quanto foi naquilo" in prompts[0])
    }
}
