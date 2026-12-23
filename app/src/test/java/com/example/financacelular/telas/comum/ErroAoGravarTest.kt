package com.example.financacelular.telas.comum

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.financacelular.caracterizacao.TesteComBancoDoApp
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.DespesaRecorrente
import com.example.financacelular.dominio.modelo.FormaPagamento
import com.example.financacelular.dominio.modelo.InvestimentoEntity
import com.example.financacelular.dominio.modelo.Meta
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao
import com.example.financacelular.telas.categorias.CategoriasViewModel
import com.example.financacelular.telas.extrato.ExtratoViewModel
import com.example.financacelular.telas.investimentos.InvestimentoViewModel
import com.example.financacelular.telas.metas.MetaViewModel
import com.example.financacelular.telas.orcamento.OrcamentoViewModel
import com.example.financacelular.telas.parcelados.ParceladosViewModel
import com.example.financacelular.telas.recorrentes.RecorrenteViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/** Com o banco recusando a gravação, cada tela mostra o aviso, não diz que deu certo e nada muda. */
@RunWith(AndroidJUnit4::class)
class ErroAoGravarTest : TesteComBancoDoApp() {
    private val naoSalvou = "Não foi possível salvar. Tente de novo"
    private val naoExcluiu = "Não foi possível excluir. Tente de novo"

    private suspend fun lazer(): Categoria = repo.categorias.listarCategorias().first().single { it.nome == "Lazer" }

    @Test
    fun cancelamentoSegueAdianteSemVirarAviso() {
        val avisos = mutableListOf<String>()
        assertThrows(CancellationException::class.java) {
            runBlocking { tentarGravar(naoSalvou, { avisos += it }) { throw CancellationException("tela fechada") } }
        }
        assertEquals(emptyList<String>(), avisos)
    }

    @Test
    fun extrato() = runBlocking {
        val extrato = tela(ExtratoViewModel::class.java, ExtratoViewModel.Fabrica)
        repo.lancamentos.salvarTransacao(
            Transacao(id = 1, valorCentavos = 1_000, data = LocalDate.of(2026, 10, 5), anoMes = "2026-10", categoriaId = lazer().id, tipo = TipoTransacao.DESPESA)
        )
        val gravada = transacoesGravadas().single()

        falharAo(app, "UPDATE", "transacoes")
        assertEquals(naoSalvou, avisoDe { aoErro, _ -> extrato.atualizar(gravada.copy(valorCentavos = 5), aoErro) })
        pararDeFalhar(app)
        falharAo(app, "DELETE", "transacoes")
        assertEquals(naoExcluiu, avisoDe { aoErro, _ -> extrato.excluir(gravada, aoErro) })

        assertEquals(listOf(gravada), transacoesGravadas())
    }

    @Test
    fun categorias() = runBlocking {
        val categorias = tela(CategoriasViewModel::class.java, CategoriasViewModel.Fabrica)
        val antes = repo.categorias.listarCategorias().first()
        val (origem, destino) = antes.filter { it.tipo == TipoTransacao.DESPESA }

        falharAo(app, "INSERT", "categorias")
        assertEquals(naoSalvou, avisoDe { e, ok -> categorias.salvar(null, "Pets", TipoTransacao.DESPESA, null, e, ok) })
        pararDeFalhar(app)
        falharAo(app, "UPDATE", "categorias")
        assertEquals(naoSalvou, avisoDe { e, ok -> categorias.salvar(origem.id, "Outra", origem.tipo, null, e, ok) })
        pararDeFalhar(app)
        falharAo(app, "DELETE", "categorias")
        assertEquals(naoExcluiu, avisoDe { e, ok -> categorias.excluir(origem, e, ok) })
        assertEquals(
            "Não foi possível mover os lançamentos. Tente de novo",
            avisoDe { e, ok -> categorias.moverEExcluir(origem, destino, e, ok) }
        )

        assertEquals(antes, repo.categorias.listarCategorias().first())
    }

    @Test
    fun oAvisoDeCategoriaCriadaVemDepoisDaGravacao() = runBlocking {
        val categorias = tela(CategoriasViewModel::class.java, CategoriasViewModel.Fabrica)
        var gravadaNoAviso = false
        avisoDe { e, ok ->
            categorias.salvar(null, "Pets", TipoTransacao.DESPESA, null, e) {
                gravadaNoAviso = runBlocking { repo.categorias.listarCategorias().first() }.any { it.nome == "Pets" }
                ok()
            }
        }
        assertEquals(true, gravadaNoAviso)
    }

