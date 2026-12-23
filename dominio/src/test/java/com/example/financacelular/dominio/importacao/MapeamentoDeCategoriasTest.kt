package com.example.financacelular.dominio.importacao

import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.TipoTransacao
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MapeamentoDeCategoriasTest {
    private val sementes = listOf(
        Categoria(1, "Alimentação", TipoTransacao.DESPESA),
        Categoria(2, "Transporte", TipoTransacao.DESPESA),
        Categoria(3, "Lazer", TipoTransacao.DESPESA),
        Categoria(4, "Contas", TipoTransacao.DESPESA),
        Categoria(5, "Outros", TipoTransacao.DESPESA),
        Categoria(6, "Salário", TipoTransacao.RECEITA),
    )

    @Test fun osNoveClassesComAsCategoriasPadrao() {
        val esperado = mapOf(
            "Alimentação" to 1L, "Transporte" to 2L, "Lazer" to 3L, "Contas e serviços" to 4L,
            "Assinaturas" to 5L, "Despesas médicas" to 5L, "Habitação" to 5L, "Outros" to 5L,
            "Vestuário" to 5L,
        )
        assertEquals(9, esperado.size)
        esperado.forEach { (classe, id) -> assertEquals(classe, id, mapearCategoria(classe, sementes)) }
        assertEquals(5L, mapearCategoria("Transferências para pessoas", sementes))
    }

    @Test fun ignoraAcentoECaixa() {
        assertEquals(1L, mapearCategoria("ALIMENTACAO", sementes))
        assertEquals(4L, mapearCategoria("contas e servicos", sementes))
    }

    @Test fun receitaNuncaCasa() {
        assertEquals(5L, mapearCategoria("Salário", sementes))
    }

    @Test fun semOutrosUsaPrimeiraDespesa() {
        val cats = listOf(Categoria(9, "Salário", TipoTransacao.RECEITA), Categoria(7, "Mercado", TipoTransacao.DESPESA), Categoria(8, "Casa", TipoTransacao.DESPESA))
        assertEquals(7L, mapearCategoria("Lazer", cats))
    }

    @Test fun semDespesasDevolveNulo() {
        assertNull(mapearCategoria("Lazer", listOf(Categoria(9, "Salário", TipoTransacao.RECEITA))))
    }
}
