package com.example.financacelular.ia.llm

import androidx.test.core.app.ApplicationProvider
import com.example.financacelular.ia.GoldenIa
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class CatalogoTest {
    private val par = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private val sha = "a".repeat(64)

    private fun json(
        contrato: Int = 2, sequencia: Int = 3, nome: String = "m.gguf", url: String = BASE_DOS_MODELOS + "modelo-ia-v3/m.gguf",
        hash: String = sha, bytes: Long = 10,
    ) = """{"contrato":$contrato,"sequencia":$sequencia,"modelos":[{"modo":"MEDIA","ramMinimaBytes":5,"tempoLimiteMs":45000,""" +
        """"arquivos":[{"nome":"$nome","url":"$url","sha256":"$hash","bytes":$bytes}]}]}"""

    private fun assinar(b: ByteArray) = Signature.getInstance("SHA256withECDSA").run {
        initSign(par.private)
        update(b)
        sign()
    }

    private fun ler(texto: String, guardada: Int = 0, assinatura: ByteArray? = null) =
        texto.toByteArray().let { lerCatalogo(it, assinatura ?: assinar(it), par.public, 2, guardada) }

    @Test fun aceitaValidoEMesmaSequencia() {
        val c = ler(json(), guardada = 3)!!
        assertEquals(3, c.sequencia)
        assertEquals(ModoIa.MEDIA to 2, c.modelos.single().let { it.modo to it.contrato })
    }

    @Test fun rejeita() {
        assertNull(ler(json(), assinatura = assinar("outro".toByteArray())))
        assertNull(ler(json(), assinatura = byteArrayOf(1, 2, 3)))
        for (ruim in listOf(
            json(contrato = 1), json(url = "https://exemplo.com/m.gguf"), json(url = BASE_DOS_MODELOS + "../../x/m.gguf"),
            json(nome = "../m.gguf"), json(nome = "a\\\\m.gguf"), json(hash = "abc"), json(bytes = 0), "{quebrado",
        )) assertNull(ruim, ler(ruim))
        assertNull(ler(json(sequencia = 2), guardada = 3))
    }

    @Test fun modeloVaiEVoltaDoJson() {
        val m = ler(json())!!.modelos.single()
        assertEquals(m, modeloDeJson(m.paraJson()))
    }

    @Test fun adaptadorVaiEVoltaESoValeDepoisDaBase() {
        fun arquivo(nome: String, marca: String) =
            """{"nome":"$nome","url":"${BASE_DOS_MODELOS}r/$nome","sha256":"$sha","bytes":10$marca}"""
        fun com(vararg arquivos: String) = ler(
            """{"contrato":2,"sequencia":1,"modelos":[{"modo":"INTELIGENTE","ramMinimaBytes":5,"tempoLimiteMs":9,""" +
                """"arquivos":[${arquivos.joinToString(",")}]}]}""",
        )
        val base = arquivo("base.gguf", "")
        val lora = arquivo("lora.gguf", ""","adaptador":true""")
        val m = com(base, lora)!!.modelos.single()
        assertEquals(listOf(false, true), m.arquivos.map { it.adaptador })
        assertEquals(m, modeloDeJson(m.paraJson()))
        assertNull("só o adaptador", com(lora))
        assertNull("adaptador na frente", com(lora, base))
        assertNull("dois adaptadores", com(base, lora, lora))
    }

    @Test fun guardaECarregaSoOQueConfere() {
        val pasta = File(ApplicationProvider.getApplicationContext<android.content.Context>().filesDir, "cat").apply { mkdirs() }
        val b = json().toByteArray()
        assertNotNull(RepositorioDeCatalogo.aceitar(pasta, b, assinar(b), par.public, 2))
        assertEquals(3, RepositorioDeCatalogo.guardado(pasta, par.public, 2)!!.sequencia)
        val antigo = json(sequencia = 1).toByteArray()
        assertNull(RepositorioDeCatalogo.aceitar(pasta, antigo, assinar(antigo), par.public, 2))
        File(pasta, "catalogo.json").appendText(" ")
        assertNull(RepositorioDeCatalogo.guardado(pasta, par.public, 2))
    }

    /** Gerado por ia/llm/test_publicar.py: o app aceita o que o script assina. */
    @Test fun aceitaOCatalogoDoScript() {
        val chave = chavePublica(GoldenIa.recurso("llm/catalogo/chave.pub").trim())
        val c = lerCatalogo(
            GoldenIa.recurso("llm/catalogo/catalogo-c2.json").toByteArray(),
            java.util.Base64.getDecoder().decode(GoldenIa.recurso("llm/catalogo/catalogo-c2.sig.b64").trim()), chave, 2, 0,
        )
        assertEquals(1, c!!.modelos.size)
    }
}
