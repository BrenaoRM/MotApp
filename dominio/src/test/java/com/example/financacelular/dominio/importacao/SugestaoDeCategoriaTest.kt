package com.example.financacelular.dominio.importacao

import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.TipoTransacao
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SugestaoDeCategoriaTest {
    private val a = Categoria(id = 1, nome = "A", tipo = TipoTransacao.DESPESA)
    private val b = Categoria(id = 2, nome = "B", tipo = TipoTransacao.DESPESA)
    private val c = Categoria(id = 3, nome = "C", tipo = TipoTransacao.DESPESA)
    private val todas = listOf(a, b, c)

    @Test
    fun memoriaVenceIa() {
        assertEquals(a, escolherSugestao(a, 2L, todas, null))
    }

    @Test
    fun iaPreencheQuandoNaoHaMemoria() {
        assertEquals(b, escolherSugestao(null, 2L, todas, null))
    }

    @Test
    fun naoTrocaEscolhaDaPessoa() {
        assertEquals(c, escolherSugestao(a, 2L, todas, c))
        assertEquals(c, escolherSugestao(null, 2L, todas, c))
    }

    @Test
    fun iaApontandoCategoriaInexistenteEhIgnorada() {
        assertNull(escolherSugestao(null, 99L, todas, null))
    }
}
