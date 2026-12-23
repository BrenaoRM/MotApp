package com.example.financacelular.telas.lancamento

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.financacelular.caracterizacao.TesteComBancoDoApp
import com.example.financacelular.dominio.deteccao.TransacaoDetectada
import com.example.financacelular.dominio.modelo.CartaoEntity
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.FormaPagamento
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao
import com.example.financacelular.telas.comum.avisoDe
import com.example.financacelular.telas.comum.falharAo
import com.example.financacelular.telas.comum.pararDeFalhar
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.util.Locale

@RunWith(AndroidJUnit4::class)
class NovaTransacaoViewModelTest : TesteComBancoDoApp() {
    private val nova by lazy { tela(NovaTransacaoViewModel::class.java, NovaTransacaoViewModel.Fabrica) }

    private suspend fun categoria(nome: String): Categoria = repo.categorias.listarCategorias().first().single { it.nome == nome }

    private fun preencher(categoria: Categoria?, data: LocalDate = LocalDate.of(2026, 10, 5)) {
        nova.onValorChange("100,00")
        nova.onDescricaoChange("Fone")
        nova.onDataChange(data)
        nova.onCategoriaChange(categoria)
    }

    private suspend fun salvar() = avisoDe { aoErro, aoConcluir -> nova.salvar("", aoErro = aoErro, aoSalvarComSucesso = aoConcluir) }

    private suspend fun esperarGravacaoTerminar() = withTimeout(10_000) { while (nova.salvando) delay(5) }

    // ---- 2.1: argumentos da rota ----

    @Test
    fun recriarATelaMantemOTipoEACategoriaEscolhidos() = runBlocking {
        val salario = categoria("Salário")
        nova.aplicarArgumentos(TipoTransacao.DESPESA, parcelado = false, recorrente = false)
        nova.definirTipoInicial(TipoTransacao.RECEITA)
        nova.onCategoriaChange(salario)

        nova.aplicarArgumentos(TipoTransacao.DESPESA, parcelado = false, recorrente = false)

        assertEquals(TipoTransacao.RECEITA, nova.tipo)
        assertEquals(salario, nova.categoriaSelecionada)
    }

    @Test
    fun recriarATelaDeNovaRecorrenciaMantemODebitoEscolhido() {
        nova.aplicarArgumentos(TipoTransacao.DESPESA, parcelado = false, recorrente = true)
        assertEquals(FormaPagamento.CARTAO_CREDITO to true, nova.formaPagamento to nova.ehRecorrente)
        nova.onFormaPagamentoChange(FormaPagamento.DEBITO)

        nova.aplicarArgumentos(TipoTransacao.DESPESA, parcelado = false, recorrente = true)

        assertEquals(FormaPagamento.DEBITO to true, nova.formaPagamento to nova.ehRecorrente)
    }

    @Test
    fun recriarATelaDeNovoParcelamentoMantemOParceladoDesligado() {
        nova.aplicarArgumentos(TipoTransacao.DESPESA, parcelado = true, recorrente = false)
        assertEquals(FormaPagamento.CARTAO_CREDITO to true, nova.formaPagamento to nova.ehParcelado)
        nova.onParceladoChange(false)

        nova.aplicarArgumentos(TipoTransacao.DESPESA, parcelado = true, recorrente = false)

        assertFalse(nova.ehParcelado)
    }

    @Test
    fun salvarRecusaCategoriaDeOutroTipo() = runBlocking {
        preencher(categoria("Salário"))
        assertEquals("Escolha uma categoria de gasto", salvar())

        nova.definirTipoInicial(TipoTransacao.RECEITA)
        nova.onCategoriaChange(categoria("Lazer"))
        assertEquals("Escolha uma categoria de ganho", salvar())

        assertEquals(emptyList<Transacao>(), transacoesGravadas())
    }

    // ---- 2.2: transação detectada ----

    @Test
    fun transacaoDetectadaDesligaRepetirTodoMes() = runBlocking {
        nova.aplicarArgumentos(TipoTransacao.DESPESA, parcelado = false, recorrente = true)

        nova.aplicarDetectada(TransacaoDetectada(35.9, TipoTransacao.DESPESA, "Mercado X", FormaPagamento.DEBITO))

        assertFalse(nova.ehRecorrente)
        nova.onCategoriaChange(categoria("Lazer"))
        assertEquals("concluiu", salvar())
        assertEquals(listOf(3_590L), transacoesGravadas().map { it.valorCentavos })
        assertEquals(0, repo.recorrentes.listarRecorrentes().first().size)
    }

