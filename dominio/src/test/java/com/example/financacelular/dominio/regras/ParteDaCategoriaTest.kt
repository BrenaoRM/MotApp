package com.example.financacelular.dominio.regras

import org.junit.Assert.assertEquals
import org.junit.Test

class ParteDaCategoriaTest {
    @Test
    fun fracaoSemTotalEhZero() {
        assertEquals(0f, fracaoDaCategoria(0.0, 0.0), 0f)
        assertEquals(0.25f, fracaoDaCategoria(25.0, 100.0), 0f)
    }

    /** Registra o que o app mostra hoje: R$ 57 de R$ 100 sai 56, porque 0,57 * 100 fica logo abaixo de 57 em ponto flutuante. */
    @Test
    fun percentualEhCortadoENaoArredondado() {
        assertEquals(66, percentualDaCategoria(2.0, 3.0))
        assertEquals(56, percentualDaCategoria(57.0, 100.0))
        assertEquals(100, percentualDaCategoria(80.0, 80.0))
    }
}
