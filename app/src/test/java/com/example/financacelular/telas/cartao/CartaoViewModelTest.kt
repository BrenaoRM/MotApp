package com.example.financacelular.telas.cartao

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.financacelular.caracterizacao.OUTUBRO
import com.example.financacelular.caracterizacao.TesteComBancoDoApp
import com.example.financacelular.dominio.modelo.CartaoEntity
import com.example.financacelular.dominio.modelo.Transacao
import com.example.financacelular.telas.comum.falharAo
import com.example.financacelular.telas.comum.pararDeFalhar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.YearMonth
import java.util.Collections

/** Pagar fatura e salvar cartão, com o relógio da tela controlado pelo teste (o banco roda de verdade). */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class CartaoViewModelTest : TesteComBancoDoApp() {
    private val relogio = TestCoroutineScheduler()
    private val telaDoCartao by lazy { tela(CartaoViewModel::class.java, CartaoViewModel.Fabrica) }
    private val avisos = mutableListOf<String>()

    @Before
    fun usarRelogioVirtual() = Dispatchers.setMain(StandardTestDispatcher(relogio))

    /** Deixa a tela trabalhar, sem avançar o relógio virtual, até [condicao]; o banco responde em outra thread. */
    private fun correrAte(oQue: String, condicao: () -> Boolean) {
        val limite = System.nanoTime() + 10_000_000_000L
        while (true) {
            relogio.runCurrent()
            if (condicao()) return
            if (System.nanoTime() > limite) throw AssertionError("não aconteceu: $oQue. Avisos: $avisos")
            Thread.sleep(5)
        }
    }

    /** Dá tempo real para algo indevido aparecer. */
    private fun correrUmPouco() = repeat(60) {
        relogio.runCurrent()
        Thread.sleep(5)
    }

    private fun pagamentosDe(cartaoId: Long): List<Transacao> =
        runBlocking { transacoesGravadas() }.filter { it.pagaFaturaDoCartaoId == cartaoId }

    /** Tela aberta na fatura de outubro do cartão 2, com 70,00 em aberto. */
    private fun abrirNaFaturaDoCartao2() {
        val d = runBlocking { gravarDadosComuns() }
        mes.definir(OUTUBRO)
        manterColetando(telaDoCartao.fatura)
        telaDoCartao.selecionarCartao(2)
        correrAte("a fatura do cartão 2 carregar") { telaDoCartao.fatura.value?.lancamentos == listOf(d.t4CartaoFaturaAberta) }
    }

    private fun tocar(paga: Boolean) = telaDoCartao.tocarBotaoDaFatura(
        paga = paga,
        aoErro = { avisos += it },
        aoPagar = { avisos += "Fatura paga" },
        aoCancelar = { avisos += "Pagamento cancelado" }
    )

    @Test
    fun aoTrocarDeMesEDeCartaoRapidoTotalESituacaoSaoSempreDaMesmaFatura() {
        abrirNaFaturaDoCartao2()
        val novembro = OUTUBRO.plusMonths(1)
        val feira = runBlocking { transacoesGravadas().single { it.id == 4L } }
        runBlocking {
            // Cartão 1: outubro pago, novembro em aberto. Cartão 2: outubro em aberto, novembro pago
            repo.lancamentos.salvarTransacao(feira.copy(id = 0, valorCentavos = 1_200, cartaoId = 1, anoMes = "2026-11"))
            repo.lancamentos.salvarTransacao(feira.copy(id = 0, valorCentavos = 3_400, cartaoId = 2, anoMes = "2026-11"))
            assertEquals(true, repo.cartoes.pagarFaturaCartao(2, "2026-11"))
        }
        val certas = runBlocking {
            listOf(1L to OUTUBRO, 1L to novembro, 2L to OUTUBRO, 2L to novembro).associateWith { (cartao, ym) ->
                transacoesGravadas().filter { it.cartaoId == cartao && it.anoMes == ym.toString() }.sumOf { it.valorCentavos } to
                    pagamentosDe(cartao).any { it.anoMes == ym.toString() }
            }
        }
        assertEquals(listOf(true, false, false, true), certas.values.map { it.second })
        val vistas = Collections.synchronizedSet(mutableSetOf<Pair<Pair<Long?, YearMonth>, Pair<Long, Boolean>>>())
        manterColetando(telaDoCartao.fatura.onEach { f ->
            if (f != null) vistas += (f.cartaoId to f.mes) to (f.lancamentos.sumOf { it.valorCentavos } to f.paga)
        })
        manterColetando(telaDoCartao.faturaPaga)

        repeat(25) {
            for ((cartao, ym) in certas.keys) {
                // Cartão e mês mudam em seguida, sem esperar a fatura do meio carregar
                telaDoCartao.selecionarCartao(cartao)
                mes.definir(ym)
                correrAte("a fatura de $ym do cartão $cartao") { telaDoCartao.fatura.value?.let { it.cartaoId == cartao && it.mes == ym } == true }
                correrAte("a situação acompanhar") { telaDoCartao.faturaPaga.value == certas.getValue(cartao to ym).second }
            }
        }

        assertEquals(emptyList<Any>(), vistas.filter { (fatura, valores) -> certas[fatura] != valores })
    }

    // ---- 2.5 ----

    @Test
    fun pagarLogoDepoisDeTrocarDeFaturaUsaOTotalDaFaturaNova() {
        abrirNaFaturaDoCartao2()
        val feira = runBlocking { transacoesGravadas().single { it.id == 4L } }
        val compra = feira.copy(id = 0, valorCentavos = 1_200, cartaoId = 1, anoMes = "2026-11", data = LocalDate.of(2026, 11, 3))
        runBlocking { repo.lancamentos.salvarTransacao(compra) }

        telaDoCartao.selecionarCartao(1)
        mes.definir(OUTUBRO.plusMonths(1))
        telaDoCartao.pagarFatura({ avisos += "Fatura paga" })
        correrAte("o pagamento") { avisos.isNotEmpty() }

        assertEquals(listOf("2026-11" to 1_200L), pagamentosDe(1).filter { it.anoMes == "2026-11" }.map { it.anoMes to it.valorCentavos })
    }

    @Test
    fun faturaVaziaNaoEPagaNemAvisaQuePagou() {
        abrirNaFaturaDoCartao2()

        mes.definir(OUTUBRO.plusMonths(1))
        val operacao = telaDoCartao.pagarFatura({ avisos += "Fatura paga" })
        correrAte("a operação terminar") { operacao.isCompleted }

        assertEquals(emptyList<Transacao>(), pagamentosDe(2))
        assertEquals(emptyList<String>(), avisos)
    }

    @Test
    fun faturaComEstornoQueZeraOTotalNaoEPaga() = runBlocking {
        val feira = gravarDadosComuns().t4CartaoFaturaAberta
        repo.lancamentos.salvarTransacao(feira.copy(id = 0, valorCentavos = -7_000))

        assertEquals(false, repo.cartoes.pagarFaturaCartao(2, "2026-10"))
        assertEquals(emptyList<Transacao>(), pagamentosDe(2))
    }

    // ---- 2.6 ----

    @Test
    fun toqueDuploNoBotaoPagaUmaVezSo() {
        abrirNaFaturaDoCartao2()

        tocar(paga = false)
        tocar(paga = false)
        correrAte("o pagamento") { avisos.isNotEmpty() }
        correrUmPouco()

        assertEquals(listOf("Fatura paga"), avisos)
        assertEquals(1, pagamentosDe(2).size)
    }

    @Test
    fun oToqueNoPrimeiroSegundoDepoisDePagarNaoCancela() {
        abrirNaFaturaDoCartao2()
        tocar(paga = false)
        correrAte("o pagamento") { avisos.isNotEmpty() }

        relogio.advanceTimeBy(999)
        tocar(paga = true)
        correrUmPouco()
        assertEquals(listOf("Fatura paga"), avisos)
        assertEquals(1, pagamentosDe(2).size)

        relogio.advanceTimeBy(1)
        relogio.runCurrent()
        tocar(paga = true)
        correrAte("o cancelamento") { avisos.size == 2 }
        assertEquals(listOf("Fatura paga", "Pagamento cancelado"), avisos)
        assertEquals(emptyList<Transacao>(), pagamentosDe(2))
    }

    @Test
    fun oToqueComAFaturaAnteriorAindaNaTelaNaoFazNada() {
        abrirNaFaturaDoCartao2()
        val feira = runBlocking { transacoesGravadas().single { it.id == 4L } }
        runBlocking { repo.lancamentos.salvarTransacao(feira.copy(id = 0, anoMes = "2026-11", data = LocalDate.of(2026, 11, 3))) }

        mes.definir(OUTUBRO.plusMonths(1))
        tocar(paga = false)
        correrUmPouco()

        assertEquals(emptyList<String>(), avisos)
        assertEquals(emptyList<Transacao>(), pagamentosDe(2))
    }

    @Test
    fun aPausaDeUmaFaturaNaoSeguraOBotaoDeOutra() {
        abrirNaFaturaDoCartao2()
        val feira = runBlocking { transacoesGravadas().single { it.id == 4L } }
        runBlocking { repo.lancamentos.salvarTransacao(feira.copy(id = 0, anoMes = "2026-11", data = LocalDate.of(2026, 11, 3))) }
        tocar(paga = false)
        correrAte("o primeiro pagamento") { avisos.isNotEmpty() }

        mes.definir(OUTUBRO.plusMonths(1))
        correrAte("a fatura de novembro") { telaDoCartao.fatura.value?.mes == OUTUBRO.plusMonths(1) }
        tocar(paga = false)
        correrAte("o segundo pagamento") { avisos.size == 2 }

        assertEquals(listOf("Fatura paga", "Fatura paga"), avisos)
        assertEquals(setOf("2026-10", "2026-11"), pagamentosDe(2).map { it.anoMes }.toSet())
    }

    @Test
    fun erroAoPagarViraAvisoEOBotaoVoltaAFuncionar() {
        abrirNaFaturaDoCartao2()
        falharAo(app, "INSERT", "transacoes")

        tocar(paga = false)
        correrAte("o aviso de erro") { avisos.isNotEmpty() }
        assertEquals(listOf("Não foi possível pagar a fatura. Tente de novo"), avisos)

        pararDeFalhar(app)
        relogio.advanceTimeBy(1_001)
        tocar(paga = false)
        correrAte("o pagamento") { avisos.size == 2 }
        assertEquals("Fatura paga", avisos.last())
    }

    @Test
    fun erroAoCancelarOPagamentoViraAviso() {
        abrirNaFaturaDoCartao2()
        tocar(paga = false)
        correrAte("o pagamento") { avisos.isNotEmpty() }
        relogio.advanceTimeBy(1_001)
        falharAo(app, "DELETE", "transacoes")

        tocar(paga = true)
        correrAte("o aviso de erro") { avisos.size == 2 }

        assertEquals("Não foi possível cancelar o pagamento. Tente de novo", avisos.last())
        assertEquals(1, pagamentosDe(2).size)
    }

    private fun salvarCartao() = telaDoCartao.criarOuAtualizarCartao(
        cartaoId = null, nome = "Cartão novo", diaFechamento = 10, diaVencimento = 17, aoErro = { avisos += it }
    ) { avisos += "Cartão salvo" }

    @Test
    fun toqueDuploEmSalvarCartaoCriaUmSo() {
        salvarCartao()
        salvarCartao()
        correrAte("o cartão salvo") { avisos.isNotEmpty() }
        correrUmPouco()

        assertEquals(listOf("Cartão salvo"), avisos)
        assertEquals(1, runBlocking { repo.cartoes.listarTodosCartoesSync() }.size)
    }

    // ---- 2.8 ----

    @Test
    fun erroAoSalvarCartaoViraAvisoEDaParaTentarDeNovo() {
        falharAo(app, "INSERT", "cartoes")
        salvarCartao()
        correrAte("o aviso de erro") { avisos.isNotEmpty() }
        assertEquals(listOf("Não foi possível salvar. Tente de novo"), avisos)

        pararDeFalhar(app)
        salvarCartao()
        correrAte("o cartão salvo") { avisos.size == 2 }
        assertEquals("Cartão salvo", avisos.last())
    }

    @Test
    fun erroAoExcluirCartaoViraAvisoEMantemAsCompras() {
        val cartao = CartaoEntity(id = 2, nome = "Cartão 2", diaFechamento = 25, diaVencimento = 5)
        abrirNaFaturaDoCartao2()
        falharAo(app, "DELETE", "cartoes")

        telaDoCartao.excluirCartao(cartao, onSucesso = { avisos += "Cartão excluído" }, aoErro = { avisos += it })
        correrAte("o aviso de erro") { avisos.isNotEmpty() }

        assertEquals(listOf("Não foi possível excluir. Tente de novo"), avisos)
        assertEquals(1, runBlocking { transacoesGravadas() }.count { it.cartaoId == 2L })
    }
}
