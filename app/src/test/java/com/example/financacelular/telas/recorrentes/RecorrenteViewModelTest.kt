package com.example.financacelular.telas.recorrentes

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.financacelular.caracterizacao.TesteComBancoDoApp
import com.example.financacelular.caracterizacao.esperarPor
import com.example.financacelular.dominio.modelo.FormaPagamento
import com.example.financacelular.dominio.modelo.TipoTransacao
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/** A lista de recorrentes e o cancelamento. O que fica no extrato está em `ParcelasERecorrentesTest`. */
@RunWith(AndroidJUnit4::class)
class RecorrenteViewModelTest : TesteComBancoDoApp() {
    private val recorrentes by lazy { tela(RecorrenteViewModel::class.java, RecorrenteViewModel.Fabrica) }

    private suspend fun assinar(nome: String, categoriaId: Long, tipo: TipoTransacao = TipoTransacao.DESPESA) =
        repo.recorrentes.salvarAssinaturaCartao(nome, 50.0, categoriaId, 5, null, tipo, LocalDate.of(2099, 1, 1), FormaPagamento.DEBITO)

    @Test
    fun semRecorrentesAListaFicaVaziaENaoCarregandoParaSempre() = runBlocking {
        recorrentes.recorrentes.esperarPor(emptyList())
    }

    @Test
    fun aTelaRecebeOsCartoesParaMostrarOndeECobrada() = runBlocking {
        val dados = gravarDadosComuns()
        recorrentes.cartoes.esperarPor(listOf(dados.cartao1, dados.cartao2))
    }

    @Test
    fun cancelarUmaNaoMexeNaOutraDeMesmoNome() = runBlocking {
        val categoria = gravarDadosComuns().t2Mercado.categoriaId
        assinar("Academia", categoria)
        assinar("Academia", categoria)
        val (primeira, segunda) = repo.recorrentes.listarRecorrentes().first().sortedBy { it.id }
        fun cobrancas(id: Long) = runBlocking { transacoesGravadas() }.count { it.recorrenteId == id }
        assertEquals(13 to 13, cobrancas(primeira.id) to cobrancas(segunda.id))

        recorrentes.excluir(primeira, aoErro = { throw AssertionError(it) })

        recorrentes.recorrentes.map { l -> l?.map { it.id } }.esperarPor(listOf(segunda.id))
        assertEquals(0 to 13, cobrancas(primeira.id) to cobrancas(segunda.id))
    }
}
