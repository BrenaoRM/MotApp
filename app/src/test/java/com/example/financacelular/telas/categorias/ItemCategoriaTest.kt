package com.example.financacelular.telas.categorias

import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.TipoTransacao
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ItemCategoriaTest {
    private fun item(id: Long, nome: String, tipo: TipoTransacao = TipoTransacao.DESPESA, lancamentos: Int = 0, recorrencias: Int = 0) =
        ItemCategoria(Categoria(id = id, nome = nome, tipo = tipo), lancamentos, recorrencias)

    @Test
    fun oAvisoDeExclusaoDizTudoOQueUsaACategoria() {
        assertEquals("1 lançamento e 2 recorrências", item(1, "Lazer", lancamentos = 1, recorrencias = 2).usoEmTexto())
        assertEquals("3 lançamentos", item(1, "Lazer", lancamentos = 3).usoEmTexto())
        assertEquals("1 recorrência", item(1, "Lazer", recorrencias = 1).usoEmTexto())
        assertEquals("", item(1, "Lazer").usoEmTexto())
    }

    @Test
    fun soDaParaMoverParaOutraDoMesmoTipoENuncaParaAFatura() {
        val itens = listOf(item(1, "Lazer"), item(2, "Casa"), item(3, "Fatura"), item(4, "Salário", TipoTransacao.RECEITA))
        assertEquals(listOf("Casa"), itens.destinosDe(itens[0].categoria).map { it.nome })
    }

    @Test
    fun nomeRepetidoNaoDependeDeMaiusculaEAPropriaCategoriaPodeFicarComODela() {
        val nomes = listOf("Lazer", "Casa")
        assertTrue(nomeJaUsado("lazer", nomes, atual = null))
        assertTrue(nomeJaUsado("Casa", nomes, atual = "Lazer"))
        assertFalse(nomeJaUsado("LAZER", nomes, atual = "Lazer"))
        assertFalse(nomeJaUsado("", nomes, atual = null))
    }
}
