package com.example.financacelular.dominio.regras

import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.FormaPagamento
import com.example.financacelular.dominio.modelo.TipoTransacao.DESPESA
import com.example.financacelular.dominio.modelo.TipoTransacao.RECEITA
import com.example.financacelular.dominio.modelo.Transacao
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class LancamentosDoPeriodoTest {
    private val outubro = YearMonth.of(2026, 10)
    private val hoje = LocalDate.of(2026, 10, 20)
    private val fatura = Categoria(id = 9, nome = "Fatura", tipo = DESPESA)

    private fun debito(id: Long, dia: LocalDate, anoMes: String? = null) =
        Transacao(id = id, valorCentavos = 1_000 * id, data = dia, anoMes = anoMes, categoriaId = 1, tipo = DESPESA)

    private fun noCartao(id: Long, dia: LocalDate, anoMes: String) =
        debito(id, dia, anoMes).copy(formaPagamento = FormaPagamento.CARTAO_CREDITO, cartaoId = 1)

    private val compraDeSetembro = noCartao(1, LocalDate.of(2026, 9, 28), "2026-10")
    private val pagamento = debito(2, LocalDate.of(2026, 10, 17), "2026-10")
        .copy(descricao = descricaoPagamentoFatura(1, "2026-10"), pagaFaturaDoCartaoId = 1)

    private fun ids(periodo: Periodo, vararg todas: Transacao) =
        lancamentosRealizados(periodo, todas.toList(), listOf(fatura), hoje).map { it.id }

    @Test
    fun noMesACompraNoCartaoContaPelaFaturaPagaENaCategoriaFatura() {
        val lista = lancamentosRealizados(Periodo.mes(outubro), listOf(compraDeSetembro, pagamento), listOf(fatura), hoje)
        assertEquals(listOf(1L to 9L), lista.map { it.id to it.categoriaId })
        assertEquals("sem o pagamento, a fatura está em aberto", emptyList<Long>(), ids(Periodo.mes(outubro), compraDeSetembro))
    }

    @Test
    fun noIntervaloLivreValeADataDaCompra() {
        val fimDeSetembro = Periodo(LocalDate.of(2026, 9, 20), LocalDate.of(2026, 10, 5))
        assertEquals(listOf(1L), ids(fimDeSetembro, compraDeSetembro, pagamento, debito(3, LocalDate.of(2026, 10, 6))))
    }

    @Test
    fun semMesGravadoValeOMesDaDataEOFuturoFicaDeFora() {
        assertEquals(
            listOf(3L, 4L),
            ids(Periodo.mes(outubro), debito(3, hoje), debito(4, LocalDate.of(2026, 10, 1)), debito(5, hoje.plusDays(1)), debito(6, LocalDate.of(2026, 9, 30)))
        )
    }

    @Test
    fun variosMesesFechadosIncluemOPrimeiroEOUltimo() {
        val tres = Periodo(LocalDate.of(2026, 8, 1), LocalDate.of(2026, 10, 31))
        assertEquals(listOf(1L, 2L), ids(tres, debito(1, LocalDate.of(2026, 8, 1)), debito(2, hoje), debito(3, LocalDate.of(2026, 7, 31))))
    }

    @Test
    fun acumuladoTerminaNoTotalELimitaAsDatasDeForaAoPeriodo() {
        val inicio = LocalDate.of(2026, 10, 1)
        val lista = listOf(
            debito(1, inicio.minusDays(3)), debito(2, inicio.plusDays(1)), debito(3, inicio.plusDays(40)),
            debito(9, inicio).copy(tipo = RECEITA)
        )
        assertEquals(listOf(10f, 30f, 30f, 60f), acumuladoPorDia(lista, DESPESA, inicio, 4))
        assertEquals(listOf(90f, 90f, 90f, 90f), acumuladoPorDia(lista, RECEITA, inicio, 4))
    }
}
