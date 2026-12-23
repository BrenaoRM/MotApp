package com.example.financacelular.ia.llm

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class DonoDoMotorTest {
    private val eventos = ArrayList<String>()
    private var falhar = false
    /** Segura a liberação de um motor, como a geração que ainda está parando. */
    private var segurar: CompletableDeferred<Unit>? = null
    private var aoAbrir: () -> Unit = {}

    private inner class Falso(val nome: String) : MotorDeTexto {
        override suspend fun gerar(prompt: String, gramatica: String?, maxTokens: Int, prefixo: String, aoPedaco: (String) -> Unit) = ""
        override fun liberar() { eventos += "liberar $nome" }
        override suspend fun liberarEEsperar() {
            liberar()
            segurar?.await()
            eventos += "solto $nome"
        }
    }

    private val dono = DonoDoMotor { a, contexto ->
        aoAbrir()
        eventos += "abrir ${a.modelo} $contexto"
        if (falhar) null else Falso(a.modelo)
    }
    private val a = ArquivosProntos("a", null)
    private val b = ArquivosProntos("b", null)

    private suspend fun motorCom(arquivos: ArquivosProntos, contexto: Int) = dono.motorCom { PedidoDeMotor(arquivos, contexto) }

    @Test fun `quem esperou a vez abre o modelo que vale agora`() = runBlocking {
        var instalado = a
        motorCom(b, 2048)
        val solta = CompletableDeferred<Unit>()
        segurar = solta
        val primeira = async(start = CoroutineStart.UNDISPATCHED) { motorCom(a, 2048) }
        val segunda = async(start = CoroutineStart.UNDISPATCHED) { dono.motorCom { PedidoDeMotor(instalado, 2048) } }
        instalado = b
        solta.complete(Unit)
        primeira.await()
        assertEquals("b", segunda.await()!!.nome)
    }

    @Test fun `o modelo anterior sai da memoria antes de abrir o novo`() = runBlocking {
        motorCom(a, 2048)
        val solta = CompletableDeferred<Unit>()
        segurar = solta
        val novo = async(start = CoroutineStart.UNDISPATCHED) { motorCom(b, 4096) }
        yield()
        assertEquals(listOf("abrir a 2048", "liberar a"), eventos)
        solta.complete(Unit)
        assertEquals("b", novo.await()!!.nome)
        assertEquals(listOf("abrir a 2048", "liberar a", "solto a", "abrir b 4096"), eventos)
    }

    @Test fun `quem desiste da troca no meio nao deixa dois modelos abertos`() = runBlocking {
        motorCom(a, 2048)
        val solta = CompletableDeferred<Unit>()
        segurar = solta
        val desistente = launch(start = CoroutineStart.UNDISPATCHED) { motorCom(b, 2048) }
        desistente.cancel()
        val outro = async(start = CoroutineStart.UNDISPATCHED) { motorCom(b, 2048) }
        yield()
        assertEquals(listOf("abrir a 2048", "liberar a"), eventos)
        solta.complete(Unit)
        assertNotNull(outro.await())
        assertEquals(listOf("abrir a 2048", "liberar a", "solto a"), eventos.take(3))
    }

    @Test fun `os mesmos arquivos usam o motor ja aberto`() = runBlocking {
        assertSame(motorCom(a, 2048), motorCom(a, 2048))
        assertEquals(listOf("abrir a 2048"), eventos)
    }

    @Test fun `desativar solta o motor e trocar de modelo nao interrompe o que ainda vale`() = runBlocking {
        motorCom(a, 2048)
        assertEquals(false, dono.aoMudarModelo { a })
        assertEquals(listOf("abrir a 2048"), eventos)
        assertEquals(true, dono.aoMudarModelo { null })
        assertEquals(listOf("abrir a 2048", "liberar a", "solto a"), eventos)
    }

    @Test fun `quem falhou so tenta de novo quando o modelo muda`() = runBlocking {
        falhar = true
        assertNull(motorCom(a, 2048))
        falhar = false
        assertNull(motorCom(a, 2048))
        assertEquals(1, eventos.size)
        dono.aoMudarModelo { a }
        assertNotNull(motorCom(a, 2048))
    }

    @Test fun `fechar a tela enquanto o modelo abre nao deixa motor sem dono`() = runBlocking {
        aoAbrir = { dono.encerrar() }
        assertNull(motorCom(a, 2048))
        assertEquals(listOf("abrir a 2048", "liberar a"), eventos)
        assertNull(motorCom(a, 2048))
        assertEquals(2, eventos.size)
    }

    @Test fun `depois de faltar memoria a proxima pergunta abre de novo`() = runBlocking {
        motorCom(a, 2048)
        dono.liberar()
        motorCom(a, 2048)
        assertEquals(listOf("abrir a 2048", "liberar a", "solto a", "abrir a 2048"), eventos)
    }
}
