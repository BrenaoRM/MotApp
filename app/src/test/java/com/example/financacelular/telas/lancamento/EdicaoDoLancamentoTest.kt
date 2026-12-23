package com.example.financacelular.telas.lancamento

import com.example.financacelular.dominio.modelo.CartaoEntity
import com.example.financacelular.dominio.modelo.FormaPagamento
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class EdicaoDoLancamentoTest {
    private val cartoes = listOf(CartaoEntity(id = 1, nome = "Cartão 1", diaFechamento = 10, diaVencimento = 17))
    private val compra = Transacao(
        id = 7, valorCentavos = 5_000, data = LocalDate.of(2026, 11, 5), categoriaId = 1, tipo = TipoTransacao.DESPESA,
        descricao = "Fone", formaPagamento = FormaPagamento.CARTAO_CREDITO, cartaoId = 1, anoMes = "2026-11", identificadorExterno = "x-1"
    )

    private fun editar(original: Transacao, valor: String = "50.0", data: LocalDate = original.data) =
        lancamentoEditado(original, valor, " Fone novo ", data, categoriaId = 2, cartoes = cartoes)

    @Test
    fun soMudaOQueEstaNaFolha() {
        assertEquals(
            compra.copy(valorCentavos = 123_456, descricao = "Fone novo", categoriaId = 2),
            editar(compra, valor = "1234,56")
        )
    }

    @Test
    fun compraNoCartaoMudaDeFaturaPelaDataEAParcelaNao() {
        val depoisDoFechamento = LocalDate.of(2026, 11, 12)
        assertEquals("2026-12", editar(compra, data = depoisDoFechamento)?.anoMes)
        assertEquals("2026-11", editar(compra.copy(totalParcelas = 3), data = depoisDoFechamento)?.anoMes)
    }

    @Test
    fun valorApagadoNaoGeraLancamento() {
        assertNull(editar(compra, valor = ""))
    }
}