    @Test
    fun transacaoDetectadaNoCreditoDesligaOParcelado() {
        nova.aplicarArgumentos(TipoTransacao.DESPESA, parcelado = true, recorrente = false)

        nova.aplicarDetectada(TransacaoDetectada(35.9, TipoTransacao.DESPESA, "Mercado X", FormaPagamento.CARTAO_CREDITO))

        assertEquals(FormaPagamento.CARTAO_CREDITO to false, nova.formaPagamento to nova.ehParcelado)
    }

    // ---- 2.4: data das parcelas ----

    private suspend fun salvarEm3xNoCartaoQueVenceAntesDeFechar(data: LocalDate): List<Pair<String, String?>> {
        repo.cartoes.salvarCartao(CartaoEntity(id = 2, nome = "Cartão 2", diaFechamento = 25, diaVencimento = 5))
        preencher(categoria("Lazer"), data)
        nova.onFormaPagamentoChange(FormaPagamento.CARTAO_CREDITO)
        nova.onCartaoSelecionado(2)
        nova.onParceladoChange(true)
        nova.onNumeroParcelasChange("3")
        assertEquals("concluiu", salvar())
        return transacoesGravadas().map { it.data.toString() to it.anoMes }
    }

    @Test
    fun parcelaDeCartaoQueVenceAntesDeFecharFicaNoMesDoVencimento() = runBlocking {
        val parcelas = salvarEm3xNoCartaoQueVenceAntesDeFechar(LocalDate.of(2026, 12, 10))
        assertEquals(
            listOf("2027-01-05" to "2026-12", "2027-02-05" to "2027-01", "2027-03-05" to "2027-02"),
            parcelas
        )
    }

