package com.example.financacelular.caracterizacao

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.MutableCreationExtras
import androidx.test.core.app.ApplicationProvider
import com.example.financacelular.conteiner.Conteiner
import com.example.financacelular.data.AppDatabase
import com.example.financacelular.data.repositorios.Repositorios
import com.example.financacelular.dominio.modelo.CartaoEntity
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.FormaPagamento
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao
import com.example.financacelular.dominio.regras.descricaoPagamentoFatura
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import java.time.LocalDate
import java.time.YearMonth

private const val LIMITE_DE_ESPERA_MS = 20_000L

internal val OUTUBRO: YearMonth = YearMonth.of(2026, 10)

/**
 * Dados comuns dos testes de caracterização (fictícios). Outubro de 2026 já passou e o futuro usa 2099:
 * o resultado não muda com o dia em que o teste roda.
 */
internal class DadosComuns(mercado: Long, lazer: Long, fatura: Long, salario: Long) {
    val cartao1 = CartaoEntity(id = 1, nome = "Cartão 1", diaFechamento = 10, diaVencimento = 17)
    val cartao2 = CartaoEntity(id = 2, nome = "Cartão 2", diaFechamento = 25, diaVencimento = 5)

    val t1Salario = Transacao(
        id = 1, valorCentavos = 300_000, data = LocalDate.of(2026, 10, 5), anoMes = "2026-10",
        categoriaId = salario, tipo = TipoTransacao.RECEITA, descricao = "Salário de outubro"
    )
    val t2Mercado = Transacao(
        id = 2, valorCentavos = 10_000, data = LocalDate.of(2026, 10, 6), anoMes = "2026-10",
        categoriaId = mercado, tipo = TipoTransacao.DESPESA, descricao = "Compra do mês"
    )
    val t3CartaoFaturaPaga = Transacao(
        id = 3, valorCentavos = 5_000, data = LocalDate.of(2026, 9, 20), anoMes = "2026-10",
        categoriaId = lazer, tipo = TipoTransacao.DESPESA, descricao = "Cinema",
        formaPagamento = FormaPagamento.CARTAO_CREDITO, cartaoId = 1
    )
    val t4CartaoFaturaAberta = Transacao(
        id = 4, valorCentavos = 7_000, data = LocalDate.of(2026, 10, 12), anoMes = "2026-10",
        categoriaId = mercado, tipo = TipoTransacao.DESPESA, descricao = "Feira",
        formaPagamento = FormaPagamento.CARTAO_CREDITO, cartaoId = 2
    )
    val t5PagamentoDaFatura = Transacao(
        id = 5, valorCentavos = 5_000, data = LocalDate.of(2026, 10, 17), anoMes = "2026-10",
        categoriaId = fatura, tipo = TipoTransacao.DESPESA, descricao = descricaoPagamentoFatura(1, "2026-10"),
        formaPagamento = FormaPagamento.DINHEIRO, pagaFaturaDoCartaoId = 1
    )
    val t6Futura = Transacao(
        id = 6, valorCentavos = 3_000, data = LocalDate.of(2099, 1, 10), anoMes = "2099-01",
        categoriaId = mercado, tipo = TipoTransacao.DESPESA, descricao = "Compra futura"
    )
    /** Despesa comum que a pessoa pôs na categoria "Fatura": não é pagamento de fatura. */
    val t7ComumNaCategoriaFatura = Transacao(
        id = 7, valorCentavos = 2_000, data = LocalDate.of(2026, 10, 8), anoMes = "2026-10",
        categoriaId = fatura, tipo = TipoTransacao.DESPESA, descricao = "Taxa do boleto"
    )

    val transacoes = listOf(
        t1Salario, t2Mercado, t3CartaoFaturaPaga, t4CartaoFaturaAberta,
        t5PagamentoDaFatura, t6Futura, t7ComumNaCategoriaFatura
    )
}

/**
 * Espera o fluxo chegar exatamente em [esperado]. Os StateFlow das telas passam por valores intermediários
 * (vazio, categoria ainda não carregada); se o tempo acabar, a falha mostra o último valor visto.
 */
internal suspend fun <T> Flow<T>.esperarPor(esperado: T) {
    var ultimo: Any? = "nenhum valor emitido"
    val chegou = withTimeoutOrNull(LIMITE_DE_ESPERA_MS) {
        first { ultimo = it; it == esperado }
        true
    }
    if (chegou == null) assertEquals(esperado, ultimo)
}

/**
 * Abre o banco de verdade (`AppDatabase.getInstance`), o mesmo que os ViewModels usam, num arquivo novo por teste,
 * e desfaz todo o estado global no fim, inclusive quando o teste falha.
 */
@OptIn(ExperimentalCoroutinesApi::class)
abstract class TesteComBancoDoApp {
    protected lateinit var app: Application
    protected lateinit var repo: Repositorios
    protected val mes get() = Conteiner.de(app).mes
    private val telas = ViewModelStore()
    private val coletas = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Before
    fun abrirBanco() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        app = ApplicationProvider.getApplicationContext()
        AppDatabase.destruirInstancia()
        app.getDatabasePath(AppDatabase.NOME_ARQUIVO_BANCO).parentFile?.listFiles()?.forEach { it.delete() }
        repo = Repositorios.de(app)
        // A carga das categorias padrão roda solta em segundo plano: sem esperar, ela disputa com o teste
        runBlocking { repo.categorias.listarCategorias().map { it.size }.esperarPor(9) }
    }

    @After
    fun desfazerEstadoGlobal() {
        try {
            coletas.cancel()
            telas.clear()
        } finally {
            AppDatabase.destruirInstancia()
            Dispatchers.resetMain()
        }
    }

    /** ViewModel criado como no app; é encerrado no fim do teste, antes de o banco fechar. */
    protected fun <T : ViewModel> tela(
        classe: Class<T>,
        fabrica: ViewModelProvider.Factory = ViewModelProvider.AndroidViewModelFactory(app)
    ): T = ViewModelProvider(telas, fabrica, MutableCreationExtras().apply { set(APPLICATION_KEY, app) })[classe]

    /** Mantém o fluxo ativo como a tela aberta faria (os StateFlow só andam com alguém coletando). */
    protected fun manterColetando(fluxo: Flow<*>) {
        coletas.launch { fluxo.collect {} }
    }

    protected suspend fun transacoesGravadas(): List<Transacao> = repo.lancamentos.listarTransacoes().first().sortedBy { it.id }

    /** Grava os dados comuns. Lazer e Salário já existem no banco novo; Mercado e Fatura são criadas aqui. */
    internal suspend fun gravarDadosComuns(): DadosComuns {
        val mercado = repo.categorias.salvarCategoria(Categoria(nome = "Mercado", tipo = TipoTransacao.DESPESA))
        val fatura = repo.categorias.salvarCategoria(Categoria(nome = "Fatura", tipo = TipoTransacao.DESPESA))
        val categorias = repo.categorias.listarCategorias().first()
        val dados = DadosComuns(
            mercado = mercado,
            lazer = categorias.single { it.nome == "Lazer" }.id,
            fatura = fatura,
            salario = categorias.single { it.nome == "Salário" }.id
        )
        repo.cartoes.salvarCartao(dados.cartao1)
        repo.cartoes.salvarCartao(dados.cartao2)
        dados.transacoes.forEach { repo.lancamentos.salvarTransacao(it) }
        return dados
    }
}
