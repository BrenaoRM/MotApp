package com.example.financacelular.ia

import com.example.financacelular.data.CartaoEntity
import com.example.financacelular.data.Categoria
import com.example.financacelular.data.FormaPagamento
import com.example.financacelular.data.TipoTransacao
import com.example.financacelular.data.Transacao
import com.example.financacelular.ia.llm.DadosDaConversa
import com.example.financacelular.ia.llm.Fato
import com.example.financacelular.ia.llm.TipoValor
import com.example.financacelular.ia.llm.Verificador
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class CarteiraTest {
    private val categorias = listOf("Comida", "Transporte", "Compras", "Fatura").mapIndexed { i, n ->
        Categoria(i + 1L, n, TipoTransacao.DESPESA)
    }
    private val cartoes = listOf(CartaoEntity(1, "Inter", 25, 5), CartaoEntity(2, "Nubank", 1, 10))
    private val novembro = YearMonth.of(2026, 11)
    private var id = 0L
    private fun g(nome: String, reais: Long, mes: Int, cat: Long = 1, dia: Int = 10) = Transacao(
        id = ++id, valorCentavos = reais * 100, data = LocalDate.of(2026, mes, dia), categoriaId = cat,
        tipo = TipoTransacao.DESPESA, descricao = nome,
    )

    private fun noCartao(nome: String, reais: Long, anoMes: String, cartao: Long, n: Int = 1, de: Int = 1, grupo: String? = null) =
        g(nome, reais, 11).copy(
            formaPagamento = FormaPagamento.CARTAO_CREDITO, cartaoId = cartao, anoMes = anoMes,
            numeroParcela = n, totalParcelas = de, grupoParcelamentoId = grupo,
        )

    private fun pagamento(cartao: Long, anoMes: String) =
        g("Pagamento", 1, 11, cat = 4).copy(pagaFaturaDoCartaoId = cartao, anoMes = anoMes)

    private fun dados(t: List<Transacao>, cs: List<CartaoEntity> = cartoes) = DadosDaConversa(
        t, categorias, emptyList(), emptyList(), emptyList(), emptyList(), novembro, LocalDate.of(2026, 11, 28), cs,
    )

    private fun Fato.reais() = itens.filter { it.tipo == TipoValor.REAIS }.map { it.valor }

    private fun aprovada(r: Fato) = r.also {
        var vigente: String? = null
        for (frase in Verificador.frases(r.frase)) {
            val (ok, novo) = Verificador.verificarFrase(frase, listOf(r), vigente)
            assertTrue(r.frase, ok)
            vigente = novo
        }
    }

    private val faturas = listOf(
        noCartao("Mercado", 150, "2026-11", 1), noCartao("Jantar", 80, "2026-11", 2), pagamento(2, "2026-11"),
    )

    @Test fun faturaDeCadaCartaoComVencimentoESituacao() {
        val r = aprovada(Carteira.fatura(novembro, null, dados(faturas)))
        assertEquals(listOf("150", "80", "230"), r.reais())
        assertTrue(r.frase, "vence 5 de dezembro, em aberto" in r.frase)
        assertTrue(r.frase, "vence 10 de novembro, paga" in r.frase)
        assertTrue(r.frase, "fecha dia 25" in r.frase)
    }

    @Test fun faturaDeUmCartao() =
        assertEquals(listOf("150"), aprovada(Carteira.fatura(novembro, 1, dados(faturas))).reais())

    @Test fun faturaSemCompraESemCartao() {
        assertTrue(aprovada(Carteira.fatura(YearMonth.of(2026, 5), null, dados(faturas))).frase.startsWith("Não há compras"))
        assertTrue(Carteira.fatura(novembro, null, dados(faturas, emptyList())).frase.contains("cartão cadastrado"))
    }

    private val parceladas = listOf(
        noCartao("Tênis (1/3)", 100, "2026-10", 1, 1, 3, "a"), pagamento(1, "2026-10"),
        noCartao("Tênis (2/3)", 100, "2026-11", 1, 2, 3, "a"), noCartao("Tênis (3/3)", 100, "2026-12", 1, 3, 3, "a"),
        noCartao("iPhone 15 (1/2)", 900, "2027-01", 2, 1, 2, "b"), noCartao("iPhone 15 (2/2)", 900, "2027-02", 2, 2, 2, "b"),
        noCartao("Quitada (1/1)", 50, "2026-09", 1, 1, 2, "c"), pagamento(1, "2026-09"),
    )

    @Test fun parcelasEmAndamento() {
        val r = aprovada(Carteira.parcelas(dados(parceladas)))
        assertTrue(r.frase, "Quitada" !in r.frase && "(2/3)" !in r.frase)
        assertTrue(r.frase, "Tênis R$ 100 por mês, parcela 2 de 3, faltam R$ 200, até dezembro" in r.frase)
        assertTrue(r.frase, "iPhone 15 R$ 900 por mês, parcela 1 de 2, faltam R$ 1.800, até fevereiro de 2027" in r.frase)
        assertTrue(r.frase, r.frase.indexOf("iPhone") < r.frase.indexOf("Tênis"))
        assertTrue(r.frase, "R$ 100 neste mês" in r.frase && "R$ 2.000 a pagar" in r.frase)
    }

    @Test fun semParcelas() =
        assertEquals("Você não tem compras parceladas em andamento.", Carteira.parcelas(dados(faturas)).frase)

    // média de agosto a outubro: Comida 700, Transporte 300, Compras 100
    private val meses = (8..10).flatMap {
        listOf(g("Feira", 700, it, 1), g("Uber", 300, it, 2), g("Loja", 100, it, 3))
    }

    @Test fun divergenciasAcimaEAbaixoDaMedia() {
        val t = meses + listOf(g("Entrega", 340, 11, 1), g("Mercado", 570, 11, 1), g("Uber", 100, 11, 2), g("Loja", 120, 11, 3))
        val r = aprovada(Carteira.divergencias(novembro, null, dados(t)))
        assertTrue(r.frase, "Comida R$ 910, R$ 210 acima da média de R$ 700 (maior item: Mercado R$ 570)" in r.frase)
        assertTrue(r.frase, "Transporte R$ 100, R$ 200 abaixo da média de R$ 300" in r.frase)
        assertTrue(r.frase, "Compras" !in r.frase)
        assertTrue(r.frase, "em andamento" in r.frase)
    }

    @Test fun divergenciaPequenaFicaDeFora() {
        val t = meses + listOf(g("Feira", 730, 11, 1), g("Uber", 300, 11, 2), g("Loja", 100, 11, 3))
        assertTrue(aprovada(Carteira.divergencias(novembro, null, dados(t))).frase.contains("nenhuma categoria"))
        val uma = aprovada(Carteira.divergencias(novembro, 1, dados(t)))
        assertTrue(uma.frase, "Comida ficou dentro do normal" in uma.frase)
    }

    @Test fun divergenciaSemHistorico() {
        val r = Carteira.divergencias(novembro, null, dados(listOf(g("Feira", 730, 11, 1))))
        assertTrue(r.frase, "meses anteriores" in r.frase)
        assertTrue(r.itens.isEmpty())
    }

    @Test fun mesFechadoNaoEAvisadoComoEmAndamento() {
        val r = aprovada(Carteira.divergencias(YearMonth.of(2026, 10), null, dados(meses)))
        assertTrue(r.frase, "em andamento" !in r.frase)
    }
}
