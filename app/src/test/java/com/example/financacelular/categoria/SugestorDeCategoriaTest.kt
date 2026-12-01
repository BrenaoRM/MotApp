package com.example.financacelular.categoria

import com.example.financacelular.data.Categoria
import com.example.financacelular.data.TipoTransacao
import com.example.financacelular.importacao.ModeloDeExtrato
import com.example.financacelular.importacao.ModeloFalso
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SugestorDeCategoriaTest {
    private val alimentacao = Categoria(1, "Alimentação", TipoTransacao.DESPESA)
    private val transporte = Categoria(2, "Transporte", TipoTransacao.DESPESA)
    private val pet = Categoria(3, "Pet", TipoTransacao.DESPESA)
    private val outros = Categoria(4, "Outros", TipoTransacao.DESPESA)
    private val todas = listOf(alimentacao, transporte, pet, outros)

    private fun sugerir(
        descricao: String,
        exemplos: List<Pair<String, Long>> = emptyList(),
        categorias: List<Categoria> = todas,
        modelo: ModeloDeExtrato? = ModeloFalso.modelo,
    ) = SugestorDeCategoria(categorias, exemplos, modelo).sugerir(descricao)

    @Test
    fun semHistoricoValeOModeloDoExtratoPeloNomeDaCategoria() {
        assertEquals(1L, sugerir("padaria"))
        assertEquals(2L, sugerir("Uber"))
    }

    @Test
    fun modeloSemCertezaNaoSugere() {
        assertNull(sugerir("xyz"))
    }

    @Test
    fun classeDoModeloSemCategoriaDaPessoaNaoVaiParaOutros() {
        // "aluguel" é Habitação no modelo e a pessoa não tem essa categoria
        assertNull(sugerir("aluguel"))
    }

    @Test
    fun semModeloSoAprendeComOHistorico() {
        assertNull(sugerir("padaria", modelo = null))
        assertEquals(3L, sugerir("padaria", listOf("padaria" to 3L), modelo = null))
    }

    @Test
    fun aUltimaCategoriaDaMesmaDescricaoVenceOModelo() {
        val exemplos = listOf("Padaria  Pão" to 4L, "padaria pao" to 3L)
        assertEquals(3L, sugerir("PADARIA PÃO", exemplos))
    }

    @Test
    fun palavraJaVistaSugereCategoriaCriadaPelaPessoa() {
        assertEquals(3L, sugerir("ração do thor", listOf("ração premium" to 3L)))
    }

    @Test
    fun palavraDoHistoricoVenceOModelo() {
        assertEquals(3L, sugerir("padaria da esquina", listOf("padaria canina" to 3L)))
    }

    @Test
    fun palavraDivididaEntreCategoriasNaoSugere() {
        // "loja": 2 vezes em Pet e 1 em Outros = 2 / 3,5 = 0,57, abaixo de 0,6
        val exemplos = listOf("loja azul" to 3L, "loja verde" to 3L, "loja cinza" to 4L)
        assertNull(sugerir("loja nova", exemplos))
        // 3 em 4 = 3 / 4,5 = 0,67
        assertEquals(3L, sugerir("loja nova", exemplos + ("loja rosa" to 3L)))
    }

    @Test
    fun palavrasCurtasEDeExtratoNaoContam() {
        val exemplos = listOf("compra no debito da ze" to 3L)
        assertNull(sugerir("compra debito ze", exemplos))
    }

    @Test
    fun categoriaApagadaSaiDaMemoria() {
        assertNull(sugerir("ração", listOf("ração" to 99L)))
    }

    @Test
    fun descricaoVaziaOuIgualAoNomeDeUmaCategoriaNaoSugere() {
        assertNull(sugerir("   "))
        assertNull(sugerir("transporte", listOf("transporte" to 4L)))
    }

    @Test
    fun semCategoriasNaoSugere() {
        assertNull(sugerir("padaria", categorias = emptyList()))
    }
}
