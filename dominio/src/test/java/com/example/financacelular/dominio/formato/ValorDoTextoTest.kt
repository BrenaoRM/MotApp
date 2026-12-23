package com.example.financacelular.dominio.formato

import org.junit.Assert.assertEquals
import org.junit.Test

class ValorDoTextoTest {
    @Test
    fun leOTextoDoCampoDeDinheiro() {
        val esperado = mapOf("1234,56" to 1234.56, "1234.56" to 1234.56, "150" to 150.0, "0,05" to 0.05, "" to 0.0, " " to 0.0, "abc" to 0.0)
        assertEquals(esperado, esperado.mapValues { (texto, _) -> valorDoTexto(texto) })
    }
}
