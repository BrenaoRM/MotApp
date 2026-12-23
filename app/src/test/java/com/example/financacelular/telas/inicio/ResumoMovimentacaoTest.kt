package com.example.financacelular.telas.inicio

import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.TipoTransacao.DESPESA
import com.example.financacelular.dominio.modelo.TipoTransacao.RECEITA
import com.example.financacelular.dominio.modelo.Transacao
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class ResumoMovimentacaoTest {
    private fun lancamento(id: Long, centavos: Long, categoria: Long, tipo: TipoTransacao) =
        Transacao(id = id, valorCentavos = centavos, data = LocalDate.of(2026, 10, 1), categoriaId = categoria, tipo = tipo)

    private val resumos = resumirPorCategoria(
        listOf(lancamento(1, 100, 1, DESPESA), lancamento(2, 500, 2, DESPESA), lancamento(3, 300, 1, DESPESA), lancamento(4, 900, 1, RECEITA)),
        listOf(Categoria(1, "Outros", DESPESA), Categoria(2, "Lazer", DESPESA))
    )

    @Test
    fun aMesmaCategoriaComGastoEGanhoViraDuasLinhas() {
        assertEquals(listOf("1-RECEITA" to 9.0, "2-DESPESA" to 5.0, "1-DESPESA" to 4.0), resumos.map { it.chave to it.total })
        assertEquals(listOf(1L, 3L), resumos.last().transacoes.map { it.id })
    }

    @Test
    fun lancamentoSemCategoriaConhecidaContinuaAparecendo() {
        assertEquals(listOf("Sem categoria"), resumirPorCategoria(listOf(lancamento(1, 100, 7, DESPESA)), emptyList()).map { it.titulo })
    }

    @Test
    fun cadaAbaMostraSoOSeuTipoDaMaiorParaAMenor() {
        assertEquals(listOf("Lazer", "Outros"), resumos.reversed().doTipo(DESPESA).map { it.titulo })
        assertEquals(listOf("Outros"), resumos.doTipo(RECEITA).map { it.titulo })
    }
}
