package com.example.financacelular.ui

import com.example.financacelular.data.CartaoEntity
import com.example.financacelular.data.Categoria
import com.example.financacelular.data.TipoTransacao
import com.example.financacelular.data.Transacao
import com.example.financacelular.ia.GoldenIa
import com.example.financacelular.ia.Mensagem
import com.example.financacelular.ia.llm.AssistenteConversa
import com.example.financacelular.ia.llm.ContratoCinco
import com.example.financacelular.ia.llm.DadosDaConversa
import com.example.financacelular.ia.llm.MotorDeTexto
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import kotlin.coroutines.EmptyCoroutineContext

/** A conversa da aba Assistente com o modelo do contrato 5. */
class ConversaCincoTest {
    private val contrato = ContratoCinco(GoldenIa.asset("llm/contrato5.json").readText(Charsets.UTF_8))
    private val novembro = YearMonth.of(2026, 11)
    private val categorias = listOf(
        Categoria(1, "Alimentação", TipoTransacao.DESPESA), Categoria(2, "Lazer", TipoTransacao.DESPESA),
        Categoria(4, "Salário", TipoTransacao.RECEITA),
    )
    private val dados = DadosDaConversa(
        listOf(
            Transacao(id = 1, valorCentavos = 80_000, data = novembro.atDay(10), categoriaId = 2, tipo = TipoTransacao.DESPESA),
            Transacao(id = 2, valorCentavos = 30_000, data = novembro.atDay(12), categoriaId = 1, tipo = TipoTransacao.DESPESA),
        ),
        categorias, emptyList(), emptyList(), emptyList(), emptyList(), novembro, LocalDate.of(2026, 11, 26),
        cartoes = listOf(CartaoEntity(1, "Nubank", 25, 5), CartaoEntity(2, "Inter", 25, 5)),
    )

    /** Cada geração devolve a próxima saída; `parar[n]` segura a geração n depois do primeiro pedaço. */
    private class MotorFalso(vararg saidas: String, val parar: Map<Int, CompletableDeferred<Unit>> = emptyMap()) : MotorDeTexto {
        private val fila = ArrayDeque(saidas.toList())
        val prompts = ArrayList<String>()
        override suspend fun gerar(prompt: String, gramatica: String?, maxTokens: Int, prefixo: String, aoPedaco: (String) -> Unit): String {
            val n = prompts.size
            prompts += prompt
            val saida = fila.removeFirstOrNull() ?: error("sem saída")
            val portao = parar[n]
            if (portao == null) saida.chunked(4).forEach(aoPedaco) else {
                aoPedaco(saida)
                portao.await()
            }
            return saida
        }

        override fun liberar() = Unit
    }

    private fun conversa(scope: CoroutineScope, motor: MotorDeTexto?) = ConversaDoAssistente(
        scope = scope,
        llm = { null },
        dados = { dados },
        sistemaAtual = { "do sistema atual" to listOf("outra") },
        textoNaoEntendi = "não entendi",
        contexto = EmptyCoroutineContext,
        conversaCinco = { motor?.let { AssistenteConversa(it, contrato, 30_000) } },
    )

    private fun consulta(categoria: String) =
        "<tool_call>\n<function=consultar>\n<parameter=periodo>\natual\n</parameter>\n<parameter=categoria>\n$categoria\n" +
            "</parameter>\n</function>\n</tool_call>"

    private suspend fun ConversaDoAssistente.fazer(pergunta: String) {
        perguntar(pergunta)
        pensando.first { !it }
    }

    @Test
    fun `a resposta junta as frases e guarda de onde vieram os numeros`() = runTest {
        val motor = MotorFalso(consulta("Lazer"), "Em novembro, Lazer somou R$ 800.\n- é o maior gasto")
        val c = conversa(backgroundScope, motor)
        c.fazer("e lazer?")
        val resposta = c.conversa.value.last()
        assertEquals("Em novembro, Lazer somou R$ 800.\n- é o maior gasto", resposta.texto)
        assertEquals(listOf("Em novembro você gastou R$ 800 em Lazer."), resposta.fontes.map { it.frase })
        assertNull(c.andamento.value)
    }

    @Test
    fun `os atalhos nao respondem quando ha modelo, e respondem sem ele`() = runTest {
        val motor = MotorFalso("Oi! Posso ajudar?")
        val comModelo = conversa(backgroundScope, motor)
        comModelo.fazer("oi")
        assertEquals("Oi! Posso ajudar?", comModelo.conversa.value.last().texto)
        val semModelo = conversa(backgroundScope, null)
        semModelo.fazer("oi")
        assertTrue(semModelo.conversa.value.last().texto, semModelo.conversa.value.last().texto != "do sistema atual")
    }

