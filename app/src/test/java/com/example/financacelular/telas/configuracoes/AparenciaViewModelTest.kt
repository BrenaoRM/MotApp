package com.example.financacelular.telas.configuracoes

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.financacelular.conteiner.Conteiner
import com.example.financacelular.data.preferencias.PreferenciasDoApp
import com.example.financacelular.dominio.modelo.TemaPreferencia
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AparenciaViewModelTest {
    @Test
    fun oTemaTrocadoNasConfiguracoesPintaOAppNaHoraEFicaGravado() {
        val preferencias = Conteiner.de(ApplicationProvider.getApplicationContext()).preferencias
        val daActivity = AparenciaViewModel(preferencias)
        val dasConfiguracoes = AparenciaViewModel(preferencias)
        assertEquals(TemaPreferencia.SISTEMA, daActivity.tema.value)

        dasConfiguracoes.definirTema(TemaPreferencia.ESCURO)

        assertEquals(TemaPreferencia.ESCURO, daActivity.tema.value)
        val aoReabrir = AparenciaViewModel(PreferenciasDoApp(ApplicationProvider.getApplicationContext()))
        assertEquals(TemaPreferencia.ESCURO, aoReabrir.tema.value)
    }

    @Test
    fun resumoDosBancosMostraDoisEContaOResto() {
        assertEquals("Nenhum banco", resumoDosBancos(emptyList()))
        assertEquals("Inter, Itaú", resumoDosBancos(listOf("Inter", "Itaú")))
        assertEquals("Inter, Itaú +2", resumoDosBancos(listOf("Inter", "Itaú", "Caixa", "PicPay")))
    }
}
