package com.example.financacelular.ia.llm

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkManager
import com.example.financacelular.ia.GoldenIa
import com.example.financacelular.ia.conversa.ContratoCinco
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.Signature

@RunWith(RobolectricTestRunner::class)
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
        assertEquals(ContratoCinco(GoldenIa.asset("llm/contrato5.json").readText()).versao, ModelosIa.CONTRATO_DO_APP)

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

    private fun arquivo(nome: String, conteudo: String, adaptador: Boolean = false) =
        modelo(conteudo).arquivos.first().copy(nome = nome, adaptador = adaptador)

    private fun comAdaptador(lora: String) = ModeloDisponivel(
        ModoIa.INTELIGENTE, listOf(arquivo("base.gguf", "a base"), arquivo("lora.gguf", lora, adaptador = true)),
        1, 45_000, ModelosIa.CONTRATO_DO_APP,
    )

    private fun disco(a: ArquivoDeModelo) = File(g.pasta(context), g.nomeNoDisco(a))

    private fun instalarComAdaptador(lora: String): ModeloDisponivel {
        val m = comAdaptador(lora)
        g.pasta(context).mkdirs()
        disco(m.arquivos[0]).writeText("a base")
        disco(m.arquivos[1]).writeText(lora)
        g.concluir(context, 1L, m)
        return m
    }

    @Test fun prontoDevolveBaseEAdaptador() {
        val m = instalarComAdaptador("ajuste um")
        val p = g.arquivosProntos(context)!!
        assertEquals(disco(m.arquivos[0]).absolutePath, p.modelo)
        assertEquals(disco(m.arquivos[1]).absolutePath, p.adaptador)
        assertEquals(p.modelo, g.caminhoPronto(context))
    }

    @Test fun trocarSoOAdaptadorBaixaPoucoEMantemABase() {
        val velho = instalarComAdaptador("ajuste um")
        val novo = comAdaptador("ajuste dois, maior")
        assertEquals(novo.arquivos[1].bytes, g.bytesParaBaixar(context, novo))
        assertEquals(novo, g.escolherAtualizacao(velho, listOf(novo)))
        val antes = g.arquivosProntos(context)!!
        instalarComAdaptador("ajuste dois, maior")
        val depois = g.arquivosProntos(context)!!
        assertEquals(antes.modelo, depois.modelo)
        assertEquals(false, antes == depois)
        assertEquals(false, disco(velho.arquivos[1]).exists())
        assertEquals(true, disco(velho.arquivos[0]).exists())
    }

    /** O nome de cada arquivo é o publicado (leva o hash): o catálogo e a lista embutida dão o mesmo nome no disco. */
    @Test fun listaEmbutidaESempreBaseMaisAdaptadorDoContratoDoApp() = ModelosIa.disponiveis.forEach { m ->
        assertEquals(ModoIa.INTELIGENTE to ModelosIa.CONTRATO_DO_APP, m.modo to m.contrato)
        assertEquals(listOf(false, true), m.arquivos.map { it.adaptador })
        m.arquivos.forEach {
            assertEquals(true, it.url.startsWith(BASE_DOS_MODELOS) && it.url.endsWith("/" + it.nome))
            assertEquals(true, it.nome.endsWith("-" + it.sha256.take(8) + ".gguf"))
        }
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

    @Test fun desativarApagaOComecoGuardadoDaConversa() {
        if (!WorkManager.isInitialized()) WorkManager.initialize(context, Configuration.Builder().setExecutor { it.run() }.build())
        instalar(modelo("um"), "um")
        val comeco = File(g.pastaDoComeco(context).apply { mkdirs() }, "comeco.bin").apply { writeText("resumo financeiro") }
        g.desativar(context)
        assertEquals(false, comeco.exists())
        assertNull(g.modeloInstalado(context))
    }

    private val chaves = KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()

    private fun guardarCatalogo(contrato: Int) {
        val json = """{"contrato":$contrato,"sequencia":1,"modelos":[]}""".toByteArray()
        val assinatura = Signature.getInstance("SHA256withECDSA").run { initSign(chaves.private); update(json); sign() }
        assertNotNull(RepositorioDeCatalogo.aceitar(g.pastaDoCatalogo(context), json, assinatura, chaves.public, contrato))
    }

    @Test fun catalogoDoMesmoContratoSoEConsultadoUmaVezPorHora() {
        g.pastaDoCatalogo(context).deleteRecursively()
        var consultas = 0
        fun consultar(agora: Long) = g.consultarCatalogo(context, chaves.public, 4, agora) {
            consultas++
            guardarCatalogo(4)
            Catalogo(4, 1, emptyList())
        }
        consultar(10_000_000)
        consultar(10_000_000 + 59 * 60_000)
        assertEquals(1, consultas)
        consultar(10_000_000 + 60 * 60_000)
        assertEquals(2, consultas)
    }

    @Test fun trocarDeContratoNaoEsperaAHoraDaConsultaAnterior() {
        g.pastaDoCatalogo(context).deleteRecursively()
        var consultas = 0
        fun consultar(contrato: Int, agora: Long) = g.consultarCatalogo(context, chaves.public, contrato, agora) {
            consultas++
            guardarCatalogo(contrato)
            Catalogo(contrato, 1, emptyList())
        }
        consultar(4, 10_000_000)
        consultar(5, 10_060_000)
        assertEquals(2, consultas)
        consultar(5, 10_120_000)
        assertEquals(2, consultas)
    }

    /** Visto no celular virtual: com o modelo no disco, a tela dizia "Desligada" em uma de cada seis aberturas. */
    @Test fun avisoDoDownloadConcluidoNaoDescartaALeituraDoDisco() {
        val antigo = EstadoModelo.Antigo(ModoIa.INTELIGENTE)
        g.restaurarCom { g.jobVigente(7L); antigo }
        assertEquals(antigo, g.estado.value)
    }

    @Test fun desativarDuranteALeituraDoDiscoContinuaValendo() {
        g.restaurarCom { g.jobVigente(7L); g.invalidarJob(); EstadoModelo.Pronto(ModoIa.INTELIGENTE) }
        assertEquals(EstadoModelo.Desativado, g.estado.value)
    }
}
