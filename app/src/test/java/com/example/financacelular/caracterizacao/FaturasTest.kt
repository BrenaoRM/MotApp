package com.example.financacelular.caracterizacao

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.financacelular.dominio.modelo.CartaoEntity
import com.example.financacelular.dominio.modelo.FormaPagamento
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao
import com.example.financacelular.dominio.regras.FaturaAVencer
import com.example.financacelular.dominio.regras.dataDoPagamentoDeFatura
import com.example.financacelular.dominio.regras.descricaoPagamentoFatura
import com.example.financacelular.dominio.regras.faturasProximasDoVencimento
import com.example.financacelular.telas.cartao.CartaoViewModel
import com.example.financacelular.telas.inicio.DashboardViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/** C7 e C12b: pagar, cancelar e excluir cartão pela tela, com o efeito no Início. */
@RunWith(AndroidJUnit4::class)
class FaturasTest : TesteComBancoDoApp() {

    /** Chama uma ação da tela que avisa quando terminou. */
    private suspend fun concluir(acao: (() -> Unit) -> Unit) {
        val feito = CompletableDeferred<Unit>()
        acao { feito.complete(Unit) }
        withTimeout(20_000) { feito.await() }
    }

    private fun DashboardViewModel.totalDaCategoriaFatura() =
        resumoDoMes.map { l -> l.find { it.titulo == "Fatura" }?.total }

    @Test
    fun pagarAFaturaDuasVezesGravaUmPagamentoSoECancelarDesfaz() = runBlocking {
        val d = gravarDadosComuns()
        mes.definir(OUTUBRO)
        val inicio = tela(DashboardViewModel::class.java, DashboardViewModel.Fabrica)
        val telaDoCartao = tela(CartaoViewModel::class.java, CartaoViewModel.Fabrica)
        manterColetando(inicio.totalDespesas)
        manterColetando(inicio.resumoDoMes)
        manterColetando(telaDoCartao.fatura)
        inicio.totalDespesas.esperarPor(170.0)
        telaDoCartao.selecionarCartao(2)
        telaDoCartao.fatura.map { it?.lancamentos }.esperarPor(listOf(d.t4CartaoFaturaAberta))
        telaDoCartao.faturaPaga.esperarPor(false)

        concluir { telaDoCartao.pagarFatura(it) }
        concluir { telaDoCartao.pagarFatura(it) }

        val pagamento = transacoesGravadas().single { it.pagaFaturaDoCartaoId == 2L }
        assertEquals(
            Transacao(
                id = 8, valorCentavos = 7_000, data = LocalDate.of(2026, 11, 5), anoMes = "2026-10",
                categoriaId = d.t5PagamentoDaFatura.categoriaId, tipo = TipoTransacao.DESPESA,
                descricao = "Pagamento de Fatura - 2026-10 - 2",
                formaPagamento = FormaPagamento.DINHEIRO, cartaoId = null, pagaFaturaDoCartaoId = 2
            ),
            pagamento
        )
        telaDoCartao.faturaPaga.esperarPor(true)
        inicio.totalDespesas.esperarPor(240.0)
        inicio.totalDaCategoriaFatura().esperarPor(140.0)

        concluir { telaDoCartao.cancelarPagamentoFatura(it) }

        // Voltam exatamente os dados de antes, com o pagamento do outro cartão no lugar
        assertEquals(d.transacoes, transacoesGravadas())
        telaDoCartao.faturaPaga.esperarPor(false)
        inicio.totalDespesas.esperarPor(170.0)
        inicio.totalDaCategoriaFatura().esperarPor(70.0)
    }

    @Test
    fun excluirOCartaoApagaAsComprasDeleEMantemOPagamentoDaFatura() = runBlocking {
        val d = gravarDadosComuns()
        mes.definir(OUTUBRO)
        val inicio = tela(DashboardViewModel::class.java, DashboardViewModel.Fabrica)
        manterColetando(inicio.totalDespesas)
        inicio.totalDespesas.esperarPor(170.0)

        concluir { tela(CartaoViewModel::class.java, CartaoViewModel.Fabrica).excluirCartao(d.cartao1, it) }

        assertEquals(d.transacoes - d.t3CartaoFaturaPaga, transacoesGravadas())
        assertEquals(listOf(d.cartao2), repo.cartoes.listarTodosCartoesSync())
        inicio.totalDespesas.esperarPor(120.0)
    }
}

/** C8 e C9: as datas de pagamento e de aviso de vencimento, sem banco. */
class DatasDaFaturaTest {
    private val cartao1 = CartaoEntity(id = 1, nome = "Cartão 1", diaFechamento = 10, diaVencimento = 17)
    private val cartao2 = CartaoEntity(id = 2, nome = "Cartão 2", diaFechamento = 25, diaVencimento = 5)

    @Test
    fun pagamentoNoMesDaFaturaOuDoVencimentoFicaNoDiaEmQueFoiPago() {
        val noMesDaFatura = LocalDate.of(2026, 10, 28)
        val noMesDoVencimento = LocalDate.of(2026, 11, 20)
        assertEquals(noMesDaFatura, dataDoPagamentoDeFatura(cartao2, "2026-10", noMesDaFatura))
        assertEquals(noMesDoVencimento, dataDoPagamentoDeFatura(cartao2, "2026-10", noMesDoVencimento))
    }

    @Test
    fun pagamentoForaDoMesFicaNoVencimentoDaFatura() {
        assertEquals(LocalDate.of(2026, 11, 5), dataDoPagamentoDeFatura(cartao2, "2026-10", LocalDate.of(2026, 12, 10)))
    }

    @Test
    fun pagamentoSemCartaoConhecidoFicaNoDiaEmQueFoiPago() {
        val hoje = LocalDate.of(2026, 12, 10)
        assertEquals(hoje, dataDoPagamentoDeFatura(null, "2026-10", hoje))
    }

    private val compraDeNovembro = Transacao(
        id = 1, valorCentavos = 5_000, data = LocalDate.of(2026, 11, 3), anoMes = "2026-11", categoriaId = 1,
        tipo = TipoTransacao.DESPESA, formaPagamento = FormaPagamento.CARTAO_CREDITO, cartaoId = 1
    )

    private fun avisosEm(dia: Int, transacoes: List<Transacao> = listOf(compraDeNovembro)) =
        faturasProximasDoVencimento(listOf(cartao1), transacoes, LocalDate.of(2026, 11, dia))

    @Test
    fun avisoDeVencimentoApareceDeDoisDiasAntesAteODiaDoVencimento() {
        val aviso = listOf(FaturaAVencer(cartao1, "2026-11", LocalDate.of(2026, 11, 17), 50.0))
        assertEquals(emptyList<FaturaAVencer>(), avisosEm(14))
        assertEquals(aviso, avisosEm(15))
        assertEquals(aviso, avisosEm(17))
        assertEquals(emptyList<FaturaAVencer>(), avisosEm(18))
    }

    @Test
    fun faturaPagaNaoGeraAvisoDeVencimento() {
        val pagamento = Transacao(
            id = 2, valorCentavos = 5_000, data = LocalDate.of(2026, 11, 12), anoMes = "2026-11", categoriaId = 1,
            tipo = TipoTransacao.DESPESA, descricao = descricaoPagamentoFatura(1, "2026-11"),
            formaPagamento = FormaPagamento.DINHEIRO, pagaFaturaDoCartaoId = 1
        )
        for (dia in listOf(14, 15, 17, 18)) {
            assertEquals("dia $dia", emptyList<FaturaAVencer>(), avisosEm(dia, listOf(compraDeNovembro, pagamento)))
        }
    }
}
