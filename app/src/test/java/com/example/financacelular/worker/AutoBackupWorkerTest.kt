package com.example.financacelular.worker

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.core.content.edit
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.Data
import androidx.work.ForegroundUpdater
import androidx.work.ListenableWorker
import androidx.work.ProgressUpdater
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.impl.utils.taskexecutor.WorkManagerTaskExecutor
import com.example.financacelular.caracterizacao.TesteComBancoDoApp
import com.example.financacelular.data.AppDatabase
import com.example.financacelular.data.FinancaRepository
import com.example.financacelular.data.preferencias.ContaDrive
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import java.util.UUID
import java.util.concurrent.Executors

/** Sem rede: com o banco danificado o worker para antes de pedir autorização ao Google. */
@RunWith(AndroidJUnit4::class)
class AutoBackupWorkerTest : TesteComBancoDoApp() {
    private val notificacoes get() = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    @Before
    fun preparar() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        ContaDrive.prefs(app).edit(commit = true) { putString(ContaDrive.EMAIL, "a@example.com") }
        FinancaRepository.destruirInstancia()
        AppDatabase.destruirInstancia()
        app.getDatabasePath(AppDatabase.NOME_ARQUIVO_BANCO).writeText("danificado ".repeat(400))
    }

    @After
    fun limpar() {
        ContaDrive.prefs(app).edit(commit = true) { clear() }
        notificacoes.cancelAll()
    }

    private fun rodar(): ListenableWorker.Result = runBlocking {
        val executor = Executors.newSingleThreadExecutor()
        val parametros = WorkerParameters(
            UUID.randomUUID(), Data.EMPTY, emptyList(), WorkerParameters.RuntimeExtras(), 0, 0, executor,
            WorkManagerTaskExecutor(executor), WorkerFactory.getDefaultWorkerFactory(),
            ProgressUpdater { _, _, _ -> error("sem progresso") }, ForegroundUpdater { _, _, _ -> error("sem primeiro plano") }
        )
        withTimeout(30_000) { AutoBackupWorker(app, parametros).doWork() }
    }

    @Test
    fun bancoDanificadoNaoEnviaEAvisaUmaVez() {
        assertEquals(ListenableWorker.Result.success(), rodar())
        assertEquals(ListenableWorker.Result.success(), rodar())

        val aviso = notificacoes.activeNotifications.single().notification
        assertEquals("Backup automático pausado", aviso.extras.getString(Notification.EXTRA_TITLE))
        assertEquals(
            "O arquivo de dados deste celular foi danificado. Abra Configurações para restaurar o backup.",
            aviso.extras.getString(Notification.EXTRA_TEXT)
        )
        assertEquals(
            "com.example.financacelular.MainActivity",
            shadowOf(aviso.contentIntent).savedIntent.component?.className
        )
        assertNotNull(notificacoes.getNotificationChannel(aviso.channelId))
    }

    @Test
    fun semPermissaoDeNotificacaoNaoAvisaENaoFalha() {
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)

        assertEquals(ListenableWorker.Result.success(), rodar())

        assertEquals(0, notificacoes.activeNotifications.size)
    }
}
