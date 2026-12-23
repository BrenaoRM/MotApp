package com.example.financacelular.telas.assistente

import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.financacelular.BuildConfig
import com.example.financacelular.caracterizacao.TesteComBancoDoApp
import com.example.financacelular.caracterizacao.esperarPor
import com.example.financacelular.dominio.modelo.CartaoEntity
import com.example.financacelular.dominio.modelo.Meta
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao
import com.example.financacelular.ia.calculos.DadosDaConversa
import com.example.financacelular.ia.calculos.EstadoAssistente
import com.example.financacelular.ia.calculos.Perguntas
import com.example.financacelular.ia.conversa.AssistenteConversa
import com.example.financacelular.ia.conversa.AssistenteLlm
import com.example.financacelular.ia.conversa.ErrosDaIa
import com.example.financacelular.ia.conversa.ModeloDaConversa
import com.example.financacelular.telas.comum.falharAo
import com.example.financacelular.telas.comum.pararDeFalhar
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate

/** A aba e a conversa sem abrir modelo nenhum; as respostas do modelo estão nos testes do :ia. */
@RunWith(AndroidJUnit4::class)
class AssistenteViewModelTest : TesteComBancoDoApp() {
    @get:Rule val pasta = TemporaryFolder()
    private val arquivoDeErros get() = File(pasta.root, "erros.jsonl")
    private val hoje = LocalDate.now()

    private class ModeloFalso(val escopo: CoroutineScope, val noAparelho: Boolean) : ModeloDaConversa {
        /** O que cada preparo recebeu; null = não havia começo de conversa para processar. */
        val preparos = mutableListOf<CompletableDeferred<DadosDaConversa?>>()
        var encerrado = false
        override suspend fun temModelo() = noAparelho
        override suspend fun preparar(dados: suspend () -> DadosDaConversa?) {
            val preparo = CompletableDeferred<DadosDaConversa?>().also { preparos += it }
            preparo.complete(dados())
        }
        override suspend fun assistenteConversa(): AssistenteConversa? = null
        override suspend fun assistenteLlm(): AssistenteLlm? = null
        override fun encerrar() { encerrado = true }
    }

    private lateinit var modelo: ModeloFalso

    /** Aberta como na tela: com o estado sendo coletado e já calculado. */
    private suspend fun abrir(modeloNoAparelho: Boolean = false): AssistenteViewModel {
        val viewModel = tela(AssistenteViewModel::class.java, viewModelFactory {
            initializer {
                AssistenteViewModel(
                    repo, mes, { error("o classificador não devia ser aberto") },
                    criarModelo = { ModeloFalso(it, modeloNoAparelho).also { m -> modelo = m } },
                    errosDaIa = { ErrosDaIa(arquivoDeErros) }, lerNome = { "Ana" }
                )
            }
        })
        manterColetando(viewModel.estado)
        manterColetando(viewModel.categorias)
        viewModel.estado.first { it != EstadoAssistente.Carregando }
        return viewModel
    }

    private suspend fun AssistenteViewModel.respostaDe(pergunta: String): String {
        perguntar(pergunta)
        return withTimeout(10_000) {
            pensando.first { !it }
            conversa.value.last().also { assertFalse(it.deUsuario) }.texto
        }
    }

    private suspend fun lazer() = repo.categorias.listarCategorias().first().single { it.nome == "Lazer" }.id

    @Test
    fun oModeloNasceComOViewModelEAcabaComEle() = runBlocking {
        abrir()
        assertTrue(modelo.escopo.isActive)
        assertFalse(modelo.encerrado)

        desfazerEstadoGlobal()
        try {
            assertTrue(modelo.encerrado)
            assertFalse(modelo.escopo.isActive)
        } finally {
            abrirBanco()
        }
    }

    @Test
    fun semRespostaProntaOTextoDependeDeHaverModeloNoAparelho() = runBlocking {
        assertEquals(Perguntas.textoSemResposta(false), abrir().respostaDe("que dia pago a conta de luz"))
    }

    @Test
    fun comModeloQueNaoRespondeuOTextoNaoMandaInstalarAIa() = runBlocking {
        assertEquals(Perguntas.textoSemResposta(true), abrir(modeloNoAparelho = true).respostaDe("que dia pago a conta de luz"))
    }

    @Test
    fun aConversaPreparadaRecebeOsDadosDaPessoaUmaVezSo() = runBlocking {
        repo.planejamento.salvarMeta(Meta(id = 1, nome = "Viagem", valorAlvoCentavos = 100_000))
        repo.cartoes.salvarCartao(CartaoEntity(id = 1, nome = "Roxo", diaFechamento = 10, diaVencimento = 17))
        val viewModel = abrir()
        viewModel.cartoes.first { it.isNotEmpty() }

        viewModel.prepararModelo()
        val dados = withTimeout(10_000) { modelo.preparos.single().await() }!!
        assertEquals("Ana", dados.nome)
        assertEquals(listOf("Roxo"), dados.cartoes.map { it.nome })

        // com a conversa em andamento, preparar de novo jogaria fora o que o motor já processou
        viewModel.respostaDe("qual a capital da França")
        viewModel.prepararModelo()
        assertNull(withTimeout(10_000) { modelo.preparos.last().await() })
        assertEquals(2, modelo.preparos.size)
    }