    @Test
    fun mesDaFaturaDaParcelaNaoMudaComOIdiomaDoAparelho() = runBlocking {
        val original = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag("ar-EG"))
        try {
            val parcelas = salvarEm3xNoCartaoQueVenceAntesDeFechar(LocalDate.of(2026, 12, 10))
            assertEquals(listOf("2026-12", "2027-01", "2027-02"), parcelas.map { it.second })
        } finally {
            Locale.setDefault(original)
        }
    }

    // ---- 2.8 e toque repetido: a tela e o popup usam este mesmo ViewModel ----

    @Test
    fun segundoToqueDepoisDeSalvarNaoGravaNemConcluiDeNovo() = runBlocking {
        preencher(categoria("Lazer"))
        assertEquals("concluiu", salvar())
        esperarGravacaoTerminar()

        // A tela (ou o popup) ainda está saindo: o botão continua lá e com os campos preenchidos
        val segundaConclusao = CompletableDeferred<Unit>()
        nova.salvar("", aoErro = { segundaConclusao.complete(Unit) }) { segundaConclusao.complete(Unit) }

        assertNull("o segundo toque concluiu de novo", withTimeoutOrNull(1_000) { segundaConclusao.await() })
        assertEquals(1, transacoesGravadas().size)
        assertTrue(nova.concluido)
    }

    @Test
    fun categoriaExcluidaComOPopupAbertoViraAvisoEDaParaTentarDeNovo() = runBlocking {
        val excluida = categoria("Lazer")
        nova.aplicarDetectada(TransacaoDetectada(35.9, TipoTransacao.DESPESA, "Mercado X", FormaPagamento.DEBITO))
        nova.onCategoriaChange(excluida)
        repo.categorias.excluirCategoriaComDados(excluida)

        assertEquals("Não foi possível salvar. Tente de novo", salvar())

        esperarGravacaoTerminar()
        assertFalse(nova.concluido)
        assertEquals(emptyList<Transacao>(), transacoesGravadas())
        nova.onCategoriaChange(categoria("Alimentação"))
        assertEquals("concluiu", salvar())
        assertEquals(1, transacoesGravadas().size)
    }

    /** Toca em Salvar com o banco preso por outra gravação, faz [mudar] no formulário e só então solta o banco. */
    private suspend fun salvarMudandoOFormulario(mudar: () -> Unit) = coroutineScope {
        val bancoLivre = CompletableDeferred<Unit>()
        val bancoOcupado = CompletableDeferred<Unit>()
        val outraGravacao = launch(Dispatchers.IO) {
            repo.emTransacao {
                bancoOcupado.complete(Unit)
                bancoLivre.await()
            }
        }
        bancoOcupado.await()

        val salvou = CompletableDeferred<String>()
        nova.salvar("", aoErro = { salvou.complete(it) }) { salvou.complete("concluiu") }
        mudar()
        bancoLivre.complete(Unit)
        outraGravacao.join()
        assertEquals("concluiu", withTimeout(10_000) { salvou.await() })
    }

    @Test
    fun mudarOFormularioEnquantoOBancoEstaOcupadoNaoMudaOQueFoiSalvo() = runBlocking {
        val lazer = categoria("Lazer")
        preencher(lazer, LocalDate.of(2026, 10, 5))

        salvarMudandoOFormulario {
            nova.onDataChange(LocalDate.of(2026, 12, 25))
            nova.onDescricaoChange("Outra coisa")
            nova.onCategoriaChange(null)
        }

        val gravada = repo.lancamentos.listarTransacoes().first().single()
        assertEquals(
            listOf(LocalDate.of(2026, 10, 5), "2026-10", "Fone", lazer.id),
            listOf(gravada.data, gravada.anoMes, gravada.descricao, gravada.categoriaId)
        )
        assertEquals(9, repo.categorias.listarCategorias().first().size)
    }

    private suspend fun preencherNoCartao1() {
        repo.cartoes.salvarCartao(CartaoEntity(id = 1, nome = "Cartão 1", diaFechamento = 10, diaVencimento = 17))
        repo.cartoes.salvarCartao(CartaoEntity(id = 2, nome = "Cartão 2", diaFechamento = 25, diaVencimento = 5))
        preencher(categoria("Lazer"), LocalDate.of(2026, 10, 5))
        nova.onFormaPagamentoChange(FormaPagamento.CARTAO_CREDITO)
        nova.onCartaoSelecionado(1)
    }

    @Test
    fun mudarOFormularioNaoMudaACompraParceladaQueEstaSendoSalva() = runBlocking {
        preencherNoCartao1()
        nova.onParceladoChange(true)
        nova.onNumeroParcelasChange("3")

        salvarMudandoOFormulario {
            nova.onNumeroParcelasChange("12")
            nova.onCartaoSelecionado(2)
            nova.onDataChange(LocalDate.of(2026, 12, 25))
            nova.onFormaPagamentoChange(FormaPagamento.DEBITO)
        }

        val parcelas = transacoesGravadas()
        assertEquals(listOf("2026-10", "2026-11", "2026-12"), parcelas.map { it.anoMes })
        assertEquals(10_000L, parcelas.sumOf { it.valorCentavos })
        assertEquals(
            setOf(listOf(1L, FormaPagamento.CARTAO_CREDITO, 3, LocalDate.of(2026, 10, 5))),
            parcelas.map { listOf(it.cartaoId, it.formaPagamento, it.totalParcelas, it.dataCompra) }.toSet()
        )
    }

    @Test
    fun mudarOFormularioNaoMudaARecorrenciaQueEstaSendoSalva() = runBlocking {
        preencherNoCartao1()
        nova.onRecorrenteChange(true)

        salvarMudandoOFormulario {
            nova.onDescricaoChange("Outra coisa")
            nova.onCartaoSelecionado(2)
            nova.onDataChange(LocalDate.of(2026, 12, 25))
            nova.onRecorrenteChange(false)
            nova.definirTipoInicial(TipoTransacao.RECEITA)
        }

        val recorrente = repo.recorrentes.listarRecorrentes().first().single()
        assertEquals(
            listOf("Fone", 5, 1L, TipoTransacao.DESPESA, FormaPagamento.CARTAO_CREDITO, LocalDate.of(2026, 10, 5)),
            recorrente.run { listOf(nome, diaDoMes, cartaoId, tipo, formaPagamento, dataCriacao) }
        )
        val cobrancas = transacoesGravadas()
        assertEquals(LocalDate.of(2026, 10, 5), cobrancas.minOf { it.data })
        assertEquals(setOf(recorrente.id to 1L), cobrancas.map { it.recorrenteId to it.cartaoId }.toSet())
    }

    @Test
    fun falhaAoSalvarNaoDeixaACategoriaNovaSemUso() = runBlocking {
        suspend fun salvarComCategoriaNova() =
            avisoDe { aoErro, aoConcluir -> nova.salvar(" Pets ", aoErro = aoErro, aoSalvarComSucesso = aoConcluir) }
        preencher(null)
        val antes = repo.categorias.listarCategorias().first()

        falharAo(app, "INSERT", "transacoes")
        assertEquals("Não foi possível salvar. Tente de novo", salvarComCategoriaNova())
        assertEquals(antes, repo.categorias.listarCategorias().first())
        esperarGravacaoTerminar()
        pararDeFalhar(app)

        assertEquals("concluiu", salvarComCategoriaNova())
        assertEquals(categoria("Pets").id, repo.lancamentos.listarTransacoes().first().single().categoriaId)
    }

    @Test
    fun falhaAoLembrarOEstabelecimentoNaoDesfazNemRepeteOLancamento() = runBlocking {
        falharAo(app, "INSERT", "estabelecimento_categoria")
        nova.aplicarDetectada(TransacaoDetectada(35.9, TipoTransacao.DESPESA, "Mercado X", FormaPagamento.DEBITO))
        nova.onCategoriaChange(categoria("Lazer"))

        assertEquals("concluiu", salvar())
        assertEquals(1, transacoesGravadas().size)
    }
}
