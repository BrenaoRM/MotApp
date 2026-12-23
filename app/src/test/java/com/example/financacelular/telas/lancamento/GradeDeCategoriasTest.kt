package com.example.financacelular.telas.lancamento

import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.TipoTransacao
import org.junit.Assert.assertEquals
import org.junit.Test

class GradeDeCategoriasTest {
    private val categorias = listOf("Água", "Bar", "Casa", "Dentista", "Escola", "Fatura", "Gás", "Hotel", "Internet")
        .mapIndexed { i, nome -> Categoria(id = i + 1L, nome = nome, tipo = TipoTransacao.DESPESA) }

    private fun grade(uso: Map<Long, Int> = emptyMap(), escolhida: Categoria? = null, ranking: List<Long> = emptyList()) =
        categoriasDaGrade(categorias, uso, escolhida, ranking).joinToString(" ") { it.nome }

    @Test
    fun asMaisUsadasVemPrimeiroEOEmpateSegueONome() {
        assertEquals("Hotel Casa Bar Dentista Escola Gás Internet", grade(uso = mapOf(8L to 5, 3L to 2)))
    }

    @Test
    fun aFaturaNaoEntraNemSendoAMaisUsada() {
        assertEquals("Bar Casa Dentista Escola Gás Hotel Internet", grade(uso = mapOf(6L to 99)))
    }

    @Test
    fun aSugeridaPelaIaPassaNaFrenteDasMaisUsadas() {
        assertEquals("Internet Hotel Bar Casa Dentista Escola Gás", grade(uso = mapOf(8L to 5), ranking = listOf(9L)))
    }

    @Test
    fun aEscolhidaForaDasPrimeirasEntraNoUltimoLugar() {
        assertEquals("Bar Casa Dentista Escola Gás Hotel Água", grade(escolhida = categorias[0]))
        assertEquals("Bar Casa Dentista Escola Gás Hotel Internet", grade(escolhida = categorias[8]))
    }

    @Test
    fun aEscolhidaDeOutroTipoNaoEntra() {
        assertEquals(grade(), grade(escolhida = Categoria(id = 50, nome = "Salário", tipo = TipoTransacao.RECEITA)))
    }
}
