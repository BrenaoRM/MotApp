package com.example.financacelular.caracterizacao

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.financacelular.dominio.modelo.Orcamento
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.regras.Periodo
import com.example.financacelular.ia.calculos.RespondedorDePerguntas
import com.example.financacelular.ui.AnaliseViewModel
import com.example.financacelular.ui.DashboardViewModel
import com.example.financacelular.ui.ExtratoViewModel
import com.example.financacelular.ui.MesGlobal
import com.example.financacelular.ui.OrcamentoViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.YearMonth

/** O que cada tela mostra hoje para os mesmos lançamentos (C1 a C6), inclusive onde elas discordam. */
@RunWith(AndroidJUnit4::class)
class TotaisDasTelasTest : TesteComBancoDoApp() {

    private fun OrcamentoViewModel.gastos() =
        itens.map { lista -> lista.filter { it.gasto != 0.0 }.associate { it.categoria.nome to it.gasto } }

    /** Limite e se ele foi herdado de um mês anterior, só da categoria Mercado. */
    private fun OrcamentoViewModel.limiteDoMercado() =
        itens.map { lista -> lista.find { it.categoria.nome == "Mercado" }?.let { it.limite to it.limiteHerdado } }

    // ---- C1: Início ----

    @Test
    fun inicioContaDebitoEFaturaPagaEDeixaDeForaFaturaAbertaEPagamento() = runBlocking {
        gravarDadosComuns()
        MesGlobal.definir(OUTUBRO)
        val inicio = tela(DashboardViewModel::class.java)

        inicio.totalReceitas.esperarPor(3_000.0)
        inicio.totalDespesas.esperarPor(170.0)
    }

    @Test
    fun inicioMostraACompraNoCartaoDentroDaCategoriaFatura() = runBlocking {
        gravarDadosComuns()
        MesGlobal.definir(OUTUBRO)
        val inicio = tela(DashboardViewModel::class.java)

        inicio.resumoDoMes.map { lista -> lista.map { Triple(it.titulo, it.tipo, it.total) } }.esperarPor(
            listOf(
                Triple("Salário", TipoTransacao.RECEITA, 3_000.0),
                Triple("Mercado", TipoTransacao.DESPESA, 100.0),
                Triple("Fatura", TipoTransacao.DESPESA, 70.0)
            )
        )
    }

    @Test
    fun serieDoInicioPoeACompraDoMesAnteriorNoDiaUm() = runBlocking {
        gravarDadosComuns()
        MesGlobal.definir(OUTUBRO)
        val inicio = tela(DashboardViewModel::class.java)

        inicio.serieDoMes.esperarPor(
            DashboardViewModel.SerieDoMes(
                entradas = List(4) { 0f } + List(27) { 3_000f },
                saidas = List(5) { 50f } + List(2) { 150f } + List(24) { 170f }
            )
        )
    }

    // ---- C2 e C2b: Análise ----

    @Test
    fun analiseDoMesTemOsMesmosTotaisDoInicio() = runBlocking {
        gravarDadosComuns()
        MesGlobal.definir(OUTUBRO)
        val analise = tela(AnaliseViewModel::class.java)

        analise.totalReceitasPeriodo.esperarPor(3_000.0)
        analise.totalDespesasPeriodo.esperarPor(170.0)
        analise.receitasPorCategoria.map { l -> l.map { it.nomeCategoria to it.total } }.esperarPor(listOf("Salário" to 3_000.0))
        analise.despesasPorCategoria.map { l -> l.map { it.nomeCategoria to it.total } }
            .esperarPor(listOf("Mercado" to 100.0, "Fatura" to 70.0))
    }

    @Test
    fun maioresDespesasDaAnaliseVemDaMaiorParaAMenor() = runBlocking {
        gravarDadosComuns()
        MesGlobal.definir(OUTUBRO)
        val analise = tela(AnaliseViewModel::class.java)

        analise.topDespesas.map { l -> l.map { Triple(it.descricao, it.nomeCategoria, it.valor) } }.esperarPor(
            listOf(
                Triple("Compra do mês", "Mercado", 100.0),
                Triple("Cinema", "Fatura", 50.0),
                Triple("Taxa do boleto", "Fatura", 20.0)
            )
        )
    }

    @Test
    fun fluxoDaAnaliseDivideOMesEmSemanasEComparaComOMesAnterior() = runBlocking {
        gravarDadosComuns()
        MesGlobal.definir(OUTUBRO)
        val analise = tela(AnaliseViewModel::class.java)

        analise.fluxo.map { f -> f?.barras?.map { Triple(it.rotulo, it.ganhos, it.gastos) } }.esperarPor(
            listOf(
                Triple("S1", 3_000.0, 150.0),
                Triple("S2", 0.0, 20.0),
                Triple("S3", 0.0, 0.0),
                Triple("S4", 0.0, 0.0),
                Triple("S5", 0.0, 0.0)
            )
        )
        val fluxo = analise.fluxo.first { it != null }!!
        assertEquals(3_000.0 to 170.0, fluxo.ganhos to fluxo.gastos)
        assertEquals(0.0 to 0.0, fluxo.ganhosAnterior to fluxo.gastosAnterior)
    }

