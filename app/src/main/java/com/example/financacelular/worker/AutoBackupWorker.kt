package com.example.financacelular.worker

import android.Manifest
import android.accounts.Account
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.financacelular.MainActivity
import com.example.financacelular.data.AppDatabase
import com.example.financacelular.data.BancoCorrompido
import com.example.financacelular.data.backup.BackupManager
import com.example.financacelular.data.backup.GoogleDriveService
import com.example.financacelular.data.backup.RestauroBanco
import com.example.financacelular.data.preferencias.ContaDrive
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val ESCOPO_DRIVE = "https://www.googleapis.com/auth/drive.file"
private const val CANAL_BACKUP = "backup_pausado"
private const val ID_BACKUP_PAUSADO = 901

class AutoBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        var copia: File? = null
        try {
            // Se um restauro de backup ficou pendente, o Room precisa abrir (ou reverter) antes de qualquer cópia
            RestauroBanco.concluirPendente(applicationContext)
            val prefs = ContaDrive.prefs(applicationContext)
            val email = prefs.getString(ContaDrive.EMAIL, "") ?: ""
            if (email.isBlank()) {
                return@withContext Result.success()
            }
            if (!BancoCorrompido.marcado(applicationContext) &&
                !applicationContext.getDatabasePath(AppDatabase.NOME_ARQUIVO_BANCO).exists()
            ) {
                return@withContext Result.success() // nada para guardar ainda
            }
            // A cópia vem antes da autorização: banco e conta são lidos juntos, com a trava dos fluxos de conta
            val ficheiroBackup = when (val envio = BackupManager.prepararEnvio(applicationContext, email)) {
                is BackupManager.Envio.Pronto -> envio.copia
                BackupManager.Envio.BancoCorrompido -> {
                    avisarBackupPausado()
                    return@withContext Result.success()
                }
                BackupManager.Envio.ContaMudou -> return@withContext Result.success()
                // Não deu para gerar uma cópia íntegra agora (WAL ocupado, cópia inválida): tenta mais tarde
                BackupManager.Envio.Falhou -> return@withContext tentarDeNovo()
            }
            copia = ficheiroBackup
            val resultado = autorizarDrive(applicationContext, email)
            // Consentimento revogado ou token vazio: retry não resolve, tenta de novo só no próximo período
            if (resultado.hasResolution()) {
                return@withContext Result.failure()
            }
            val token = resultado.accessToken
            if (token.isNullOrBlank()) {
                return@withContext Result.failure()
            }
            // Conta trocada ou desconectada enquanto o token era pedido: não envia mais nada para a de antes
            if (prefs.getString(ContaDrive.EMAIL, "") != email) {
                return@withContext Result.success()
            }
            if (!GoogleDriveService.uploadBackup(token, ficheiroBackup)) return@withContext tentarDeNovo()

            // Só atualiza a data se a conta continua a mesma (pode ter sido desconectada ou trocada no meio)
            if (prefs.getString(ContaDrive.EMAIL, "") == email) {
                prefs.edit().putString(ContaDrive.ULTIMA_DATA_BACKUP, ContaDrive.agoraFormatado()).apply()
            }
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("AutoBackupWorker", "Falha no backup automático", e)
            tentarDeNovo()
        } finally {
            copia?.delete()
        }
    }

    private fun podeNotificar(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val concedida = ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!concedida) return false
        }
        return NotificationManagerCompat.from(applicationContext).areNotificationsEnabled()
    }

    // A permissão é verificada em podeNotificar(); o lint não consegue enxergar isso.
    @SuppressLint("MissingPermission")
    private fun avisarBackupPausado() {
        if (!podeNotificar()) return

        val notificationManager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.createNotificationChannel(
            NotificationChannel(CANAL_BACKUP, "Backup automático", NotificationManager.IMPORTANCE_HIGH)
        )

        // Ao tocar na notificação, abre o app
        val intentAbrirApp = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            0,
            intentAbrirApp,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val texto = "O arquivo de dados deste celular foi danificado. Abra Configurações para restaurar o backup."
        val notificacao = NotificationCompat.Builder(applicationContext, CANAL_BACKUP)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("Backup automático pausado")
            .setContentText(texto)
            .setStyle(NotificationCompat.BigTextStyle().bigText(texto))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            // O worker roda todo dia: enquanto o aviso está na barra, não toca de novo
            .setOnlyAlertOnce(true)
            .build()
        // Id fixo: um aviso só, por mais vezes que o worker rode
        notificationManager.notify(ID_BACKUP_PAUSADO, notificacao)
    }

    // Falha transitória: no máximo 3 tentativas por execução; depois espera o próximo período
    private fun tentarDeNovo(): Result = if (runAttemptCount < 3) Result.retry() else Result.failure()

    private suspend fun autorizarDrive(context: Context, email: String): AuthorizationResult {
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(ESCOPO_DRIVE)))
            .setAccount(Account(email, "com.google"))
            .build()
        return suspendCancellableCoroutine { continuacao ->
            Identity.getAuthorizationClient(context)
                .authorize(request)
                .addOnSuccessListener { continuacao.resume(it) }
                .addOnFailureListener { continuacao.resumeWithException(it) }
        }
    }
}
