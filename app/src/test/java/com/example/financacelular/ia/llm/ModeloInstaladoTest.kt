package com.example.financacelular.ia.llm

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.financacelular.ia.GoldenIa
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.security.MessageDigest

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ModeloInstaladoTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val g = GerenciadorDeModelo

    private fun modelo(conteudo: String, contrato: Int = ModelosIa.CONTRATO_DO_APP, modo: ModoIa = ModoIa.MEDIA): ModeloDisponivel {
        val sha = MessageDigest.getInstance("SHA-256").digest(conteudo.toByteArray()).joinToString("") { "%02x".format(it) }
        val arquivo = ArquivoDeModelo("m.gguf", "https://x/m.gguf", sha, conteudo.length.toLong())
        return ModeloDisponivel(modo, listOf(arquivo), 1, 45_000, contrato)
    }

    private fun gravar(m: ModeloDisponivel, conteudo: String) =
        File(g.pasta(context).apply { mkdirs() }, g.nomeNoDisco(m.arquivos.first())).apply { writeText(conteudo) }

    private fun instalar(m: ModeloDisponivel, conteudo: String) {
        gravar(m, conteudo)
        g.concluir(context, 1L, m)
    }

    @Before fun limpar() {
        context.getSharedPreferences("ia_avancada", Context.MODE_PRIVATE).edit().clear().commit()
        g.pasta(context).deleteRecursively()
        g.reiniciarParaTeste()
    }

    @Test fun contratoDoAppEOMesmoDoAsset() =
        assertEquals(ContratoLlm(GoldenIa.asset("llm/contrato.json").readText()).versao, ModelosIa.CONTRATO_DO_APP)

    @Test fun migraQuemJaTinhaModeloComoContratoUm() {
        val antigo = ModelosIa.contrato1.first { it.modo == ModoIa.MEDIA }
        assertEquals(antigo, g.migrar(ModoIa.MEDIA, antigo.arquivos.map { it.sha256.lowercase() }.toSet()))
        assertEquals(1, antigo.contrato)
        assertNull(g.migrar(ModoIa.MEDIA, setOf("nada")))
    }

    @Test fun modeloDeOutroContratoNaoCarrega() {
        instalar(modelo("velho", contrato = 1), "velho")
        assertNull(g.caminhoPronto(context))
        assertEquals(EstadoModelo.Antigo(ModoIa.MEDIA), g.estado.value)
    }

    @Test fun falhaNaAtualizacaoMantemOAntigo() {
        instalar(modelo("atual"), "atual")
        val caminho = g.caminhoPronto(context)
        assertNotNull(caminho)
        g.definirEstado(1L, EstadoModelo.Baixando(ModoIa.MEDIA, 0.5f))
        assertEquals(caminho, g.caminhoPronto(context))
        g.falhar(context, 1L, ModoIa.MEDIA)
        assertEquals(EstadoModelo.Pronto(ModoIa.MEDIA, falhou = true), g.estado.value)
        assertEquals(caminho, g.caminhoPronto(context))
    }

    @Test fun semModeloAntigoAFalhaApareceComoFalha() {
        g.falhar(context, 1L, ModoIa.MEDIA)
        assertEquals(EstadoModelo.Falhou(ModoIa.MEDIA), g.estado.value)
    }

    @Test fun modoQueDeixouDeExistirAtualizaParaOQueHa() {
        val media = modelo("velho", contrato = 1, modo = ModoIa.MEDIA)
        val unico = modelo("novo", modo = ModoIa.INTELIGENTE)
        assertEquals(unico, g.escolherAtualizacao(media, listOf(unico)))
        assertNull(g.escolherAtualizacao(unico, listOf(unico)))
        assertNull(g.escolherAtualizacao(media, emptyList()))
    }

    @Test fun concluirApagaOAntigo() {
        val a = modelo("um")
        val b = modelo("dois")
        instalar(a, "um")
        val velho = File(g.caminhoPronto(context)!!)
        instalar(b, "dois")
        assertEquals(false, velho.exists())
        assertEquals(b, g.modeloInstalado(context))
    }
}
