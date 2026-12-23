package com.example.financacelular.telas.parcelados

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.financacelular.caracterizacao.TesteComBancoDoApp
import com.example.financacelular.caracterizacao.esperarPor
import com.example.financacelular.dominio.modelo.FormaPagamento
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao
import com.example.financacelular.dominio.regras.CompraParceladaAgrupada
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/** Cancelar as parcelas que faltam apaga só o que ainda não foi pago daquela compra. */
@RunWith(AndroidJUnit4::class)
class ParceladosViewModelTest : TesteComBancoDoApp() {
    private val parcelados by lazy { tela(ParceladosViewModel::class.java, ParceladosViewModel.Fabrica) }
    private val semErro: (String) -> Unit = { throw AssertionError(it) }

    private fun parcela(id: Long, numero: Int, nome: String, grupo: String?, categoria: Long) = Transacao(
        id = id, valorCentavos = 1_000, data = LocalDate.of(2026, 9 + numero, 17), anoMes = "2026-%02d".format(9 + numero),
        categoriaId = categoria, tipo = TipoTransacao.DESPESA, descricao = "$nome ($numero/3)", formaPagamento = FormaPagamento.CARTAO_CREDITO,
        cartaoId = 1, numeroParcela = numero, totalParcelas = 3, grupoParcelamentoId = grupo
    )

    /** Outubro do cartão 1 já está pago nos dados comuns. Devolve os ids que existiam antes das compras. */
    private suspend fun gravarCompras(): List<Long> {
        val comuns = gravarDadosComuns()
        val categoria = comuns.t2Mercado.categoriaId
        for (n in 1..3) {
            repo.lancamentos.salvarTransacao(parcela(20L + n, n, "Fone", "grupo-1", categoria))
            repo.lancamentos.salvarTransacao(parcela(30L + n, n, "Fone", "grupo-2", categoria))
            repo.lancamentos.salvarTransacao(parcela(40L + n, n, "Livro", null, categoria))
        }
        return comuns.transacoes.map { it.id }
    }

    private suspend fun compra(chave: String): CompraParceladaAgrupada =
        parcelados.comprasAgrupadas.first { l -> l?.any { it.chave == chave } == true }!!.single { it.chave == chave }

    private suspend fun esperarIds(ids: List<Long>) = repo.lancamentos.listarTransacoes().map { l -> l.map { it.id }.sorted() }.esperarPor(ids)

    @Test
    fun cancelarApagaAsPendentesDaCompraEMantemAPagaEAsOutrasCompras() = runBlocking {
        val antes = gravarCompras()
        // As mesmas que a tela mostra como pendentes
        assertEquals(listOf(22L, 23L), compra("grupo-1").transacoesPendentes.map { it.id }.sorted())

        parcelados.cancelarParcelasRestantes("grupo-1", semErro)

        esperarIds(antes + listOf(21L, 31, 32, 33, 41, 42, 43))
        parcelados.comprasAgrupadas.map { l -> l?.single { it.chave == "grupo-1" }?.encerrada }.esperarPor(true)
    }

    @Test
    fun compraAntigaSemGrupoECanceladaPeloNome() = runBlocking {
        val antes = gravarCompras()
        val livro = parcelados.comprasAgrupadas.first { it != null }!!.single { it.descricaoBase == "Livro" }

        parcelados.cancelarParcelasRestantes(livro.chave, semErro)

        esperarIds(antes + listOf(21L, 22, 23, 31, 32, 33, 41))
    }

    @Test
    fun parcelaPagaDepoisQueATelaCarregouNaoEApagada() = runBlocking {
        val antes = gravarCompras()
        val naTela = compra("grupo-1")
        assertEquals(true, repo.cartoes.pagarFaturaCartao(1, "2026-11"))
        val pagamento = transacoesGravadas().maxOf { it.id }

        parcelados.cancelarParcelasRestantes(naTela.chave, semErro)

        esperarIds(antes + listOf(21L, 22, 31, 32, 33, 41, 42, 43, pagamento))
    }

    @Test
    fun aCompraMostraONomeDoCartao() = runBlocking {
        gravarCompras()
        assertEquals("Cartão 1", parcelados.comprasAgrupadas.first { l -> l?.isNotEmpty() == true }!!.first().cartaoNome)
    }
}
