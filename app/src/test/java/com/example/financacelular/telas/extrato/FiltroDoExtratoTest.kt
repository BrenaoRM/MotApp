package com.example.financacelular.telas.extrato

import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.FormaPagamento
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao
import com.example.financacelular.dominio.regras.Periodo
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class FiltroDoExtratoTest {
    private val hoje = LocalDate.of(2026, 11, 15)
    private val novembro = FiltroDoExtrato(Periodo.mes(YearMonth.of(2026, 11)))
    private val categorias = listOf(
        Categoria(1, "Alimentação", TipoTransacao.DESPESA),
        Categoria(2, "Lazer", TipoTransacao.DESPESA),
        Categoria(3, "Salário", TipoTransacao.RECEITA)
    )

    private fun gasto(id: Long, data: String, descricao: String? = null, categoria: Long = 1, centavos: Long = 1_000) =
        Transacao(id = id, valorCentavos = centavos, data = LocalDate.parse(data), categoriaId = categoria, tipo = TipoTransacao.DESPESA, descricao = descricao, anoMes = data.take(7))

    private fun noCartao(id: Long, data: String, fatura: String) =
        gasto(id, data).copy(formaPagamento = FormaPagamento.CARTAO_CREDITO, cartaoId = 1, anoMes = fatura)

    private fun secoes(filtro: FiltroDoExtrato = novembro, realizados: List<Transacao> = emptyList(), pendentes: List<Transacao> = emptyList()) =
        LancamentosDoExtrato(realizados, pendentes).emSecoes(filtro, categorias, hoje)

    private fun ids(dias: List<DiaDoExtrato>) = dias.map { dia -> dia.transacoes.map { it.id } }

    @Test
    fun realizadosEFaturaVemDoMaisNovoEProximosDoMaisPerto() {
        val s = secoes(
            realizados = listOf(gasto(1, "2026-11-01"), gasto(2, "2026-11-10"), gasto(3, "2026-11-01")),
            pendentes = listOf(
                noCartao(4, "2026-11-02", "2026-11"), noCartao(5, "2026-11-15", "2026-12"),
                gasto(6, "2026-11-20"), gasto(7, "2026-11-16"), noCartao(8, "2026-11-16", "2026-12")
            )
        )
        assertEquals(listOf(listOf(2L), listOf(1L, 3L)), ids(s.realizados))
        assertEquals("comprado até hoje, à espera da fatura", listOf(listOf(5L), listOf(4L)), ids(s.naFatura))
        assertEquals("cartão com data futura é próximo", listOf(listOf(7L, 8L), listOf(6L)), ids(s.proximos))
        assertEquals(3, s.realizados.quantidade())
    }

    @Test
    fun oPeriodoContaADataOuOMesDaFatura() {
        val s = secoes(
            realizados = listOf(
                gasto(1, "2026-10-31"), gasto(2, "2026-11-01"), gasto(3, "2026-11-30"), gasto(4, "2026-12-01"),
                noCartao(5, "2026-10-20", "2026-11"), noCartao(6, "2026-11-20", "2026-12"), noCartao(7, "2026-10-01", "2026-10")
            )
        )
        assertEquals(setOf(2L, 3L, 5L, 6L), ids(s.realizados).flatten().toSet())
    }

    @Test
    fun mesDaFaturaIlegivelValeSoPelaData() {
        val s = secoes(realizados = listOf(noCartao(1, "2026-11-20", "??"), noCartao(2, "2026-10-20", "??")))
        assertEquals(listOf(listOf(1L)), ids(s.realizados))
    }

    @Test
    fun tipoCategoriaEBuscaFiltramAsTresPartes() {
        val realizados = listOf(gasto(1, "2026-11-01", "Mercado"), gasto(2, "2026-11-02", "Cinema", categoria = 2), gasto(3, "2026-11-03").copy(tipo = TipoTransacao.RECEITA, categoriaId = 3))
        val pendentes = listOf(gasto(4, "2026-11-20", "mercado novo"), gasto(5, "2026-11-21", categoria = 2))
        fun ids(filtro: FiltroDoExtrato) = secoes(filtro, realizados, pendentes).let { s -> ids(s.realizados + s.proximos).flatten().toSet() }

        assertEquals(setOf(3L), ids(novembro.copy(tipo = TipoTransacao.RECEITA)))
        assertEquals(setOf(2L, 5L), ids(novembro.copy(categoriaId = 2)))
        assertEquals("pela descrição, sem diferenciar maiúscula", setOf(1L, 4L), ids(novembro.copy(busca = "MERCADO")))
        assertEquals("pelo nome da categoria", setOf(2L, 5L), ids(novembro.copy(busca = "laz")))
        assertEquals(setOf(1L, 2L, 3L, 4L, 5L), ids(novembro.copy(busca = "  ")))
    }

    @Test
    fun saldoDoDiaEGanhoMenosGastoSemSobraDeCentavo() {
        val dia = DiaDoExtrato(hoje, listOf(gasto(1, "2026-11-15", centavos = 10), gasto(2, "2026-11-15", centavos = 20), gasto(3, "2026-11-15", centavos = 30).copy(tipo = TipoTransacao.RECEITA)))
        assertEquals("0.0", dia.saldo.toString())
        assertEquals(-0.3, dia.copy(transacoes = dia.transacoes.take(2)).saldo, 0.0)
    }

    @Test
    fun rotuloDoDiaEmRelacaoAHoje() {
        assertEquals(
            listOf("Hoje", "Ontem", "Amanhã", "Seg, 02 de nov", "Sáb, 02 de jan de 2027"),
            listOf(hoje, hoje.minusDays(1), hoje.plusDays(1), LocalDate.of(2026, 11, 2), LocalDate.of(2027, 1, 2)).map { rotuloDia(it, hoje) }
        )
    }
}
