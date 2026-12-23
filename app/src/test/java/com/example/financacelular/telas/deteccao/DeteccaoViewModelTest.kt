package com.example.financacelular.telas.deteccao

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.financacelular.conteiner.Conteiner
import com.example.financacelular.data.preferencias.BancosAtivos
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeteccaoViewModelTest {
    private val app: Context = ApplicationProvider.getApplicationContext()
    private val doInicio = DeteccaoViewModel(Conteiner.de(app).preferencias)
    private val dasConfiguracoes = DeteccaoViewModel(Conteiner.de(app).preferencias)

    @Test
    fun oBancoLigadoNumaTelaValeNaOutraENoLeitorDeNotificacoes() {
        dasConfiguracoes.alternarBanco("com.itau", true)
        doInicio.alternarBanco("com.picpay", true)
        doInicio.alternarBanco("com.itau", false)

        assertEquals(setOf("com.picpay"), dasConfiguracoes.bancosAtivos.value)
        // Como o NotificacaoListener lê
        val prefs = app.getSharedPreferences("financacelular_prefs", Context.MODE_PRIVATE)
        assertEquals(setOf("com.picpay"), BancosAtivos.ativados(prefs))
    }

    @Test
    fun aDicaDispensadaNumaTelaSomeDaOutra() {
        doInicio.dispensarDica()

        assertTrue(dasConfiguracoes.dicaDispensada.value)
    }
}
