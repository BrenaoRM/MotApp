package com.example.financacelular.telas.configuracoes

import android.os.Looper
import androidx.core.content.edit
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.financacelular.caracterizacao.TesteComBancoDoApp
import com.example.financacelular.conteiner.Conteiner
import com.example.financacelular.data.AppDatabase
import com.example.financacelular.data.BancoCorrompido
import com.example.financacelular.data.backup.RestauroBanco
import com.example.financacelular.data.preferencias.ContaDrive
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import java.io.File
import java.io.IOException

/** Fluxos de backup das Configurações, sem rede: tudo aqui acontece antes ou depois da conversa com o Drive. */
@RunWith(AndroidJUnit4::class)
class ConfiguracoesBackupTest : TesteComBancoDoApp() {
    private val conta = "a@example.com"
    private val bak get() = File(app.getDatabasePath(AppDatabase.NOME_ARQUIVO_BANCO).absolutePath + ".bak")
    private val viewModel by lazy { tela(ContaDriveViewModel::class.java, ContaDriveViewModel.Fabrica) }

    private fun outraTela() = ContaDriveViewModel(
        app, Conteiner.de(app).preferencias, AutorizacaoDeMentira(), NuvemDeMentira(), LoginDeMentira()
    )

    @Before
    fun conectar() = ContaDrive.prefs(app).edit(commit = true) { putString(ContaDrive.EMAIL, conta) }

    @After
    fun limpar() {
        bak.deleteRecursively()
        RestauroBanco.telaPrecisaReabrir = false
        ContaDrive.prefs(app).edit(commit = true) { clear() }
    }

    private fun baixado(texto: String = "") = File(app.cacheDir, "baixado.db").apply { writeText(texto) }

    @Test
    fun restauroQueFalhaReiniciaATelaEAMensagemSobrevive() = runBlocking {
        val copia = File(app.cacheDir, "copia.db")
        AppDatabase.destruirInstancia()
        app.getDatabasePath(AppDatabase.NOME_ARQUIVO_BANCO).copyTo(copia, overwrite = true)
        // .bak que não dá para apagar nem substituir
        File(bak, "ocupado").apply { parentFile?.mkdirs() }.writeText("x")

        viewModel.aplicarBackupDaNuvem(conta, copia)

        val reinicio = shadowOf(app).nextStartedActivity
        assertNotNull("a tela precisa reabrir", reinicio)
        assertTrue("se o Android recusar o reinício, a MainActivity reabre ao voltar", RestauroBanco.telaPrecisaReabrir)
        assertEquals("com.example.financacelular.MainActivity", reinicio.component?.className)
        val depois = outraTela()
        assertEquals("Falha ao restaurar o backup", depois.statusBackupMessage)
        assertTrue(depois.statusBackupErro)
        assertEquals("a mensagem aparece uma vez", "", outraTela().statusBackupMessage)
    }

    @Test
    fun bancoDanificadoAvisaComATelaJaAberta() {
        assertFalse(viewModel.deveAvisarBancoDanificado())

        BancoCorrompido.guardar(app)
        shadowOf(Looper.getMainLooper()).idle()

        assertTrue(viewModel.bancoDanificado)
        assertTrue(viewModel.deveAvisarBancoDanificado())
        assertTrue("com conta, até resolver", viewModel.deveAvisarBancoDanificado())
    }

    @Test
    fun semContaOBancoDanificadoAvisaUmaVezPorEstrago() {
        ContaDrive.prefs(app).edit(commit = true) { clear() }
        BancoCorrompido.guardar(app)

        assertTrue(outraTela().deveAvisarBancoDanificado())
        assertFalse(outraTela().deveAvisarBancoDanificado())
        BancoCorrompido.guardar(app)
        assertTrue(outraTela().deveAvisarBancoDanificado())
    }

    @Test
    fun backupInvalidoNaoReinicia() = runBlocking {
        viewModel.aplicarBackupDaNuvem(conta, baixado("lixo"))

        assertNull(shadowOf(app).nextStartedActivity)
        assertEquals("Backup da nuvem incompatível", viewModel.statusBackupMessage)
    }

    @Test
    fun erroDeArquivoViraMensagemESoltaATrava() {
        viewModel.comTrava { throw IOException("No space left on device") }

        assertTrue(viewModel.statusBackupErro)
        assertEquals("Algo deu errado. Confira o espaço livre e tente de novo", viewModel.statusBackupMessage)
        var rodou = false
        viewModel.comTrava { rodou = true }
        assertTrue("a trava soltou", rodou)
    }

    @Test
    fun cancelamentoNaoViraMensagemDeErro() {
        viewModel.comTrava { throw CancellationException("tela fechada") }

        assertEquals("", viewModel.statusBackupMessage)
    }

    @Test
    fun comOBancoDanificadoPerguntaMesmoSemLancamentos() = runBlocking {
        ContaDrive.prefs(app).edit(commit = true) { putBoolean(ContaDrive.BANCO_CORROMPIDO, true) }
        val arquivo = baixado("backup bom da conta")

        viewModel.escolherOuAplicar("", conta, arquivo)

        assertTrue("a folha explica o estrago e sugere restaurar", viewModel.escolhaBackup!!.bancoDanificado)
        assertTrue("nada foi aplicado", arquivo.exists())
        // Envio que falha (token vazio não chega à rede): a marca continua e o backup automático segue parado
        viewModel.manterDadosDoAparelho()
        // Esperar o fim: um envio largado no meio fica com ContaDrive.trava, que vale para o processo inteiro
        withTimeout(20_000) { while (!viewModel.statusBackupErro) delay(20) }
        assertTrue(ContaDrive.prefs(app).getBoolean(ContaDrive.BANCO_CORROMPIDO, false))
    }
}