    @Test
    fun oGastoDoChatEGravadoUmaVezNoMesDaData() = runBlocking {
        val viewModel = abrir()
        viewModel.respostaDe("anota 30 reais de cinema")
        val indice = viewModel.conversa.value.lastIndex
        assertEquals(3_000L, viewModel.conversa.value[indice].gasto?.valorCentavos)
        val gasto = Transacao(valorCentavos = 3_000, data = LocalDate.of(2026, 9, 30), categoriaId = lazer(), tipo = TipoTransacao.DESPESA, descricao = "cinema")

        viewModel.registrarGasto(indice, gasto, aoErro = {})
        viewModel.registrarGasto(indice, gasto, aoErro = {})

        repo.lancamentos.listarTransacoes().map { l -> l.map { Triple(it.descricao, it.valorCentavos, it.anoMes) } }
            .esperarPor(listOf(Triple("cinema", 3_000L, "2026-09")))
        Thread.sleep(200)
        assertEquals(1, transacoesGravadas().size)
        assertTrue(viewModel.conversa.value[indice].registrado)
    }

    @Test
    fun seOBancoRecusarOGastoOCartaoVoltaAOferecerRegistrar() = runBlocking {
        val viewModel = abrir()
        viewModel.respostaDe("anota 30 reais de cinema")
        val indice = viewModel.conversa.value.lastIndex
        val pedido = viewModel.conversa.value[indice].gasto
        // Editado na folha antes de gravar: a recusa do banco devolve o que a pessoa pediu no chat
        val gasto = Transacao(valorCentavos = 3_500, data = hoje, categoriaId = lazer(), tipo = TipoTransacao.DESPESA, descricao = "filme")
        falharAo(app, "INSERT", "transacoes")

        val aviso = CompletableDeferred<String>()
        viewModel.registrarGasto(indice, gasto) { aviso.complete(it) }
        assertEquals("Não foi possível salvar. Tente de novo", withTimeout(10_000) { aviso.await() })
        viewModel.conversa.map { it[indice].registrado }.esperarPor(false)
        assertEquals(pedido, viewModel.conversa.value[indice].gasto)

        pararDeFalhar(app)
        viewModel.registrarGasto(indice, gasto) { aviso.complete(it) }
        repo.lancamentos.listarTransacoes().map { it.size }.esperarPor(1)
    }

    @Test
    fun naoEraIssoGuardaAPerguntaNoArquivoDoAparelho() = runBlocking {
        val viewModel = abrir()
        viewModel.respostaDe("qual a capital da França")

        viewModel.naoEraIsso(viewModel.conversa.value.lastIndex, "a cidade")
        withTimeout(10_000) { while (ErrosDaIa(arquivoDeErros).listar().isEmpty()) kotlinx.coroutines.delay(20) }

        val erro = ErrosDaIa(arquivoDeErros).listar().single()
        assertEquals(listOf("qual a capital da França", "a cidade", hoje.toString(), BuildConfig.VERSION_NAME), listOf(erro.pergunta, erro.queria, erro.data, erro.versao))
        assertTrue(viewModel.conversa.value.last().marcada)
    }

    @Test
    fun alertaDispensadoNaoVolta() = runBlocking {
        val categoria = lazer()
        repeat(40) { i ->
            repo.lancamentos.salvarTransacao(
                Transacao(id = i + 1L, valorCentavos = 2_000L + i * 10, data = hoje.minusDays(i * 2L + 1), categoriaId = categoria, tipo = TipoTransacao.DESPESA, descricao = "Cinema")
            )
        }
        repo.lancamentos.salvarTransacao(Transacao(id = 99, valorCentavos = 900_000, data = hoje, categoriaId = categoria, tipo = TipoTransacao.DESPESA, descricao = "Cinema"))
        mes.definir(java.time.YearMonth.from(hoje))
        val viewModel = abrir()
        val atipicos = viewModel.estado.map { e -> (e as? EstadoAssistente.Pronto)?.atipicosDoMes?.map { it.atipico.transacaoId } }
        atipicos.esperarPor(listOf(99L))
        assertEquals(900_000L, viewModel.transacao(99)?.valorCentavos)

        viewModel.dispensar(99, aoErro = {})

        atipicos.esperarPor(emptyList())
    }

    @Test
    fun editarEExcluirPeloAlertaAvisamQuandoOBancoRecusa() = runBlocking {
        val viewModel = abrir()
        val gravada = Transacao(id = 1, valorCentavos = 100, data = hoje, categoriaId = lazer(), tipo = TipoTransacao.DESPESA)
        repo.lancamentos.salvarTransacao(gravada)
        val avisos = mutableListOf<String>()

        falharAo(app, "UPDATE", "transacoes")
        viewModel.atualizar(gravada.copy(valorCentavos = 5)) { avisos += it }
        withTimeout(10_000) { while (avisos.size < 1) kotlinx.coroutines.delay(20) }
        pararDeFalhar(app)
        falharAo(app, "DELETE", "transacoes")
        viewModel.excluir(gravada) { avisos += it }
        withTimeout(10_000) { while (avisos.size < 2) kotlinx.coroutines.delay(20) }

        assertEquals(listOf("Não foi possível salvar. Tente de novo", "Não foi possível excluir. Tente de novo"), avisos)
        assertEquals(listOf(gravada), transacoesGravadas())
    }
}
