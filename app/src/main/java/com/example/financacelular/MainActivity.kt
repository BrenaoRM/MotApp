package com.example.financacelular

import android.content.ComponentName
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.util.Log
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.core.app.NotificationManagerCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.financacelular.bloqueio.BloqueioApp
import com.example.financacelular.bloqueio.TelaBloqueada
import com.example.financacelular.conteiner.Conteiner
import com.example.financacelular.conteiner.PreenchimentoPendente
import com.example.financacelular.data.backup.BackupManager
import com.example.financacelular.data.backup.RestauroBanco
import com.example.financacelular.design.componentes.LocalAppBloqueado
import com.example.financacelular.design.tema.FinanceAPPTheme
import com.example.financacelular.design.tema.ProvideResponsiveDensity
import com.example.financacelular.deteccao.NotificacaoListener
import com.example.financacelular.deteccao.paraDetectada
import com.example.financacelular.dominio.modelo.TemaPreferencia
import com.example.financacelular.navegacao.AppNavigation
import com.example.financacelular.telas.comum.ValoresVisiveis
import com.example.financacelular.telas.configuracoes.AparenciaViewModel
import com.example.financacelular.worker.AutoBackupWorker
import com.example.financacelular.worker.LembreteFaturaWorker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.YearMonth
import java.util.Calendar
import java.util.concurrent.TimeUnit

class MainActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Restauro de backup pendente: o Room abre (ou o banco anterior volta) em I/O antes de qualquer tela usar
        // o banco. Sem restauro pendente (caso comum) já nasce pronto e nada muda; com ele, a tela fica vazia até terminar
        val bancoPronto = mutableStateOf(!RestauroBanco.temPendente(applicationContext))

        enableEdgeToEdge()

        ValoresVisiveis.iniciar(this)
        BloqueioApp.aoCriar(this)
        BloqueioApp.protegerTela(this)

        // Aberto pelo aviso de transação detectada (só na criação, para não repetir ao girar a tela)
        if (savedInstanceState == null) intent.paraDetectada()?.let(PreenchimentoPendente::definir)
        // Tela criada do zero já usa o banco restaurado (ao girar, os ViewModels antigos continuam)
        if (savedInstanceState == null) RestauroBanco.telaPrecisaReabrir = false

        // Se o sistema deixou o leitor de notificações desligado, religa ao abrir o app
        if (NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)) {
            NotificationListenerService.requestRebind(ComponentName(this, NotificacaoListener::class.java))
        }

        // Agendar verificação diária de fatura
        val workRequest = PeriodicWorkRequestBuilder<LembreteFaturaWorker>(1, TimeUnit.DAYS).build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "LembreteFatura",
            ExistingPeriodicWorkPolicy.KEEP,
            workRequest
        )

        // Agendar backup automático diário para o Google Drive, sempre às 2h da manhã
        val backupRequest = PeriodicWorkRequestBuilder<AutoBackupWorker>(1, TimeUnit.DAYS)
            .setInitialDelay(calcularDelayAte2h(), TimeUnit.MILLISECONDS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "AutoBackupGoogleDrive",
            ExistingPeriodicWorkPolicy.UPDATE,
            backupRequest
        )
        // Garante que as assinaturas tenham cobranças geradas até 12 meses à frente
        lifecycleScope.launch(Dispatchers.IO) {
            RestauroBanco.concluirPendente(applicationContext)
            bancoPronto.value = true
            BackupManager.limparTemporariosEsquecidos(applicationContext)
            try {
                Conteiner.de(this@MainActivity).dados.recorrentes.gerarRecorrentesPendentes()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Roda em toda abertura: sem isto, uma falha aqui impediria a pessoa de ver os próprios dados
                Log.e("MainActivity", "Falha ao gerar as cobranças recorrentes", e)
            }
        }

        setContent {
            if (!bancoPronto.value) return@setContent
            val aparencia: AparenciaViewModel = viewModel(factory = AparenciaViewModel.Fabrica)
            val tema by aparencia.tema.collectAsStateWithLifecycle()
            val temaEscuroSistema = isSystemInDarkTheme()
            val temaEscuro = when (tema) {
                TemaPreferencia.CLARO -> false
                TemaPreferencia.ESCURO -> true
                TemaPreferencia.SISTEMA -> temaEscuroSistema
            }

            // Barras do sistema acompanham o tema escolhido no app (não só o do sistema)
            DisposableEffect(temaEscuro) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(
                        Color.TRANSPARENT,
                        Color.TRANSPARENT,
                        detectDarkMode = { temaEscuro }
                    ),
                    navigationBarStyle = SystemBarStyle.auto(
                        Color.argb(0xe6, 0xFF, 0xFF, 0xFF),
                        Color.argb(0x80, 0x1b, 0x1b, 0x1b),
                        detectDarkMode = { temaEscuro }
                    )
                )
                onDispose { }
            }

            FinanceAPPTheme(darkTheme = temaEscuro) {
                ProvideResponsiveDensity {
                    CompositionLocalProvider(LocalAppBloqueado provides BloqueioApp.bloqueado) {
                        AppNavigation()
                    }
                    if (BloqueioApp.bloqueado) TelaBloqueada(this@MainActivity)
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (RestauroBanco.telaPrecisaReabrir) {
            RestauroBanco.telaPrecisaReabrir = false
            startActivity(Intent.makeRestartActivityTask(componentName))
        }
        BloqueioApp.aoVoltar(this)
        Conteiner.de(this).mes.aoVoltar(YearMonth.now())
    }

    override fun onResume() {
        super.onResume()
        BloqueioApp.aoRetomar(this)
    }

    override fun onStop() {
        super.onStop()
        BloqueioApp.aoSair()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.paraDetectada()?.let(PreenchimentoPendente::definir)
    }

    private fun calcularDelayAte2h(): Long {
        val agora = Calendar.getInstance()
        val proximaExecucao = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 2)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (before(agora)) {
                add(Calendar.DAY_OF_YEAR, 1) // já passou das 2h hoje, agenda pra amanhã
            }
        }
        return proximaExecucao.timeInMillis - agora.timeInMillis
    }
}
