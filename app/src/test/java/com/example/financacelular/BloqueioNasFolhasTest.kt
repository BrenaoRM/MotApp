package com.example.financacelular

import android.content.Context
import android.os.Looper
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkManager
import com.example.financacelular.bloqueio.BloqueioApp
import com.example.financacelular.data.AppDatabase
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration

/**
 * As folhas são janelas próprias e só somem se a [MainActivity] avisar que o app está trancado. Se o aviso deixar de
 * ser entregue nada quebra: a folha só volta a aparecer, com valores, por cima da tela de bloqueio.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h914dp")
class BloqueioNasFolhasTest {
    @get:Rule val tela = createEmptyComposeRule()
    private val app: Context get() = ApplicationProvider.getApplicationContext()

    @Before fun preparar() {
        tela.mainClock.autoAdvance = false
        // Agendamentos aceitos e nunca executados; outro teste do mesmo processo pode ter iniciado antes
        if (!WorkManager.isInitialized()) {
            WorkManager.initialize(app, Configuration.Builder().setExecutor { }.setTaskExecutor { }.build())
        }
        app.getSharedPreferences("financacelular_prefs", Context.MODE_PRIVATE).edit()
            .putBoolean("completou_boas_vindas", true).commit()
    }

    @After fun fechar() {
        AppDatabase.destruirInstancia()
    }

    private fun existe(m: SemanticsMatcher) = tela.onAllNodes(m).fetchSemanticsNodes().isNotEmpty()

    private fun esperar(m: SemanticsMatcher, presente: Boolean = true) {
        val limite = System.currentTimeMillis() + 20_000
        while (existe(m) != presente && System.currentTimeMillis() < limite) {
            shadowOf(Looper.getMainLooper()).idle()
            tela.mainClock.advanceTimeBy(200)
            Thread.sleep(20)
        }
        assertTrue("$m presente=$presente", existe(m) == presente)
    }

    private fun tocar(m: SemanticsMatcher) {
        val alvo = m and SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick)
        esperar(alvo)
        tela.onAllNodes(alvo)[0].performSemanticsAction(SemanticsActions.OnClick)
    }

    @Test fun `folha aberta some quando o app tranca`() {
        ActivityScenario.launch(MainActivity::class.java).use {
            tocar(hasContentDescription("Configurações"))
            tocar(hasText("Exportar lançamentos"))
            esperar(hasText("Compartilhar planilha"))
            assertFalse(existe(hasText("Desbloquear")))

            BloqueioApp.definirAtivo(app, true)
            BloqueioApp.aoSair()
            ShadowSystemClock.advanceBy(Duration.ofSeconds(31))
            BloqueioApp.aoVoltar(app)

            esperar(hasText("Desbloquear"))
            esperar(hasText("Compartilhar planilha"), presente = false)
        }
    }
}