    @Test
    fun `enquanto gera mostra a consulta e a frase em andamento com os numeros escondidos`() = runTest {
        val portao = CompletableDeferred<Unit>()
        val motor = MotorFalso(consulta("Lazer"), "Em novembro foram R$ 800", parar = mapOf(1 to portao))
        val c = conversa(backgroundScope, motor)
        c.perguntar("e lazer?")
        runCurrent()
        assertEquals(Andamento("Olhando seus gastos com Lazer…", "Em novembro foram R$ …"), c.andamento.value)
        portao.complete(Unit)
        c.pensando.first { !it }
        assertNull(c.andamento.value)
    }

    @Test
    fun `a segunda pergunta leva a conversa anterior, e nova conversa comeca do zero`() = runTest {
        val motor = MotorFalso("Tudo certo.", "Claro.", "Oi de novo.")
        val c = conversa(backgroundScope, motor)
        c.fazer("como vai?")
        c.fazer("pode me ajudar?")
        assertTrue("como vai?" in motor.prompts[1] && "Tudo certo." in motor.prompts[1])
        c.novaConversa()
        assertTrue(c.conversa.value.isEmpty())
        c.fazer("oi")
        assertFalse("como vai?" in motor.prompts[2])
    }

    @Test
    fun `registrar gasto poe o cartao na resposta`() = runTest {
        val registrar = "<tool_call>\n<function=registrar_gasto>\n<parameter=valor>\n12.50\n</parameter>\n" +
            "<parameter=descricao>\nlanche\n</parameter>\n<parameter=categoria>\nAlimentação\n</parameter>\n" +
            "<parameter=data>\nontem\n</parameter>\n</function>\n</tool_call>"
        val c = conversa(backgroundScope, MotorFalso(registrar, "Confira antes de salvar."))
        c.fazer("lanche 12,50 ontem")
        val m: Mensagem = c.conversa.value.last()
        assertEquals("Confira antes de salvar.", m.texto)
        assertEquals("lanche", m.gasto!!.descricao)
        assertEquals(1_250L, m.gasto!!.valorCentavos)
        assertEquals(1L, m.gasto!!.categoriaId)
        assertEquals(LocalDate.of(2026, 11, 25), m.gasto!!.data)
        assertEquals(2, c.conversa.value.size)
    }

    @Test
    fun `quando falta informacao as opcoes aparecem ate a proxima pergunta`() = runTest {
        val semCartao = "<tool_call>\n<function=fatura>\n</function>\n</tool_call>"
        val c = conversa(backgroundScope, MotorFalso(semCartao, "De qual cartão?", "Certo."))
        c.fazer("e a fatura?")
        assertEquals(listOf("Nubank", "Inter"), c.opcoes.value)
        c.fazer("Nubank")
        assertTrue(c.opcoes.value.isEmpty())
    }

    @Test
    fun `parar interrompe a resposta e libera a proxima pergunta`() = runTest {
        val motor = MotorFalso("Primeira frase. Segunda", "Nova resposta.", parar = mapOf(0 to CompletableDeferred()))
        val c = conversa(backgroundScope, motor)
        c.perguntar("conta tudo")
        runCurrent()
        c.parar()
        runCurrent()
        assertFalse(c.pensando.value)
        assertNull(c.andamento.value)
        assertEquals("Primeira frase.", c.conversa.value.last().texto)
        c.fazer("e agora?")
        assertEquals("Nova resposta.", c.conversa.value.last().texto)
    }

    @Test
    fun `falha do modelo cai nos atalhos ou no sistema atual`() = runTest {
        val c = conversa(backgroundScope, MotorFalso())
        c.fazer("qualquer coisa estranha")
        assertEquals("do sistema atual", c.conversa.value.last().texto)
    }

    @Test
    fun `nao era isso junta a pergunta, o que a IA tentou e as perguntas anteriores, uma vez so`() = runTest {
        val motor = MotorFalso("Oi!", consulta("Lazer"), "Em novembro, Lazer somou R$ 800.")
        val c = conversa(backgroundScope, motor)
        c.fazer("oi")
        c.fazer("e lazer?")
        val erro = c.marcarErro(3)!!
        assertEquals("e lazer?", erro.pergunta)
        assertEquals("Em novembro, Lazer somou R$ 800.", erro.resposta)
        assertEquals(listOf("consultar periodo=atual categoria=Lazer"), erro.tentou)
        assertEquals(listOf("oi"), erro.anteriores)
        assertTrue(c.conversa.value[3].marcada)
        assertNull(c.marcarErro(3))
        assertNull(c.marcarErro(2))
        assertNull(c.marcarErro(99))
    }
}
