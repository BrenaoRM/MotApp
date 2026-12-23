package com.example.financacelular.telas.comum

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.financacelular.dominio.formato.FormatoOculto
import com.example.financacelular.dominio.formato.LocalePtBr
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.text.NumberFormat

@RunWith(AndroidJUnit4::class)
class ValoresVisiveisTest {
    private val app: Context = ApplicationProvider.getApplicationContext()
    private val real = NumberFormat.getCurrencyInstance(LocalePtBr)

    @After
    fun mostrar() {
        if (!ValoresVisiveis.visivel) ValoresVisiveis.alternar()
    }

    @Test
    fun oOlhoFechadoContinuaFechadoAoAbrirOAppDeNovo() {
        app.getSharedPreferences("financacelular_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        ValoresVisiveis.iniciar(app)
        assertTrue(ValoresVisiveis.visivel)
        assertSame(real, ValoresVisiveis.formato(real))

        ValoresVisiveis.alternar()
        assertFalse(app.getSharedPreferences("financacelular_prefs", Context.MODE_PRIVATE).getBoolean("valores_visiveis", true))
        ValoresVisiveis.iniciar(app)

        assertFalse(ValoresVisiveis.visivel)
        assertSame(FormatoOculto, ValoresVisiveis.formato(real))
    }
}
