package com.example.financacelular.design.componentes

import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A folha é uma janela própria: com o app trancado, ela não pode ficar por cima da tela de bloqueio. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FolhaBloqueadaTest {
    @get:Rule val tela = createComposeRule()

    @Test fun `folha some enquanto o app esta trancado e volta depois`() {
        var trancado by mutableStateOf(false)
        tela.setContent {
            CompositionLocalProvider(LocalAppBloqueado provides trancado) {
                FolhaApp(onDismiss = {}) { Text("saldo") }
            }
        }
        tela.onNodeWithText("saldo").assertIsDisplayed()
        trancado = true
        tela.waitForIdle()
        tela.onNodeWithText("saldo").assertDoesNotExist()
        trancado = false
        tela.waitForIdle()
        tela.onNodeWithText("saldo").assertIsDisplayed()
    }
}
