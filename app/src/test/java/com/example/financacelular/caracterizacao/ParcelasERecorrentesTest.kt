package com.example.financacelular.caracterizacao

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.financacelular.dominio.modelo.CartaoEntity
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.DespesaRecorrente
import com.example.financacelular.dominio.modelo.FormaPagamento
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao
import com.example.financacelular.telas.lancamento.NovaTransacaoViewModel
import com.example.financacelular.telas.recorrentes.RecorrenteViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.YearMonth

/** C10, C11 e C12a: o que a tela Novo lançamento grava em parcelas e recorrentes, e o que a exclusão apaga. */
@RunWith(AndroidJUnit4::class)
class ParcelasERecorrentesTest : TesteComBancoDoApp() {
    private val cartao1 = CartaoEntity(id = 1, nome = "Cartão 1", diaFechamento = 10, diaVencimento = 17)

    /** Preenche a tela e salva; o erro que a tela mostraria vira falha do teste. */
    private suspend fun salvarPelaTela(descricao: String, data: LocalDate, preencher: NovaTransacaoViewModel.() -> Unit): Categoria {
        val lazer = repo.categorias.listarCategorias().first().single { it.nome == "Lazer" }
        val nova = tela(NovaTransacaoViewModel::class.java, NovaTransacaoViewModel.Fabrica)
        nova.onValorChange("100,00")
        nova.onDescricaoChange(descricao)
        nova.onDataChange(data)
        nova.onCategoriaChange(lazer)
        nova.preencher()
        val salvo = CompletableDeferred<Unit>()
        nova.salvar("", aoErro = { salvo.completeExceptionally(AssertionError(it)) }) { salvo.complete(Unit) }
        withTimeout(20_000) { salvo.await() }
        return lazer
    }

    private fun NovaTransacaoViewModel.parcelarEm3x(cartaoId: Long) {
        onFormaPagamentoChange(FormaPagamento.CARTAO_CREDITO)
        onCartaoSelecionado(cartaoId)
        onParceladoChange(true)
        onNumeroParcelasChange("3")
    }

    private fun List<Transacao>.datas() = map { it.data.toString() }
    private fun List<Transacao>.faturas() = map { it.anoMes }

    // ---- C10: parcelas ----

    @Test
    fun compraParceladaNoDiaDoFechamentoComecaNaFaturaSeguinte() = runBlocking {
        repo.cartoes.salvarCartao(cartao1)
        val compra = LocalDate.of(2026, 11, 10)

        val lazer = salvarPelaTela("Fone", compra) { parcelarEm3x(cartaoId = 1) }

        val parcelas = transacoesGravadas()
        val grupo = parcelas.first().grupoParcelamentoId
        assertNotNull(grupo)
        fun parcela(n: Int, centavos: Long, data: LocalDate, fatura: String) = Transacao(
            id = n.toLong(), valorCentavos = centavos, data = data, anoMes = fatura, categoriaId = lazer.id,
            tipo = TipoTransacao.DESPESA, descricao = "Fone ($n/3)", formaPagamento = FormaPagamento.CARTAO_CREDITO,
            cartaoId = 1, numeroParcela = n, totalParcelas = 3, grupoParcelamentoId = grupo, dataCompra = compra
        )
        assertEquals(
            listOf(
                parcela(1, 3_334, LocalDate.of(2026, 12, 17), "2026-12"),
                parcela(2, 3_333, LocalDate.of(2027, 1, 17), "2027-01"),
                parcela(3, 3_333, LocalDate.of(2027, 2, 17), "2027-02")
            ),
            parcelas
        )
    }

    @Test
    fun compraParceladaNaVesperaDoFechamentoComecaNaFaturaDoMes() = runBlocking {
        repo.cartoes.salvarCartao(cartao1)

        salvarPelaTela("Fone", LocalDate.of(2026, 11, 9)) { parcelarEm3x(cartaoId = 1) }

        val parcelas = transacoesGravadas()
        assertEquals(listOf("2026-11", "2026-12", "2027-01"), parcelas.faturas())
        assertEquals(listOf("2026-11-17", "2026-12-17", "2027-01-17"), parcelas.datas())
    }

    @Test
    fun parcelaDeCartaoQueVenceDia31CaiNoUltimoDiaDeFevereiro() = runBlocking {
        repo.cartoes.salvarCartao(CartaoEntity(id = 3, nome = "Cartão 3", diaFechamento = 10, diaVencimento = 31))

        salvarPelaTela("Fone", LocalDate.of(2027, 1, 5)) { parcelarEm3x(cartaoId = 3) }

        assertEquals(listOf("2027-01-31", "2027-02-28", "2027-03-31"), transacoesGravadas().datas())
    }

