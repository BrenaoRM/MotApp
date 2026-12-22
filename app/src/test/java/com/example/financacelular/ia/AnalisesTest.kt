package com.example.financacelular.ia

import com.example.financacelular.data.Categoria
import com.example.financacelular.data.DespesaRecorrente
import com.example.financacelular.data.FormaPagamento
import com.example.financacelular.data.Orcamento
import com.example.financacelular.data.TipoTransacao
import com.example.financacelular.data.Transacao
import com.example.financacelular.ia.llm.DadosDaConversa
import com.example.financacelular.ia.llm.Fato
import com.example.financacelular.ia.llm.TipoValor
import com.example.financacelular.ia.llm.Verificador
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class AnalisesTest {
    private val categorias = listOf("Comida", "Transporte", "Compras", "Lazer", "Contas")
        .mapIndexed { i, n -> Categoria(i + 1L, n, TipoTransacao.DESPESA) } + Categoria(9, "Salário", TipoTransacao.RECEITA)
    private var id = 0L
    private fun g(reais: Long, cat: Long = 1, mes: Int = 11, dia: Int = 5, nome: String? = null, recorrente: Long? = null) =
        Transacao(
            id = ++id, valorCentavos = reais * 100, data = LocalDate.of(2026, mes, dia), categoriaId = cat,
            tipo = TipoTransacao.DESPESA, descricao = nome, recorrenteId = recorrente,
        )

    private fun renda(reais: Long) =
        Transacao(id = ++id, valorCentavos = reais * 100, data = LocalDate.of(2026, 11, 5), categoriaId = 9, tipo = TipoTransacao.RECEITA)

    private fun dados(
        t: List<Transacao>, dia: Int = 28, recorrentes: List<DespesaRecorrente> = emptyList(), orcamentos: List<Orcamento> = emptyList(),
    ) = DadosDaConversa(
        t, categorias, recorrentes, orcamentos, emptyList(), emptyList(), YearMonth.of(2026, 11), LocalDate.of(2026, 11, dia),
    )

    private fun Fato.reais() = itens.filter { it.tipo == TipoValor.REAIS }.map { it.valor }
    private fun verifica(f: Fato) {
        var vigente: String? = null
        for (frase in Verificador.frases(f.frase)) {
            val (ok, novo) = Verificador.verificarFrase(frase, listOf(f), vigente)
            assertTrue("$frase ${f.itens}", ok)
            vigente = novo
        }
    }

    @Test fun faturaAbertaImpedeCabe() {
        val noCartao = g(950).copy(formaPagamento = FormaPagamento.CARTAO_CREDITO, cartaoId = 1, anoMes = "2026-11")
        val f = Analises.possoGastar(10_000, null, dados(listOf(renda(1000), noCartao)))
        assertTrue(f.frase, "não cabe" in f.frase)
        verifica(f)
    }

    @Test fun apertaAbaixoDeDezPorCento() {
        val f = Analises.possoGastar(10_000, null, dados(listOf(renda(1000), g(850))))
        assertTrue(f.frase, "aperta" in f.frase)
        verifica(f)
    }

    @Test fun cabeEMostraOrcamento() {
        val orc = listOf(Orcamento(1, 1, "2026-11", 50_000))
        val f = Analises.possoGastar(8_000, 1, dados(listOf(renda(3000), g(100)), orcamentos = orc))
        assertTrue(f.frase, "cabe" in f.frase && "não cabe" !in f.frase)
        assertTrue(f.reais().containsAll(listOf("80", "400", "320")))
        verifica(f)
    }

    @Test fun semReceitaNaoDecide() {
        val f = Analises.possoGastar(8_000, null, dados(listOf(g(100))))
        assertTrue(f.frase, "não dá para saber" in f.frase)
        verifica(f)
    }

    @Test fun recorrenteJaLancadaNaoContaDuasVezes() {
        val r = listOf(DespesaRecorrente(id = 7, nome = "Net", valorCentavos = 30_000, categoriaId = 5, diaDoMes = 1, dataCriacao = LocalDate.of(2026, 1, 1)))
        val lancada = Analises.possoGastar(10_000, null, dados(listOf(renda(1000), g(300, recorrente = 7)), recorrentes = r))
        assertTrue(lancada.reais().toString(), "600" in lancada.reais())
        val faltando = Analises.possoGastar(10_000, null, dados(listOf(renda(1000)), recorrentes = r))
        assertTrue(faltando.reais().toString(), "600" in faltando.reais())
    }

    /** Salário fixo cadastrado hoje para começar em fevereiro não é renda deste mês. */
    @Test fun recorrenteQueSoComecaDepoisNaoEntraNaPrevisao() {
        val salario = DespesaRecorrente(
            id = 8, nome = "Salário", valorCentavos = 500_000, categoriaId = 9, diaDoMes = 5, tipo = TipoTransacao.RECEITA,
            dataCriacao = LocalDate.of(2027, 2, 5),
        )
        val f = Analises.possoGastar(10_000, null, dados(listOf(renda(1000)), recorrentes = listOf(salario)))
        assertEquals(listOf("100", "900", "1.000"), f.reais())
        verifica(f)
        // Criada no próprio mês, mesmo depois de hoje, continua valendo
        val desteMes = salario.copy(dataCriacao = LocalDate.of(2026, 11, 30))
        assertEquals(
            listOf("100", "5.900", "6.000"),
            Analises.possoGastar(10_000, null, dados(listOf(renda(1000)), recorrentes = listOf(desteMes))).reais(),
        )
    }

    /** Fecha 15, criada em 20/11: a cobrança de novembro já existe, na fatura de dezembro. */
    @Test fun assinaturaCriadaDepoisDoFechamentoNaoContaDeNovo() {
        val assinatura = DespesaRecorrente(
            id = 7, nome = "Streaming", valorCentavos = 30_000, categoriaId = 4, diaDoMes = 20, cartaoId = 1,
            dataCriacao = LocalDate.of(2026, 11, 20),
        )
        val cobranca = g(300, 4, dia = 20, recorrente = 7)
            .copy(formaPagamento = FormaPagamento.CARTAO_CREDITO, cartaoId = 1, anoMes = "2026-12")
        val f = Analises.projecaoDoMes(dados(listOf(g(140), cobranca), recorrentes = listOf(assinatura)))
        // 140 gastos + 10 no ritmo dos 2 dias que faltam
        assertEquals(listOf("150", "140", "10"), f.reais())
        verifica(f)
        // Sem cobrança com data no mês, ela segue como o que falta
        assertEquals("450", Analises.projecaoDoMes(dados(listOf(g(140)), recorrentes = listOf(assinatura))).reais().first())
    }

    @Test fun projecaoCedoNoMes() {
        val f = Analises.projecaoDoMes(dados(listOf(g(100)), dia = 6))
        assertTrue(f.frase, "cedo" in f.frase)
        verifica(f)
    }

    @Test fun projecaoSomaMediaDiaria() {
        val f = Analises.projecaoDoMes(dados(listOf(g(100)), dia = 10))
        assertTrue(f.frase, "estimativa" in f.frase.lowercase())
        assertTrue(f.reais().toString(), "300" in f.reais())
        verifica(f)
    }

    @Test fun projecaoMostraAContaEOSaldoNegativo() {
        val f = Analises.projecaoDoMes(dados(listOf(renda(150), g(100)), dia = 10))
        assertTrue(f.frase, "ritmo" in f.frase && "R\$ 200" in f.frase)
        assertTrue(f.frase, "saldo previsto é negativo" in f.frase)
        verifica(f)
    }

    @Test fun mudancaComparaMesmosDias() {
        val f = Analises.explicarMudanca(YearMonth.of(2026, 11), null, dados(listOf(g(200), g(100, mes = 10), g(900, mes = 10, dia = 30))))
        assertEquals(listOf("200", "100", "100"), f.reais().take(3))
        verifica(f)
    }

    @Test fun mudancaListaNoMaximoTres() {
        val t = (1L..5L).flatMap { listOf(g(100 * it, cat = it), g(10, cat = it, mes = 10)) }
        val f = Analises.explicarMudanca(YearMonth.of(2026, 11), null, dados(t))
        assertEquals(listOf("Contas", "Lazer", "Compras"), f.itens.mapNotNull { it.rotulo })
        verifica(f)
    }

    @Test fun mudancaDentroDaCategoriaPorNome() {
        val f = Analises.explicarMudanca(YearMonth.of(2026, 11), 3, dados(listOf(g(500, 3, nome = "Robô"), g(20, 3, mes = 10, nome = "Cabo"))))
        assertEquals(listOf("Robô"), f.itens.mapNotNull { it.rotulo })
        verifica(f)
    }

    @Test fun mesAnteriorSemGastos() {
        val f = Analises.explicarMudanca(YearMonth.of(2026, 11), null, dados(listOf(g(200))))
        assertTrue(f.frase, "outubro" in f.frase)
        assertFalse(f.frase, "a mais" in f.frase)
        verifica(f)
    }

    @Test fun resumo() {
        val orc = listOf(Orcamento(1, 1, "2026-11", 10_000))
        val f = Analises.resumoDoMes(dados(listOf(g(200), g(100, mes = 10)), orcamentos = orc))
        assertTrue(f.frase, "Comida" in f.frase)
        verifica(f)
    }

    @Test fun semGastosNaoInventaZero() {
        for (f in listOf(
            Analises.resumoDoMes(dados(emptyList())),
            Analises.explicarMudanca(YearMonth.of(2026, 11), null, dados(emptyList())),
            Analises.projecaoDoMes(dados(emptyList())),
        )) {
            assertTrue(f.frase, "Não encontrei gastos" in f.frase)
            assertTrue(f.itens.isEmpty())
        }
    }
}
