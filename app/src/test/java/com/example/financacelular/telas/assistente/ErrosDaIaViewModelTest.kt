package com.example.financacelular.telas.assistente

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.financacelular.ia.conversa.ErroDaIa
import com.example.financacelular.ia.conversa.ErrosDaIa
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class ErrosDaIaViewModelTest {
    @get:Rule val pasta = TemporaryFolder()

    @Before fun antes() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun depois() = Dispatchers.resetMain()

    @Test
    fun mostraDoMaisNovoParaOMaisAntigoEApagarEsvaziaOArquivo() = runBlocking {
        val erros = ErrosDaIa(File(pasta.root, "erros.jsonl"))
        listOf("primeira", "segunda").forEach { erros.guardar(ErroDaIa(it, "r", emptyList(), emptyList())) }
        val viewModel = ErrosDaIaViewModel(ler = erros::listar, apagar = erros::apagar)
        assertNull("ainda lendo: a tela não diz que está vazia", viewModel.erros)

        viewModel.carregar()
        withTimeout(10_000) { while (viewModel.erros == null) delay(20) }
        assertEquals(listOf("segunda", "primeira"), viewModel.erros?.map { it.pergunta })

        viewModel.apagarTudo()
        assertEquals(emptyList<ErroDaIa>(), viewModel.erros)
        assertEquals(emptyList<ErroDaIa>(), erros.listar())
    }
}