    // ---- C11: recorrentes ----

    private val inicio = LocalDate.of(2099, 1, 31)

    /** Os 13 meses gerados: o de início e os 12 seguintes. */
    private val meses = (0L..12L).map { YearMonth.of(2099, 1).plusMonths(it) }

    private suspend fun salvarRecorrenteNoCartao(): Categoria {
        repo.cartoes.salvarCartao(cartao1)
        return salvarPelaTela("Academia", inicio) {
            onFormaPagamentoChange(FormaPagamento.CARTAO_CREDITO)
            onCartaoSelecionado(1)
            onRecorrenteChange(true)
        }
    }

    @Test
    fun recorrenteNoCartaoGera13CobrancasNaFaturaPeloFechamento() = runBlocking {
        val lazer = salvarRecorrenteNoCartao()

        val recorrente = repo.recorrentes.listarRecorrentes().first().single()
        assertEquals(
            DespesaRecorrente(
                id = recorrente.id, nome = "Academia", valorCentavos = 10_000, categoriaId = lazer.id, diaDoMes = 31,
                tipo = TipoTransacao.DESPESA, dataCriacao = inicio, cartaoId = 1, formaPagamento = FormaPagamento.CARTAO_CREDITO
            ),
            recorrente
        )
        val cobrancas = transacoesGravadas()
        assertEquals(meses.map { it.atEndOfMonth().toString() }, cobrancas.datas())
        assertEquals(meses.map { it.plusMonths(1).toString() }, cobrancas.faturas())
        // Por extenso, os pontos que a conta acima poderia esconder
        assertEquals("2099-01-31" to "2099-02", cobrancas[0].data.toString() to cobrancas[0].anoMes)
        assertEquals("2099-02-28" to "2099-03", cobrancas[1].data.toString() to cobrancas[1].anoMes)
        assertEquals("2100-01-31", cobrancas[12].data.toString())
        for (c in cobrancas) {
            assertEquals(
                Transacao(
                    id = c.id, valorCentavos = 10_000, data = c.data, anoMes = c.anoMes, categoriaId = lazer.id,
                    tipo = TipoTransacao.DESPESA, descricao = "Academia (Assinatura)",
                    formaPagamento = FormaPagamento.CARTAO_CREDITO, cartaoId = 1, recorrenteId = recorrente.id
                ),
                c
            )
        }
    }

    @Test
    fun gerarRecorrentesDeNovoNaoCriaNemMudaCobranca() = runBlocking {
        salvarRecorrenteNoCartao()
        val antes = transacoesGravadas()
        assertEquals(13, antes.size)

        repo.recorrentes.gerarRecorrentesPendentes()

        assertEquals(antes, transacoesGravadas())
    }

    @Test
    fun recorrenteNoDebitoFicaNoMesDaDataESemCartao() = runBlocking {
        repo.cartoes.salvarCartao(cartao1)

        salvarPelaTela("Academia", inicio) {
            onFormaPagamentoChange(FormaPagamento.DEBITO)
            onRecorrenteChange(true)
        }

        val cobrancas = transacoesGravadas()
        assertEquals(meses.map { it.atEndOfMonth().toString() }, cobrancas.datas())
        assertEquals(meses.map { it.toString() }, cobrancas.faturas())
        assertEquals(setOf(FormaPagamento.DEBITO to null), cobrancas.map { it.formaPagamento to it.cartaoId }.toSet())
    }

    // ---- C12a: exclusão da recorrente ----

    @Test
    fun excluirARecorrenteApagaAsCobrancasFuturasEMantemAPassada() = runBlocking {
        val lazer = salvarRecorrenteNoCartao()
        val recorrente = repo.recorrentes.listarRecorrentes().first().single()
        val passada = Transacao(
            id = 50, valorCentavos = 10_000, data = LocalDate.of(2026, 10, 5), anoMes = "2026-10", categoriaId = lazer.id,
            tipo = TipoTransacao.DESPESA, descricao = "Academia (Assinatura)",
            formaPagamento = FormaPagamento.CARTAO_CREDITO, cartaoId = 1, recorrenteId = recorrente.id
        )
        repo.lancamentos.salvarTransacao(passada)
        assertEquals(14, transacoesGravadas().size)

        tela(RecorrenteViewModel::class.java, RecorrenteViewModel.Fabrica).excluir(recorrente)

        // Cobranças e recorrente saem na mesma transação do banco
        repo.recorrentes.listarRecorrentes().esperarPor(emptyList())
        assertEquals(listOf(passada), transacoesGravadas())
    }
}
