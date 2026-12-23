package com.example.financacelular.telas.importar

import android.app.Application
import android.net.Uri
import android.os.Bundle
import android.os.Parcel
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.financacelular.data.AppDatabase
import com.example.financacelular.data.repositorios.Repositorios
import com.example.financacelular.dominio.importacao.Aviso
import com.example.financacelular.dominio.importacao.ModeloFalso
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.TipoTransacao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.Serializable

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class ImportarExtratoViewModelTest {
    private lateinit var app: Application
    private lateinit var banco: AppDatabase
    private lateinit var repo: Repositorios
    private var alimentacao = 0L
    private var outros = 0L

    private val pessoa = "Transferência enviada pelo Pix - FULANO DE TAL - •••.123.456-•• - BANCO X (0001) Agência: 1 Conta: 1-2"

    @Before
    fun abrir() = runBlocking {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        app = ApplicationProvider.getApplicationContext()
        banco = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).allowMainThreadQueries().build()
        repo = Repositorios(banco)
        alimentacao = repo.categorias.salvarCategoria(Categoria(nome = "Alimentação", tipo = TipoTransacao.DESPESA))
        outros = repo.categorias.salvarCategoria(Categoria(nome = "Outros", tipo = TipoTransacao.DESPESA))
        Unit
    }

    @After
    fun fechar() {
        banco.close()
        Dispatchers.resetMain()
    }

    private fun arquivo(conteudo: String): Uri {
        val f = File.createTempFile("extrato", ".csv", app.cacheDir)
        f.writeText(conteudo, Charsets.UTF_8)
        return Uri.fromFile(f)
    }

    private val csv = """
        Data,Valor,Identificador,Descrição
        06/11/2026,-4.00,id-1,Compra no débito - PADARIA X
        07/11/2026,-40.00,id-2,$pessoa
        08/11/2026,-800.00,id-3,Aplicação RDB
    """.trimIndent()

    private fun viewModel(uri: Uri, salvo: SavedStateHandle = SavedStateHandle(mapOf("uri" to uri.toString()))) = ImportarExtratoViewModel(
        salvo,
        repo,
        { ModeloFalso.modelo },
        app.contentResolver::openInputStream
    )

    private suspend fun ImportarExtratoViewModel.revisao(): EstadoImportacao.Revisao = withTimeout(20_000) {
        estado.first { it is EstadoImportacao.Revisao && !it.salvando } as EstadoImportacao.Revisao
    }

    @Test fun carregaEMostraRevisao() = runBlocking {
        val vm = viewModel(arquivo(csv))
        val r = vm.revisao()
        assertEquals(3, r.itens.size)
        assertEquals(alimentacao, r.itens[0].categoriaId)
        assertTrue(r.itens[0].marcado)
        assertTrue(r.itens[2].sugestao.bloqueada)
        assertFalse(r.itens[2].marcado)
        assertEquals(2, r.categorias.size)
        assertEquals(2, r.selecionadas)
    }

    @Test fun arquivoInvalidoMostraMensagem() = runBlocking {
        val vm = viewModel(arquivo("isto,nao,e,extrato\n1,2,3,4"))
        val e = withTimeout(20_000) { vm.estado.first { it is EstadoImportacao.Erro } } as EstadoImportacao.Erro
        assertEquals("Formatação do arquivo CSV inválida", e.mensagem)
        val vm2 = viewModel(Uri.fromFile(File(app.cacheDir, "nao-existe.csv")))
        val e2 = withTimeout(20_000) { vm2.estado.first { it is EstadoImportacao.Erro } } as EstadoImportacao.Erro
        assertEquals("Não foi possível ler o arquivo", e2.mensagem)
    }

    @Test fun alterarCategoriaMarcaAlterada() = runBlocking {
        val vm = viewModel(arquivo(csv))
        vm.revisao()
        vm.escolherCategoria(0, outros)
        val item = vm.revisao().itens[0]
        assertEquals(outros, item.categoriaId)
        assertTrue(item.categoriaAlterada)
    }

    /** O que sobra quando o Android encerra o processo: só o que passa por um Parcel. */
    private fun SavedStateHandle.aposOProcessoMorrer(): SavedStateHandle {
        val guardado = Bundle()
        keys().forEach { guardado.putSerializable(it, get<Serializable>(it)) }
        val parcel = Parcel.obtain()
        try {
            parcel.writeBundle(guardado)
            parcel.setDataPosition(0)
            val lido = parcel.readBundle(javaClass.classLoader)!!
            @Suppress("DEPRECATION")
            return SavedStateHandle(lido.keySet().associateWith { lido.get(it) })
        } finally {
            parcel.recycle()
        }
    }

    @Test fun marcacoesECategoriasVoltamDepoisDeOProcessoMorrer() = runBlocking {
        val uri = arquivo(csv)
        val salvo = SavedStateHandle(mapOf("uri" to uri.toString()))
        val vm = viewModel(uri, salvo)
        vm.revisao()
        vm.escolherCategoria(0, outros)
        vm.alternar(1)

        val itens = viewModel(uri, salvo.aposOProcessoMorrer()).revisao().itens

        assertEquals(Triple(outros, true, true), itens[0].run { Triple(categoriaId, categoriaAlterada, marcado) })
        assertFalse(itens[1].marcado)
        assertFalse(itens[1].categoriaAlterada)
    }

    @Test fun botaoDesabilitadoSeLinhaSemCategoria() = runBlocking {
        val vm = viewModel(arquivo(csv))
        val r = vm.revisao()
        assertTrue(r.podeSalvar)
        // desmarcando tudo (M = 0) o botão fica desabilitado
        vm.alternar(0)
        vm.alternar(1)
        val vazio = vm.revisao()
        assertEquals(0, vazio.selecionadas)
        assertFalse(vazio.podeSalvar)
    }

    @Test fun semCategoriaDesabilitaSalvar() = runBlocking {
        val sem = banco.categoriaDao().listarTodasSync()
        sem.forEach { banco.categoriaDao().excluir(it) }
        val vm = viewModel(arquivo(csv))
        val r = vm.revisao()
        assertTrue(r.itens[0].marcado)
        assertEquals(null, r.itens[0].categoriaId)
        assertFalse(r.podeSalvar)
    }

    @Test fun salvarDuasVezesInsereUmaVez() = runBlocking {
        val vm = viewModel(arquivo(csv))
        vm.revisao()
        vm.salvar()
        vm.salvar()
        val c = withTimeout(20_000) { vm.estado.first { it is EstadoImportacao.Concluido } } as EstadoImportacao.Concluido
        vm.salvar()
        assertEquals(2, c.quantidade)
        assertEquals(2, repo.lancamentos.listarTransacoes().first().size)
    }

    @Test fun minhaContaRecalculaSugestoes() = runBlocking {
        val vm = viewModel(arquivo(csv))
        vm.revisao()
        vm.alternar(0) // edição do usuário preservada
        vm.escolherCategoria(0, outros)
        vm.marcarMinhaConta(1, true)
        val r = withTimeout(20_000) {
            vm.estado.first { it is EstadoImportacao.Revisao && it.itens[1].sugestao.aviso == Aviso.MINHA_CONTA } as EstadoImportacao.Revisao
        }
        assertFalse(r.itens[1].marcado)
        assertFalse(r.itens[0].marcado)
        assertEquals(outros, r.itens[0].categoriaId)
        assertTrue(r.itens[0].categoriaAlterada)
        vm.marcarMinhaConta(1, false)
        val r2 = withTimeout(20_000) {
            vm.estado.first { it is EstadoImportacao.Revisao && it.itens[1].sugestao.aviso != Aviso.MINHA_CONTA } as EstadoImportacao.Revisao
        }
        assertTrue(r2.itens[1].marcado)
    }

    /** Main só avança quando o teste manda: a retomada do recálculo fica pendente e as edições chegam "durante" ele. */
    private val agendador = TestCoroutineScheduler()

    private fun retomarNaMainSoSobDemanda() = Dispatchers.setMain(StandardTestDispatcher(agendador))

    private suspend fun ImportarExtratoViewModel.aposRecalculo(): EstadoImportacao.Revisao = withTimeout(20_000) {
        while ((estado.value as? EstadoImportacao.Revisao)?.recalculando != false) {
            agendador.advanceUntilIdle()
            delay(10)
        }
        estado.value as EstadoImportacao.Revisao
    }

    @Test fun salvarIgnoradoDuranteRecalculo() = runBlocking {
        val vm = viewModel(arquivo(csv))
        vm.revisao()
        retomarNaMainSoSobDemanda()
        vm.marcarMinhaConta(1, true)
        assertTrue((vm.estado.value as EstadoImportacao.Revisao).recalculando)
        assertFalse((vm.estado.value as EstadoImportacao.Revisao).podeSalvar)
        vm.salvar()
        val r = vm.aposRecalculo()
        assertTrue(vm.estado.value is EstadoImportacao.Revisao)
        assertEquals(0, repo.lancamentos.listarTransacoes().first().size)
        assertEquals(Aviso.MINHA_CONTA, r.itens[1].sugestao.aviso)
        assertFalse(r.itens[1].marcado)
        assertTrue(r.podeSalvar)
    }

    @Test fun edicaoDuranteRecalculoIgnorada() = runBlocking {
        val vm = viewModel(arquivo(csv))
        vm.revisao()
        retomarNaMainSoSobDemanda()
        vm.marcarMinhaConta(1, true)
        vm.alternar(0)
        vm.escolherCategoria(0, outros)
        vm.marcarMinhaConta(1, false)
        val r = vm.aposRecalculo()
        assertTrue(r.itens[0].marcado)
        assertEquals(alimentacao, r.itens[0].categoriaId)
        assertFalse(r.itens[0].categoriaAlterada)
        assertEquals(Aviso.MINHA_CONTA, r.itens[1].sugestao.aviso)
    }

    @Test fun identificadorRepetidoNaoQuebraEContaIgnorada() = runBlocking {
        val vm = viewModel(arquivo(csv + "\n09/11/2026,-5.00,id-1,Compra no débito - PADARIA X"))
        val r = vm.revisao()
        assertEquals(3, r.itens.size)
        assertEquals(1, r.linhasIgnoradas)
    }

    @Test fun arquivoGrandeDemaisMostraErro() = runBlocking {
        val f = File.createTempFile("grande", ".csv", app.cacheDir)
        f.outputStream().use { o -> val b = ByteArray(1024 * 1024); repeat(6) { o.write(b) } }
        val vm = viewModel(Uri.fromFile(f))
        val e = withTimeout(20_000) { vm.estado.first { it is EstadoImportacao.Erro } } as EstadoImportacao.Erro
        assertEquals("Não foi possível ler o arquivo", e.mensagem)
    }

    @Test fun linhasInvalidasSaoContadas() = runBlocking {
        val vm = viewModel(arquivo(csv + "\n99/99/2026,-5.00,id-9,Compra no débito - LOJA"))
        val r = vm.revisao()
        assertEquals(3, r.itens.size)
        assertEquals(1, r.linhasIgnoradas)
    }

    private val csvReceitas = """
        Data,Valor,Identificador,Descrição
        06/11/2026,10.00,r-1,Transferência Recebida pelo Pix - BELTRANO SILVA - •••.222.333-•• - BANCO X (0001) Agência: 1 Conta: 1-2
        07/11/2026,20.00,r-2,Transferência Recebida pelo Pix - CICLANO SOUZA - •••.444.555-•• - BANCO X (0001) Agência: 1 Conta: 3-4
    """.trimIndent()

    @Test fun criarCategoriaSelecionaNaLinhaEFicaDisponivel() = runBlocking {
        val vm = viewModel(arquivo(csvReceitas))
        assertEquals(TipoTransacao.RECEITA, vm.revisao().itens[0].sugestao.tipo)
        vm.criarCategoria(0, "  Reembolso ")
        val r = withTimeout(20_000) {
            vm.estado.first { it is EstadoImportacao.Revisao && it.categorias.any { c -> c.nome == "Reembolso" } } as EstadoImportacao.Revisao
        }
        val nova = r.categorias.first { it.nome == "Reembolso" }
        assertEquals(TipoTransacao.RECEITA, nova.tipo)
        assertEquals(nova.id, r.itens[0].categoriaId)
        assertTrue(r.itens[0].categoriaAlterada)
        vm.escolherCategoria(1, nova.id)
        assertEquals(nova.id, vm.revisao().itens[1].categoriaId)
    }

    @Test fun criarCategoriaIgnoradaDuranteRecalculo() = runBlocking {
        val vm = viewModel(arquivo(csv))
        vm.revisao()
        retomarNaMainSoSobDemanda()
        vm.marcarMinhaConta(1, true)
        vm.criarCategoria(0, "Reembolso")
        val r = vm.aposRecalculo()
        assertFalse(r.categorias.any { it.nome == "Reembolso" })
        assertFalse(banco.categoriaDao().listarTodasSync().any { it.nome == "Reembolso" })
        vm.criarCategoria(0, "   ")
        assertEquals(2, banco.categoriaDao().listarTodasSync().size)
    }
}
