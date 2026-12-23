package com.example.financacelular.ia.conversa

import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao
import com.example.financacelular.ia.GoldenIa
import com.example.financacelular.ia.calculos.DadosDaConversa
import com.example.financacelular.ia.calculos.Perguntas
import com.example.financacelular.ia.calculos.RespondedorDePerguntas
import com.example.financacelular.ia.conversa.EventoResposta.Fim
import com.example.financacelular.ia.conversa.EventoResposta.Frase
import com.example.financacelular.ia.conversa.EventoResposta.UsarSistemaAtual
import com.example.financacelular.ia.llm.MotorDeTexto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class AssistenteLlmTest {
    private val contrato = ContratoLlm(GoldenIa.asset("llm/contrato.json").readText(Charsets.UTF_8))
    private val hoje = LocalDate.of(2026, 11, 26)
    private val novembro = YearMonth.of(2026, 11)

    private val categorias = listOf(
        Categoria(1, "Alimentação", TipoTransacao.DESPESA),
        Categoria(2, "Lazer", TipoTransacao.DESPESA),
        Categoria(3, "Fatura", TipoTransacao.DESPESA),
        Categoria(4, "Salário", TipoTransacao.RECEITA),
    )
    private val transacoes = listOf(
        Transacao(id = 1, valorCentavos = 80_000, data = novembro.atDay(10), categoriaId = 1, tipo = TipoTransacao.DESPESA),
        Transacao(id = 2, valorCentavos = 30_000, data = novembro.atDay(12), categoriaId = 2, tipo = TipoTransacao.DESPESA),
        Transacao(id = 3, valorCentavos = 300_000, data = novembro.atDay(5), categoriaId = 4, tipo = TipoTransacao.RECEITA),
    )
    private val dados = DadosDaConversa(transacoes, categorias, emptyList(), emptyList(), emptyList(), emptyList(), novembro, hoje)

    private val planoComposto =
        """{"chamadas":[{"f":"consultar"},{"f":"consultar","categoria":"Alimentação"},{"f":"consultar","tipo":"receita"}]}"""
    private val pergunta = "Quanto gastei esse mês, quanto foi com Alimentação e quanto recebi?"

    private val fraseTotal = "Em novembro você gastou R$ 1.100 no total."
    private val fraseAlimentacao = "Com Alimentação foram R$ 800."
    private val fraseReceita = "Você recebeu R$ 3.000 em novembro."

    /** Frases prontas dos 3 fatos do plano composto, calculadas pelo app. */
    private val prontas = listOf(
        "Em novembro você gastou R$ 1.100.",
        "Em novembro você gastou R$ 800 em Alimentação.",
        "Em novembro você recebeu R$ 3.000.",
    )

    /** Respostas roteirizadas: o plano para o prompt com gramática, o texto em pedaços para o da resposta. */
    private class MotorFalso(
        val plano: String,
        val resposta: String = "",
        val tamanhoDoPedaco: Int = 3,
        val esperaAntes: Map<Int, Long> = emptyMap(), // pedaço -> atraso antes dele, em ms (tempo virtual)
        val travaNoFim: Boolean = false,
        val erroNoFim: Boolean = false,
    ) : MotorDeTexto {
        val prompts = ArrayList<String>()
        var cancelados = 0
        var terminados = 0

        override suspend fun gerar(prompt: String, gramatica: String?, maxTokens: Int, prefixo: String, aoPedaco: (String) -> Unit): String {
            prompts += prompt
            if (gramatica != null) return plano
            try {
                resposta.chunked(tamanhoDoPedaco).forEachIndexed { i, p ->
                    esperaAntes[i]?.let { delay(it) }
                    aoPedaco(p)
                }
                if (travaNoFim) awaitCancellation()
                if (erroNoFim) throw IllegalStateException("falha no meio")
                terminados++
                return resposta
            } catch (e: CancellationException) {
                cancelados++
                throw e
            }
        }

        override fun liberar() = Unit
    }

    private fun TestScope.coletar(
        motor: MotorDeTexto,
        tempoLimiteMs: Long = 30_000,
        p: String = pergunta,
        historico: List<Pair<String, String>> = emptyList(),
    ): List<EventoResposta> {
        val eventos = ArrayList<EventoResposta>()
        launch { AssistenteLlm(motor, contrato, tempoLimiteMs).responder(p, historico, dados).toList(eventos) }
        advanceUntilIdle()
        return eventos
    }

    private val sugestoesTotal by lazy {
        Sugestoes.doContexto(null, RespondedorDePerguntas.SUGESTOES_DEPOIS.getValue(contrato.intencao("consultar")), dados)
    }

    @Test
    fun `pergunta composta vira 3 chamadas e as frases aprovadas saem na ordem`() = runTest {
        val motor = MotorFalso(planoComposto, "$fraseTotal $fraseAlimentacao $fraseReceita")
        val eventos = coletar(motor)
        assertEquals(
            listOf(Frase(fraseTotal), Frase(fraseAlimentacao), Frase(fraseReceita), Fim(planoComposto, sugestoesTotal)),
            eventos,
        )
        // os 3 fatos foram calculados e estão no prompt da resposta
        prontas.forEach { assertTrue(it, motor.prompts[1].contains(it)) }
    }

    @Test
    fun `quem pede desde sempre recebe os numeros do historico inteiro`() = runTest {
        val antiga = Transacao(
            id = 9, valorCentavos = 10_000, data = YearMonth.of(2024, 3).atDay(5), categoriaId = 1, tipo = TipoTransacao.DESPESA,
        )
        suspend fun promptDaResposta(p: String): String {
            val motor = MotorFalso("""{"chamadas":[{"f":"consultar"}]}""", "x")
            AssistenteLlm(motor, contrato, 30_000).responder(p, emptyList(), dados.copy(transacoes = transacoes + antiga))
                .toList(ArrayList())
            return motor.prompts[1]
        }
        assertTrue(promptDaResposta("quanto gastei desde sempre?").contains("De março de 2024 a novembro você gastou R$ 1.200"))
        assertTrue(promptDaResposta("quanto gastei esse mês?").contains("Em novembro você gastou R$ 1.100"))
    }

    @Test
    fun `categorias do plano sao as de despesa sem Fatura`() = runTest {
        val motor = MotorFalso(planoComposto, fraseTotal)
        coletar(motor)
        val linha = motor.prompts[0].lines().first { it.startsWith("Categorias: ") }
        assertEquals("Categorias: Alimentação, Lazer", linha)
    }

    @Test
    fun `frase com valor trocado some e as seguintes continuam`() = runTest {
        val motor = MotorFalso(planoComposto, "$fraseTotal Com Alimentação foram R$ 900. $fraseReceita")
        assertEquals(listOf(Frase(fraseTotal), Frase(fraseReceita), Fim(planoComposto, sugestoesTotal)), coletar(motor))
    }

    @Test
    fun `sem nenhum dado citado entram as frases prontas`() = runTest {
        val motor = MotorFalso(planoComposto, "Com Alimentação foram R$ 900.")
        assertEquals(prontas.map { Frase(it) } + Fim(planoComposto, sugestoesTotal), coletar(motor))
    }

    @Test
    fun `plano de analise executa a analise`() = runTest {
        val motor = MotorFalso("""{"chamadas":[{"f":"posso_gastar","valor":80}]}""", "")
        val eventos = coletar(motor)
        // posso_gastar sai com a frase do app: o modelo não reescreve
        assertTrue("$eventos", "cabe" in (eventos.first() as Frase).texto)
        assertEquals(1, motor.prompts.size)
    }

    @Test
    fun `JSON invalido usa o sistema atual`() = runTest {
        val motor = MotorFalso("{\"chamadas\":[{\"f\":")
        assertEquals(listOf(UsarSistemaAtual), coletar(motor))
        assertEquals(1, motor.prompts.size)
    }

    @Test
    fun `plano vazio responde com a recusa`() = runTest {
        val vazio = """{"chamadas":[]}"""
        val motor = MotorFalso(vazio)
        assertEquals(listOf(Frase(contrato.textoRecusa), Fim(vazio, Perguntas.SUGESTOES_INICIAIS)), coletar(motor, p = "Qual a capital da França?"))
        assertEquals(1, motor.prompts.size)
    }

    @Test
    fun `cancelar o collect no meio cancela o motor e nenhum evento sai depois`() = runTest {
        val motor = MotorFalso(planoComposto, "$fraseTotal $fraseAlimentacao $fraseReceita", esperaAntes = mapOf(20 to 5_000L))
        val eventos = ArrayList<EventoResposta>()
        val job = launch { AssistenteLlm(motor, contrato, 30_000).responder(pergunta, emptyList(), dados).toList(eventos) }
        testScheduler.advanceTimeBy(1_000)
        testScheduler.runCurrent()
        assertEquals(listOf(Frase(fraseTotal)), eventos)
        job.cancel()
        job.join()
        assertEquals(1, motor.cancelados)
        assertEquals(0, motor.terminados)
        advanceUntilIdle()
        assertEquals(listOf(Frase(fraseTotal)), eventos)
    }

    @Test
    fun `first no collect tambem cancela o motor`() = runTest {
        val motor = MotorFalso(planoComposto, "$fraseTotal $fraseAlimentacao", travaNoFim = true)
        val primeiro = AssistenteLlm(motor, contrato, 30_000).responder(pergunta, emptyList(), dados).first()
        assertEquals(Frase(fraseTotal), primeiro)
        assertEquals(1, motor.cancelados)
    }

    @Test
    fun `mes futuro sem lancamentos passa a frase sem numero inventado`() = runTest {
        val plano = """{"chamadas":[{"f":"consultar","periodo":"2027-12"}]}"""
        val nada = "Em dezembro de 2027 não encontrei gastos."
        val sugestoes = sugestoesTotal

        assertEquals(listOf(Frase(nada), Fim(plano, sugestoes)), coletar(MotorFalso(plano, nada), p = "Quanto gastei em dezembro de 2027?"))

        // o modelo inventa um valor: a frase é reprovada e entra a frase pronta
        val inventado = coletar(MotorFalso(plano, "Em dezembro de 2027 você gastou R$ 500."), p = "Quanto gastei em dezembro de 2027?")
        assertEquals(listOf(Frase(nada), Fim(plano, sugestoes)), inventado)
        val semAno = inventado.filterIsInstance<Frase>().joinToString(" ") { it.texto.replace("2027", "") }
        assertFalse(semAno, semAno.any { it.isDigit() })
    }

    @Test
    fun `tempo esgotado depois de 1 frase completa com as frases prontas`() = runTest {
        val motor = MotorFalso(
            planoComposto, "$fraseTotal $fraseAlimentacao $fraseReceita",
            esperaAntes = mapOf(0 to 1_000L, 16 to 20_000L),
        )
        val eventos = coletar(motor, tempoLimiteMs = 10_000)
        assertEquals(listOf(Frase(fraseTotal), Frase(prontas[1]), Frase(prontas[2]), Fim(planoComposto, sugestoesTotal)), eventos)
        assertEquals(1, motor.cancelados)
    }

    @Test
    fun `tempo esgotado antes da primeira frase usa o sistema atual`() = runTest {
        val motor = MotorFalso(planoComposto, "$fraseTotal $fraseAlimentacao", esperaAntes = mapOf(5 to 20_000L))
        assertEquals(listOf(UsarSistemaAtual), coletar(motor, tempoLimiteMs = 10_000))
        assertEquals(1, motor.cancelados)
    }

    @Test
    fun `erro no motor antes da primeira frase usa o sistema atual`() = runTest {
        val motor = object : MotorDeTexto {
            override suspend fun gerar(prompt: String, gramatica: String?, maxTokens: Int, prefixo: String, aoPedaco: (String) -> Unit): String =
                if (gramatica != null) planoComposto else throw IllegalStateException("contexto estourado")
            override fun liberar() = Unit
        }
        assertEquals(listOf(UsarSistemaAtual), coletar(motor))
    }

    @Test
    fun `ultima frase com ponto e sem espaco depois passa no fim`() = runTest {
        val eventos = coletar(MotorFalso(planoComposto, "$fraseTotal $fraseAlimentacao $fraseReceita"))
        assertEquals(Frase(fraseReceita), eventos[2])
    }

    @Test
    fun `ultima frase sem pontuacao e descartada mesmo verificando e entra a pronta`() = runTest {
        // limite de tokens no meio da frase: "Você recebeu R$ 3.000" verifica, mas pode estar cortada
        val cortada = fraseReceita.removeSuffix(" em novembro.")
        val eventos = coletar(MotorFalso(planoComposto, "$fraseTotal $fraseAlimentacao $cortada"))
        assertEquals(listOf(Frase(fraseTotal), Frase(fraseAlimentacao), Frase(prontas[2]), Fim(planoComposto, sugestoesTotal)), eventos)
    }

    @Test
    fun `modelo que termina a resposta nao tem frase pronta colada`() = runTest {
        val motor = MotorFalso(planoComposto, fraseTotal)
        val eventos = coletar(motor)
        assertEquals(listOf(Frase(fraseTotal), Fim(planoComposto, sugestoesTotal)), eventos)
        assertEquals(1, motor.terminados)
    }

    @Test
    fun `frase sem numero passa sem frase pronta quando algum dado foi citado`() = runTest {
        val semNumero = "Alimentação foi o destaque do mês."
        val eventos = coletar(MotorFalso(planoComposto, "$fraseTotal $semNumero"))
        assertEquals(listOf(Frase(fraseTotal), Frase(semNumero), Fim(planoComposto, sugestoesTotal)), eventos)
    }

    @Test
    fun `limite de 4 frases corta a geracao`() = runTest {
        val plano = """{"chamadas":[{"f":"consultar"},{"f":"consultar","categoria":"Alimentação"},""" +
            """{"f":"consultar","categoria":"Lazer"},{"f":"consultar","tipo":"receita"}]}"""
        val lazer = "Com Lazer foram R$ 300."
        val motor = MotorFalso(plano, "$fraseTotal $fraseAlimentacao $lazer $fraseReceita $fraseTotal ", travaNoFim = true)
        val eventos = coletar(motor)
        assertEquals(
            listOf(Frase(fraseTotal), Frase(fraseAlimentacao), Frase(lazer), Frase(fraseReceita), Fim(plano, sugestoesTotal)),
            eventos,
        )
        assertEquals(1, motor.cancelados)
    }

    @Test
    fun `erro no motor depois de uma frase completa com as prontas`() = runTest {
        val motor = MotorFalso(planoComposto, "$fraseTotal Com Alimen", erroNoFim = true)
        val eventos = coletar(motor)
        assertEquals(listOf(Frase(fraseTotal), Frase(prontas[1]), Frase(prontas[2]), Fim(planoComposto, sugestoesTotal)), eventos)
    }

    @Test
    fun `primeira frase reprovada da as frases prontas`() = runTest {
        // a regra da frase reprovada vale também para a primeira: os fatos já estão calculados
        val motor = MotorFalso(planoComposto, "Em novembro você gastou R$ 999. $fraseAlimentacao", travaNoFim = true)
        assertEquals(prontas.map { Frase(it) } + Fim(planoComposto, sugestoesTotal), coletar(motor))
        assertEquals(1, motor.cancelados)
    }

    @Test
    fun `plano com todas as chamadas descartadas usa o sistema atual e nao a recusa`() = runTest {
        val plano = """{"chamadas":[{"f":"consultar","categoria":"Viagem"}]}"""
        assertEquals(listOf(UsarSistemaAtual), coletar(MotorFalso(plano)))
    }

    @Test
    fun `historico entra no prompt do plano`() = runTest {
        val anterior = """{"chamadas":[{"f":"consultar"}]}"""
        val motor = MotorFalso(planoComposto, fraseTotal)
        coletar(motor, p = "E no mês passado?", historico = listOf("Quanto gastei?" to anterior))
        val esperado = "<|im_start|>user\nPergunta: Quanto gastei?<|im_end|>\n<|im_start|>assistant\n$anterior<|im_end|>\n"
        assertTrue(motor.prompts[0], motor.prompts[0].contains(esperado))
    }

    @Test
    fun `think no comeco e removido`() = runTest {
        val eventos = coletar(MotorFalso(planoComposto, "<think>\nR$ 999. Pensando.\n</think>\n\n$fraseTotal $fraseAlimentacao $fraseReceita"))
        assertEquals(listOf(Frase(fraseTotal), Frase(fraseAlimentacao), Frase(fraseReceita), Fim(planoComposto, sugestoesTotal)), eventos)
    }

    @Test
    fun `think sem fim nao produz frase e entram as prontas`() = runTest {
        val eventos = coletar(MotorFalso(planoComposto, "<think>\nR$ 999. Pensando. Mais."))
        assertEquals(prontas.map { Frase(it) } + Fim(planoComposto, sugestoesTotal), eventos)
    }

    @Test
    fun `frase repetida pelo modelo sai uma vez e nao conta para o limite`() = runTest {
        val motor = MotorFalso(planoComposto, "$fraseTotal ${fraseTotal.uppercase()} $fraseTotal $fraseAlimentacao $fraseReceita")
        val eventos = coletar(motor)
        assertEquals(listOf(Frase(fraseTotal), Frase(fraseAlimentacao), Frase(fraseReceita), Fim(planoComposto, sugestoesTotal)), eventos)
    }

    @Test
    fun `frase pronta igual a uma ja emitida nao repete`() = runTest {
        // a pronta do 2o fato e a frase que o modelo já disse (sem o ponto final): só entra a do 3o
        val motor = MotorFalso(planoComposto, "$fraseTotal ${prontas[1].removeSuffix(".")} $fraseReceita")
        val frases = coletar(motor).filterIsInstance<Frase>().map { it.texto }
        assertEquals(frases.distinct(), frases)
    }

    @Test
    fun `frases normalizadas ignoram caixa pontuacao final e espacos`() {
        assertEquals(AssistenteLlm.normalizada("Não encontrei gastos em outubro."), AssistenteLlm.normalizada("  não encontrei gastos em outubro!  "))
    }

    private val historicoDeTotal = listOf("Quanto gastei?" to """{"chamadas":[{"f":"consultar"}]}""")

    @Test
    fun `pergunta fora do escopo nao leva o historico ao plano e vira recusa`() = runTest {
        val vazio = """{"chamadas":[]}"""
        val motor = MotorFalso(vazio)
        val eventos = coletar(motor, p = "Qual a capital da França?", historico = historicoDeTotal)
        assertEquals(listOf(Frase(contrato.textoRecusa), Fim(vazio, Perguntas.SUGESTOES_INICIAIS)), eventos)
        assertEquals(1, motor.prompts.size)
        assertFalse(motor.prompts[0].contains("Quanto gastei?"))
    }

    @Test
    fun `continuacao leva o historico ao plano`() = runTest {
        val motor = MotorFalso(planoComposto, fraseTotal)
        coletar(motor, p = "E em outubro?", historico = historicoDeTotal)
        assertTrue(motor.prompts[0].contains("Pergunta: Quanto gastei?"))
    }

    @Test
    fun `ehContinuacao separa continuacao de pergunta nova`() {
        listOf(
            "e em outubro?", "E no mês passado?", "e em Lazer?", "Quanto foi isso em setembro?", "outubro?", "ah, e com Alimentação",
            "agora Lazer", "mesma coisa pra Transporte", "e quanto a Lazer", "e o mês passado",
            "Teve mais algum? Você disse que são dois", "tem mais algum gasto assim?", "Porque o previsto é 3543?",
            "por que deu esse valor?", "você falou que gastei muito, onde?",
        ).forEach { assertTrue(it, AssistenteLlm.ehContinuacao(it)) }
        listOf(
            "qual a capital da Franca", "me recomenda um restaurante japones", "quantos anos tem a lua",
            "por que o ceu e azul",
            "Quanto gastei esse mês, quanto foi com Alimentação e quanto recebi?", "escreve um email pro meu chefe pedindo ferias", "",
        ).forEach { assertFalse(it, AssistenteLlm.ehContinuacao(it)) }
    }

    @Test
    fun `segmentacao nao corta valor nem abreviacao`() {
        assertNull(AssistenteLlm.proximaFrase("Você gastou R$ 1.234,56.", 0))
        assertEquals("Você gastou R$ 1.234,56." to 24, AssistenteLlm.proximaFrase("Você gastou R$ 1.234,56. Depois", 0))
        assertEquals(
            "Foram aprox. R$ 300 com Lazer." to 30,
            AssistenteLlm.proximaFrase("Foram aprox. R$ 300 com Lazer. E mais", 0),
        )
        assertEquals("Linha um" to 9, AssistenteLlm.proximaFrase("Linha um\nLinha dois", 0))
        assertNull(AssistenteLlm.semPensamento("  <thi"))
        assertEquals("Oi.", AssistenteLlm.semPensamento("<think>x</think>Oi."))
    }
}
