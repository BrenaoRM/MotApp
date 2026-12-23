package com.example.financacelular.telas.boasvindas

import androidx.core.content.edit
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.MutableCreationExtras
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.financacelular.caracterizacao.TesteComBancoDoApp
import com.example.financacelular.caracterizacao.esperarPor
import com.example.financacelular.conteiner.Conteiner
import com.example.financacelular.data.AppDatabase
import com.example.financacelular.data.preferencias.ContaDrive
import com.example.financacelular.telas.deteccao.DeteccaoViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BoasVindasViewModelTest : TesteComBancoDoApp() {
    private val preferencias get() = Conteiner.de(app).preferencias
    private val lojas = mutableListOf<ViewModelStore>()

    /** Como a Activity cria: conta e banco são conferidos nessa hora. */
    private fun abrir(): BoasVindasViewModel {
        val loja = ViewModelStore().also { lojas += it }
        return ViewModelProvider(loja, BoasVindasViewModel.Fabrica, MutableCreationExtras().apply { set(APPLICATION_KEY, app) })[
            BoasVindasViewModel::class.java
        ]
    }

    @After
    fun limpar() {
        lojas.forEach { it.clear() }
        ContaDrive.prefs(app).edit(commit = true) { clear() }
    }

    @Test
    fun depoisDasBoasVindasVemADeteccaoESoEntaoOApp() = runBlocking {
        val viewModel = abrir()
        assertEquals(EtapaInicial.BOAS_VINDAS, viewModel.etapa.value)

        viewModel.concluir()
        viewModel.etapa.esperarPor(EtapaInicial.DETECCAO)

        DeteccaoViewModel(preferencias).dispensarDica()
        viewModel.etapa.esperarPor(EtapaInicial.APP)
    }

    @Test
    fun recriadoNoPassoDaDeteccaoVaiDiretoAoApp() = runBlocking {
        val anterior = abrir()
        anterior.definirNome("Ana")
        anterior.concluir()
        anterior.etapa.esperarPor(EtapaInicial.DETECCAO)

        val depois = abrir()

        assertEquals("o passo aparece uma vez; depois vale o cartão do Início", EtapaInicial.APP, depois.etapa.value)
        assertEquals("Ana", depois.nome.value)
    }

    @Test
    fun recriadoAntesDeConcluirContinuaNasBoasVindasComONome() {
        abrir().definirNome(" Ana ")

        val depois = abrir()

        assertEquals(EtapaInicial.BOAS_VINDAS, depois.etapa.value)
        assertEquals("Ana", depois.nome.value)
    }

    @Test
    fun comADicaJaDispensadaPulaODeteccao() = runBlocking {
        preferencias.dispensarDicaDeteccao()
        val viewModel = abrir()

        viewModel.concluir()

        viewModel.etapa.esperarPor(EtapaInicial.APP)
    }

    @Test
    fun comContaGravadaAbreNoAppEDesconectarNaoVoltaAsBoasVindas() {
        ContaDrive.prefs(app).edit(commit = true) { putString(ContaDrive.EMAIL, "a@example.com") }
        assertEquals(EtapaInicial.APP, abrir().etapa.value)

        ContaDrive.prefs(app).edit(commit = true) { remove(ContaDrive.EMAIL) }

        assertEquals(EtapaInicial.APP, abrir().etapa.value)
    }

    @Test
    fun preferenciasDeOutroAparelhoSemContaNemBancoVoltamAsBoasVindas() {
        preferencias.concluirBoasVindas()
        AppDatabase.destruirInstancia()
        app.getDatabasePath(AppDatabase.NOME_ARQUIVO_BANCO).parentFile?.listFiles()?.forEach { it.delete() }

        assertEquals(EtapaInicial.BOAS_VINDAS, abrir().etapa.value)
    }
}
