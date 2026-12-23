package com.example.financacelular.worker

import android.app.PendingIntent
import android.content.Intent
import androidx.core.content.edit
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.ListenableWorker.Result
import com.example.financacelular.MainActivity
import com.example.financacelular.caracterizacao.TesteComBancoDoApp
import com.example.financacelular.data.backup.AcessoDrive
import com.example.financacelular.data.backup.BackupManager
import com.example.financacelular.data.preferencias.ContaDrive
import com.example.financacelular.telas.configuracoes.AutorizacaoDeMentira
import com.example.financacelular.telas.configuracoes.NuvemDeMentira
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** O backup das 2h com a conta mudando no meio: nada vai para a conta que saiu. */
@RunWith(AndroidJUnit4::class)
class EnvioDoBackupAutomaticoTest : TesteComBancoDoApp() {
    private val conta = "a@example.com"
    private val autorizacao = AutorizacaoDeMentira()
    private val nuvem = NuvemDeMentira()
    private val data get() = ContaDrive.prefs(app).getString(ContaDrive.ULTIMA_DATA_BACKUP, null)

    @Before
    fun conectar() = trocarPara(conta)

    @After
    fun limpar() = ContaDrive.prefs(app).edit(commit = true) { clear() }

    private fun trocarPara(email: String) = ContaDrive.prefs(app).edit(commit = true) { putString(ContaDrive.EMAIL, email) }

    private fun rodar(): Result = runBlocking {
        withTimeout(30_000) { workerDeBackup(app).fazerBackup(autorizacao, nuvem) }
    }.also {
        val sobras = app.cacheDir.list().orEmpty().filter { it.startsWith(BackupManager.PREFIXO_ENVIO) }
        assertEquals("a cópia do banco não fica no cache", emptyList<String>(), sobras)
    }

    @Test
    fun enviaParaAContaConectadaEGravaAData() {
        assertEquals(Result.success(), rodar())

        assertEquals(listOf("token de $conta"), nuvem.enviados)
        assertTrue(data != null)
    }

    @Test
    fun contaTrocadaDuranteAAutorizacaoNaoRecebeNada() {
        autorizacao.aoPedir = { trocarPara("b@example.com"); AcessoDrive("token de $it") }

        assertEquals(Result.success(), rodar())

        assertEquals(emptyList<String>(), nuvem.enviados)
        assertNull(data)
    }

    @Test
    fun contaTrocadaDuranteOEnvioNaoGanhaADataDaAntiga() {
        nuvem.aoEnviar = { trocarPara("b@example.com"); true }

        assertEquals(Result.success(), rodar())

        assertNull(data)
    }

    @Test
    fun semPermissaoDesisteEEnvioQueFalhaTentaDeNovo() {
        val tela = PendingIntent.getActivity(app, 0, Intent(app, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        autorizacao.aoPedir = { AcessoDrive(null, consentimento = tela.intentSender) }
        assertEquals(Result.failure(), rodar())

        autorizacao.aoPedir = { AcessoDrive("token de $it") }
        nuvem.aoEnviar = { false }
        assertEquals(Result.retry(), rodar())
        assertNull(data)
    }
}
