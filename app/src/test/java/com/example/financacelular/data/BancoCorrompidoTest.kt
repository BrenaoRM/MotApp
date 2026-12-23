package com.example.financacelular.data

import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.financacelular.caracterizacao.TesteComBancoDoApp
import com.example.financacelular.caracterizacao.esperarPor
import com.example.financacelular.data.backup.BackupManager
import com.example.financacelular.data.backup.RestauroBanco
import com.example.financacelular.data.preferencias.ContaDrive
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate

/** Banco danificado: o SQLite apaga o arquivo e o Room cria outro vazio, que não pode ir para o Drive sozinho. */
@RunWith(AndroidJUnit4::class)
class BancoCorrompidoTest : TesteComBancoDoApp() {
    private val conta = "a@example.com"
    private val banco get() = app.getDatabasePath(AppDatabase.NOME_ARQUIVO_BANCO)
    private val guardado get() = File(banco.parentFile, "financa_celular.corrompido.db")
    private val marcado get() = ContaDrive.prefs(app).getBoolean("banco_corrompido", false)

    @Before
    fun conectar() = ContaDrive.prefs(app).edit(commit = true) { putString(ContaDrive.EMAIL, conta) }

    @After
    fun limpar() = ContaDrive.prefs(app).edit(commit = true) { clear() }

    private fun danificar(texto: String): ByteArray {
        FinancaRepository.destruirInstancia()
        AppDatabase.destruirInstancia()
        banco.writeText(texto.repeat(400))
        return banco.readBytes()
    }

    private fun repoAtual() = FinancaRepository.getInstance(AppDatabase.getInstance(app))

    /** Abre o banco como qualquer tela abriria: o Room recria e semeia as categorias padrão. */
    private fun abrir() = runBlocking { repoAtual().listarCategorias().map { it.size }.esperarPor(9) }

    @Test
    fun guardaUmaCopiaDoArquivoEMarcaAntesDeOBancoSerRecriado() {
        val danificado = danificar("primeiro estrago ")

        abrir()

        assertTrue("marca", marcado)
        assertArrayEquals(danificado, guardado.readBytes())
    }

    @Test
    fun guardaTambemOWalQueAindaNaoTinhaEntradoNoArquivo() {
        danificar("estrago ")
        File(banco.absolutePath + "-wal").writeText("ultimos lancamentos")

        BancoCorrompido.guardar(app)

        assertEquals("ultimos lancamentos", File(guardado.absolutePath + "-wal").readText())
        assertTrue("quem apaga é o tratamento padrão, depois", banco.exists())
    }

    @Test
    fun semEspacoParaACopiaOArquivoEMovido() {
        val danificado = danificar("estrago ")
        // Nome temporário ocupado por uma pasta: a cópia falha como falharia com o armazenamento cheio
        val ocupado = File(guardado.absolutePath + ".tmp")
        File(ocupado, "x").apply { parentFile?.mkdirs() }.writeText("x")

        abrir()
        ocupado.deleteRecursively()

        assertTrue(marcado)
        assertArrayEquals(danificado, guardado.readBytes())
    }

    @Test
    fun segundoEstragoNaoSubstituiACopiaAindaNaoResolvida() {
        val primeiro = danificar("primeiro estrago ")
        abrir()
        val segundo = danificar("segundo estrago ")
        abrir()

        assertArrayEquals(primeiro, guardado.readBytes())
        assertArrayEquals(
            "os lançamentos feitos com o backup pausado só existiam aqui",
            segundo, File(banco.parentFile, "financa_celular.corrompido2.db").readBytes()
        )
    }

    @Test
    fun aMarcaEGravadaAntesDeOArquivoSerTocado() {
        danificar("estrago ")
        val vistos = mutableListOf<Boolean>()
        val ouvinte = SharedPreferences.OnSharedPreferenceChangeListener { _, chave ->
            if (chave == "banco_corrompido") vistos += guardado.exists()
        }
        ContaDrive.prefs(app).registerOnSharedPreferenceChangeListener(ouvinte)
        BancoCorrompido.guardar(app)
        ContaDrive.prefs(app).unregisterOnSharedPreferenceChangeListener(ouvinte)

        assertEquals(listOf(false), vistos)
        assertTrue(guardado.exists())
    }

    @Test
    fun depoisDeResolvidoUmNovoEstragoGuardaOArquivoNovo() {
        danificar("primeiro estrago ")
        abrir()
        ContaDrive.prefs(app).edit(commit = true) { remove("banco_corrompido") }
        val segundo = danificar("segundo estrago ")
        abrir()

        assertTrue(marcado)
        assertArrayEquals(segundo, guardado.readBytes())
    }

    @Test
    fun envioRecusadoMesmoQuandoOEstragoSoApareceAoExportar() = runBlocking {
        danificar("estrago ")

        val envio = BackupManager.prepararEnvio(app, conta)

        assertEquals(BackupManager.Envio.BancoCorrompido, envio)
        assertEquals(0, app.cacheDir.listFiles().orEmpty().count { it.name.startsWith("backup_envio_") })
    }

    @Test
    fun envioContinuaRecusadoComLancamentoNovo() = runBlocking {
        danificar("estrago ")
        abrir()
        repoAtual().salvarTransacao(
            Transacao(
                valorCentavos = 1_000, data = LocalDate.of(2026, 10, 6), anoMes = "2026-10", categoriaId = 1,
                tipo = TipoTransacao.DESPESA, descricao = "Pão"
            )
        )

        assertEquals(BackupManager.Envio.BancoCorrompido, BackupManager.prepararEnvio(app, conta))
        // Quem já escolheu manter os dados do aparelho pode enviar
        val escolhido = BackupManager.prepararEnvio(app, conta, aceitaCorrompido = true)
        assertTrue(escolhido is BackupManager.Envio.Pronto)
        (escolhido as BackupManager.Envio.Pronto).copia.delete()
        Unit
    }

    @Test
    fun restaurarOBackupApagaAMarca() {
        val bom = File(app.cacheDir, "bom.db")
        FinancaRepository.destruirInstancia()
        AppDatabase.destruirInstancia()
        banco.copyTo(bom, overwrite = true)
        danificar("estrago ")
        abrir()
        assertTrue(marcado)

        assertEquals(RestauroBanco.Resultado.OK, RestauroBanco.restaurar(app, bom, conta))
        assertTrue("só sai depois de o Room abrir o restaurado", marcado)
        RestauroBanco.concluirPendente(app)

        assertFalse(marcado)
    }

    @Test
    fun envioRecusadoSeAContaMudouOuHaRestauroPendente() = runBlocking {
        assertEquals(BackupManager.Envio.ContaMudou, BackupManager.prepararEnvio(app, "outra@example.com"))
        ContaDrive.prefs(app).edit(commit = true) { putBoolean(ContaDrive.RESTAURO_PENDENTE, true) }
        assertEquals(BackupManager.Envio.ContaMudou, BackupManager.prepararEnvio(app, conta))
    }

    @Test
    fun semOBancoNaoEnviaUmaCopiaAntigaDaMesmaPasta() = runBlocking {
        FinancaRepository.destruirInstancia()
        AppDatabase.destruirInstancia()
        banco.copyTo(File(banco.absolutePath + ".bak"), overwrite = true)
        banco.delete()

        assertEquals(BackupManager.Envio.Falhou, BackupManager.prepararEnvio(app, conta))
    }
}
