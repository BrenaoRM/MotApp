package com.example.financacelular.telas.categorias

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.financacelular.caracterizacao.TesteComBancoDoApp
import com.example.financacelular.caracterizacao.esperarPor
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.FormaPagamento
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao
import com.example.financacelular.telas.comum.avisoDe
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class CategoriasViewModelTest : TesteComBancoDoApp() {
    private val viewModel by lazy { tela(CategoriasViewModel::class.java, CategoriasViewModel.Fabrica) }

    private suspend fun gravadas(): List<Categoria> = repo.categorias.listarCategorias().first()
    private suspend fun categoria(nome: String): Categoria = gravadas().single { it.nome == nome }

    /** Dois lançamentos e uma recorrência (com as 13 cobranças dela) em Lazer; um lançamento em Alimentação. */
    private suspend fun usarLazerEAlimentacao(): Pair<Categoria, Categoria> {
        val lazer = categoria("Lazer")
        val alimentacao = categoria("Alimentação")
        listOf(lazer, lazer, alimentacao).forEach {
            repo.lancamentos.salvarTransacao(
                Transacao(valorCentavos = 1_000, data = LocalDate.of(2026, 10, 5), anoMes = "2026-10", categoriaId = it.id, tipo = it.tipo)
            )
        }
        repo.recorrentes.salvarAssinaturaCartao("Academia", 100.0, lazer.id, 5, null, TipoTransacao.DESPESA, formaPagamento = FormaPagamento.DEBITO)
        return lazer to alimentacao
    }

    @Test
    fun aListaVemEmOrdemAlfabeticaComOUsoDeCadaUma() = runBlocking {
        usarLazerEAlimentacao()
        repo.categorias.salvarCategoria(Categoria(nome = "academia", tipo = TipoTransacao.DESPESA))

        val usos = viewModel.itens.map { itens -> itens.orEmpty().filter { it.emUso }.map { Triple(it.categoria.nome, it.lancamentos, it.recorrencias) } }
        usos.esperarPor(listOf(Triple("Alimentação", 1, 0), Triple("Lazer", 2 + 13, 1)))
        val nomes = viewModel.itens.first { it?.size == 10 }.orEmpty().map { it.categoria.nome }
        assertEquals(nomes.sortedBy { it.lowercase() }, nomes)
        assertEquals("academia", nomes.first())
    }

    @Test
    fun criaSemEspacosEmVoltaEEditaSemPerderOsLancamentos() = runBlocking {
        val (lazer, _) = usarLazerEAlimentacao()
        assertEquals("concluiu", avisoDe { e, ok -> viewModel.salvar(null, " Pets ", TipoTransacao.DESPESA, "pets", e, ok) })
        assertEquals("concluiu", avisoDe { e, ok -> viewModel.salvar(lazer.id, "Diversão", lazer.tipo, null, e, ok) })
        viewModel.salvar(null, "   ", TipoTransacao.DESPESA, null, {}, {})

        assertEquals("pets", categoria("Pets").icone)
        assertEquals(lazer.id, categoria("Diversão").id)
        assertEquals(10, gravadas().size)
        assertEquals(2 + 13, transacoesGravadas().count { it.categoriaId == lazer.id })
    }

    @Test
    fun excluirApagaOQueUsaACategoriaESoIsso() = runBlocking {
        val (lazer, alimentacao) = usarLazerEAlimentacao()
        assertEquals("concluiu", avisoDe { e, ok -> viewModel.excluir(lazer, e, ok) })

        assertEquals(listOf(alimentacao.id), transacoesGravadas().map { it.categoriaId })
        assertEquals(0, repo.recorrentes.listarRecorrentes().first().size)
        assertEquals(8, gravadas().size)
    }

    @Test
    fun moverLevaLancamentosERecorrenciasENaoPerdeNenhum() = runBlocking {
        val (lazer, alimentacao) = usarLazerEAlimentacao()
        val antes = transacoesGravadas()
        assertEquals("concluiu", avisoDe { e, ok -> viewModel.moverEExcluir(lazer, alimentacao, e, ok) })

        assertEquals(antes.map { it.copy(categoriaId = alimentacao.id) }, transacoesGravadas())
        assertEquals(listOf(alimentacao.id), repo.recorrentes.listarRecorrentes().first().map { it.categoriaId })
        assertEquals(8, gravadas().size)
    }

    @Test
    fun naoMoveParaCategoriaDeOutroTipoNemParaElaMesma() = runBlocking {
        val (lazer, _) = usarLazerEAlimentacao()
        val antes = transacoesGravadas()
        viewModel.moverEExcluir(lazer, categoria("Salário"), {}, {})
        viewModel.moverEExcluir(lazer, lazer, {}, {})
        // Uma gravação depois das duas: se alguma tivesse começado, já teria terminado
        assertEquals("concluiu", avisoDe { e, ok -> viewModel.salvar(null, "Pets", TipoTransacao.DESPESA, null, e, ok) })

        assertEquals(antes, transacoesGravadas())
        assertEquals(10, gravadas().size)
    }
}