    @Test
    fun parcelados() = runBlocking {
        val parcela = Transacao(
            id = 1, valorCentavos = 1_000, data = LocalDate.of(2026, 10, 17), anoMes = "2026-10", categoriaId = lazer().id,
            tipo = TipoTransacao.DESPESA, formaPagamento = FormaPagamento.CARTAO_CREDITO, totalParcelas = 2, grupoParcelamentoId = "grupo-1"
        )
        repo.lancamentos.salvarTransacao(parcela)
        falharAo(app, "DELETE", "transacoes")

        assertEquals(
            "Não foi possível cancelar as parcelas. Tente de novo",
            avisoDe { aoErro, _ -> tela(ParceladosViewModel::class.java, ParceladosViewModel.Fabrica).cancelarParcelasRestantes("grupo-1", aoErro) }
        )
        assertEquals(listOf(parcela), transacoesGravadas())
    }

    @Test
    fun recorrentes() = runBlocking {
        repo.recorrentes.salvarAssinaturaCartao("Academia", 100.0, lazer().id, 5, null, TipoTransacao.DESPESA, formaPagamento = FormaPagamento.DEBITO)
        val recorrente: DespesaRecorrente = repo.recorrentes.listarRecorrentes().first().single()
        val cobrancas = transacoesGravadas()
        falharAo(app, "DELETE", "despesas_recorrentes")

        assertEquals(
            "Não foi possível cancelar a recorrência. Tente de novo",
            avisoDe { aoErro, _ -> tela(RecorrenteViewModel::class.java, RecorrenteViewModel.Fabrica).excluir(recorrente, aoErro) }
        )
        assertEquals(cobrancas, transacoesGravadas())
    }

    @Test
    fun metas() = runBlocking {
        val metas = tela(MetaViewModel::class.java, MetaViewModel.Fabrica)
        repo.planejamento.salvarMeta(Meta(id = 1, nome = "Viagem", valorAlvoCentavos = 100_000))
        val meta = repo.planejamento.listarMetas().first().single()

        falharAo(app, "INSERT", "metas")
        assertEquals(naoSalvou, avisoDe { aoErro, _ -> metas.criar("Carro", 10.0, aoErro) })
        pararDeFalhar(app)
        falharAo(app, "UPDATE", "metas")
        assertEquals(naoSalvou, avisoDe { aoErro, _ -> metas.atualizar(meta.copy(nome = "Outra"), aoErro) })
        assertEquals(naoSalvou, avisoDe { aoErro, _ -> metas.adicionarValor(meta, 10.0, aoErro) })
        pararDeFalhar(app)
        falharAo(app, "DELETE", "metas")
        assertEquals(naoExcluiu, avisoDe { aoErro, _ -> metas.excluir(meta, aoErro) })

        assertEquals(listOf(meta), repo.planejamento.listarMetas().first())
    }

    @Test
    fun orcamento() = runBlocking {
        val categoria = lazer()
        falharAo(app, "INSERT", "orcamentos")
        assertEquals(naoSalvou, avisoDe { aoErro, _ -> tela(OrcamentoViewModel::class.java, OrcamentoViewModel.Fabrica).definirLimite(categoria, 50.0, aoErro) })
    }

    @Test
    fun investimentos() = runBlocking {
        val investimentos = tela(InvestimentoViewModel::class.java, InvestimentoViewModel.Fabrica)
        repo.planejamento.inserirInvestimento(InvestimentoEntity(id = 1, nome = "Tesouro", categoria = "Renda Fixa", valorInvestidoCentavos = 100, data = LocalDate.of(2026, 10, 1)))
        val aporte = repo.planejamento.listarInvestimentos().first().single()

        falharAo(app, "INSERT", "investimentos")
        assertEquals(naoSalvou, avisoDe { e, ok -> investimentos.inserirAporte("CDB", "Renda Fixa", 10.0, LocalDate.of(2026, 10, 2), e, ok) })
        pararDeFalhar(app)
        falharAo(app, "DELETE", "investimentos")
        assertEquals(naoExcluiu, avisoDe { e, ok -> investimentos.deletarAporte(aporte, e, ok) })

        assertEquals(listOf(aporte), repo.planejamento.listarInvestimentos().first())
    }
}