    @Test
    fun analiseDeIntervaloLivreSegueADataENaoOMesDaFatura() = runBlocking {
        gravarDadosComuns()
        MesGlobal.definir(OUTUBRO)
        val analise = tela(AnaliseViewModel::class.java)
        analise.definirPeriodo(Periodo(LocalDate.of(2026, 9, 15), LocalDate.of(2026, 10, 6)))

        analise.totalReceitasPeriodo.esperarPor(3_000.0)
        analise.totalDespesasPeriodo.esperarPor(150.0)
        // 22 dias, de 15/09 a 06/10: compra de 20/09 no índice 5, salário no 20 e mercado no 21
        analise.serieDoPeriodo.esperarPor(
            AnaliseViewModel.SerieDoPeriodo(
                entradas = List(20) { 0f } + List(2) { 3_000f },
                saidas = List(5) { 0f } + List(16) { 50f } + listOf(150f)
            )
        )
    }

    // ---- C3: Extrato ----

    @Test
    fun extratoSeparaRealizadosDeFuturosEEscondeOPagamentoDaFatura() = runBlocking {
        val d = gravarDadosComuns()
        val extrato = tela(ExtratoViewModel::class.java)

        extrato.todasTransacoes.esperarPor(
            listOf(d.t7ComumNaCategoriaFatura, d.t2Mercado, d.t1Salario, d.t3CartaoFaturaPaga)
        )
        extrato.futurosLancamentos.esperarPor(listOf(d.t4CartaoFaturaAberta, d.t6Futura))
    }

    // ---- C4: Orçamento ----

    @Test
    fun orcamentoContaAFaturaAbertaEEscondeACategoriaFatura() = runBlocking {
        gravarDadosComuns()
        MesGlobal.definir(OUTUBRO)
        val orcamento = tela(OrcamentoViewModel::class.java)

        orcamento.gastos().esperarPor(mapOf("Mercado" to 170.0, "Lazer" to 50.0))
        orcamento.itens.map { l -> l.sumOf { it.gasto } }.esperarPor(220.0)
        // As 8 despesas padrão mais Mercado; Fatura e Salário (receita) ficam de fora
        orcamento.itens.map { l -> l.map { it.categoria.nome }.toSet() }.esperarPor(
            setOf(
                "Alimentação", "Transporte", "Lazer", "Contas", "Outros", "Despesas médicas",
                "Assinaturas", "Vestuário", "Mercado"
            )
        )
    }

    @Test
    fun limiteDoOrcamentoEHerdadoAteUmLimiteZeroDesligar() = runBlocking {
        val d = gravarDadosComuns()
        val mercado = d.t2Mercado.categoriaId
        repo.definirOrcamento(Orcamento(categoriaId = mercado, anoMes = "2026-08", valorLimiteCentavos = 50_000))
        repo.definirOrcamento(Orcamento(categoriaId = mercado, anoMes = "2026-10", valorLimiteCentavos = 0))
        MesGlobal.definir(YearMonth.of(2026, 8))
        val orcamento = tela(OrcamentoViewModel::class.java)

        orcamento.limiteDoMercado().esperarPor(500.0 to false)
        MesGlobal.definir(YearMonth.of(2026, 9))
        orcamento.limiteDoMercado().esperarPor(500.0 to true)
        MesGlobal.definir(OUTUBRO)
        orcamento.limiteDoMercado().esperarPor(null to false)
    }

    @Test
    fun orcamentoContaADespesaFuturaQueOInicioAindaNaoConta() = runBlocking {
        gravarDadosComuns()
        MesGlobal.definir(OUTUBRO)
        val inicio = tela(DashboardViewModel::class.java)
        val orcamento = tela(OrcamentoViewModel::class.java)
        // Passa por outubro antes: assim o zero do Início é calculado, não o valor inicial do fluxo
        manterColetando(inicio.totalDespesas)
        inicio.totalDespesas.esperarPor(170.0)

        MesGlobal.definir(YearMonth.of(2099, 1))

        orcamento.gastos().esperarPor(mapOf("Mercado" to 30.0))
        inicio.totalDespesas.esperarPor(0.0)
    }

    // ---- C5: Assistente contra as telas ----

    @Test
    fun assistenteNaoContaADespesaComumDaCategoriaFaturaQueOInicioConta() = runBlocking {
        gravarDadosComuns()
        MesGlobal.definir(OUTUBRO)

        val doAssistente = RespondedorDePerguntas.rendaEGasto(
            repo.listarTransacoes().first(), repo.listarCategorias().first(), OUTUBRO, LocalDate.now()
        )

        assertEquals(300_000L to 15_000L, doAssistente)
        tela(DashboardViewModel::class.java).totalDespesas.esperarPor(170.0)
    }

    // ---- C6: lançamento sem anoMes ----

    @Test
    fun lancamentoSemAnoMesContaNoInicioENaAnaliseMasSomeDoOrcamento() = runBlocking {
        val d = gravarDadosComuns()
        repo.atualizarTransacao(d.t2Mercado.copy(anoMes = null))
        MesGlobal.definir(OUTUBRO)

        tela(DashboardViewModel::class.java).totalDespesas.esperarPor(170.0)
        tela(AnaliseViewModel::class.java).totalDespesasPeriodo.esperarPor(170.0)
        // Só sobra a feira de 70,00 da fatura aberta
        tela(OrcamentoViewModel::class.java).gastos().esperarPor(mapOf("Mercado" to 70.0, "Lazer" to 50.0))
    }
}
