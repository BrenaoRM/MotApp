package com.example.financacelular.telas.agenda

import com.example.financacelular.data.agenda.CalendarService
import com.example.financacelular.dominio.modelo.AfazerEntity
import com.example.financacelular.dominio.modelo.CartaoEntity
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.EventoGoogleAgenda
import com.example.financacelular.dominio.modelo.FormaPagamento
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.TipoTransacao.DESPESA
import com.example.financacelular.dominio.modelo.TipoTransacao.RECEITA
import com.example.financacelular.dominio.modelo.Transacao
import com.example.financacelular.dominio.regras.descricaoPagamentoFatura
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class DiaDaAgendaTest {
    private val hoje = LocalDate.of(2026, 10, 20)
    private val cartao = CartaoEntity(id = 1, nome = "Roxo", diaFechamento = 25, diaVencimento = 5)
    private val lazer = Categoria(1, "Lazer", DESPESA)

    private fun lancamento(id: Long, centavos: Long, tipo: TipoTransacao = DESPESA, dia: LocalDate = hoje) =
        Transacao(id = id, valorCentavos = centavos, data = dia, anoMes = "2026-10", categoriaId = 1, tipo = tipo, descricao = "l$id")

    private val compraNoCartao = lancamento(1, 5_000).copy(formaPagamento = FormaPagamento.CARTAO_CREDITO, cartaoId = 1)
    private val pagamento = lancamento(2, 5_000, dia = LocalDate.of(2026, 11, 5))
        .copy(descricao = descricaoPagamentoFatura(1, "2026-10"), pagaFaturaDoCartaoId = 1)

    @Test
    fun aoTrocarOMesODiaVaiParaHojeOuParaODiaUm() {
        val dezembro = LocalDate.of(2026, 12, 9)
        assertEquals(hoje, diaAoTrocarDeMes(dezembro, YearMonth.of(2026, 10), hoje))
        assertEquals(LocalDate.of(2026, 11, 1), diaAoTrocarDeMes(dezembro, YearMonth.of(2026, 11), hoje))
        assertEquals("o dia já escolhido no mês fica", hoje.minusDays(3), diaAoTrocarDeMes(hoje.minusDays(3), YearMonth.of(2026, 10), hoje))
    }

    @Test
    fun soSomeOEventoCriadoPeloAppQueTemAfazerIgual() {
        fun evento(titulo: String, descricao: String?) = EventoGoogleAgenda(1, titulo, descricao, hoje, 0, 0)
        val doApp = CalendarService.DESCRICAO_EVENTO_APP
        val eventos = listOf(evento("Luz", doApp), evento("Luz", "outro"), evento("Água", doApp))
        assertEquals(eventos.drop(1), eventosSemCopiaDeAfazer(eventos, listOf(AfazerEntity(data = hoje, titulo = "Luz"))))
    }

    @Test
    fun faturaEmAbertoApareceNoVencimentoSemEntrarNasSomas() {
        val itens = montarItensCalendario(listOf(compraNoCartao), listOf(cartao), listOf(lazer))

        val aberta = itens.single { it.ehFaturaNaoPaga }
        assertEquals(LocalDate.of(2026, 11, 5), aberta.transacao.data)
        assertEquals("Fatura out/2026 · Roxo", aberta.titulo)
        assertEquals("Vence neste dia · Não paga", aberta.subtitulo)
        assertEquals("Lazer · Roxo", itens.last().subtitulo)
        assertEquals(50.0, itens.totalDoDia(DESPESA), 0.0)
        assertTrue(marcasDoDia(listOf(aberta), 0, false).let { it.temFaturaAberta && !it.temDespesa })
    }

    @Test
    fun faturaPagaMostraSoOPagamentoTambemForaDasSomas() {
        val itens = montarItensCalendario(listOf(pagamento, compraNoCartao, lancamento(3, 700, RECEITA)), listOf(cartao), listOf(lazer))

        assertFalse(itens.any { it.ehFaturaNaoPaga })
        assertEquals("o pagamento vai para o fim da lista", listOf(1L, 3L, 2L), itens.map { it.transacao.id })
        assertEquals("Pagamento · não soma nos totais do dia", itens.last().subtitulo)
        assertEquals(50.0 to 7.0, itens.totalDoDia(DESPESA) to itens.totalDoDia(RECEITA))
    }

    @Test
    fun oLeitorDeTelaDizQuantosItensODiaTemNaAbaAberta() {
        val itens = montarItensCalendario(listOf(lancamento(1, 100), lancamento(2, 200)), emptyList(), emptyList())
        assertEquals("2 lançamentos", marcasDoDia(itens, 1, true).quantidade(abaFinanceiro = true))
        assertEquals("1 lançamento", marcasDoDia(itens.take(1), 0, true).quantidade(abaFinanceiro = true))
        assertNull(marcasDoDia(emptyList(), 3, true).quantidade(abaFinanceiro = true))
        assertEquals("1 afazer", marcasDoDia(itens, 1, true).quantidade(abaFinanceiro = false))
        assertEquals("3 afazeres", marcasDoDia(itens, 3, false).quantidade(abaFinanceiro = false))
        assertEquals("com eventos", marcasDoDia(itens, 0, true).quantidade(abaFinanceiro = false))
        assertNull(marcasDoDia(itens, 0, false).quantidade(abaFinanceiro = false))
    }

    @Test
    fun eventoQueSeRepetePedeOutroApp() {
        val feriado = EventoGoogleAgenda(1, "Feriado", null, hoje, 0, 0, somenteLeitura = true)
        assertEquals("Calendário só de leitura", avisoSoLeitura(feriado))
        assertEquals("Edite pelo app Google Agenda", avisoSoLeitura(feriado.copy(recorrente = true)))
    }
}
