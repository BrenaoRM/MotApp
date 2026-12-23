package com.example.financacelular.telas.metas

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.financacelular.caracterizacao.TesteComBancoDoApp
import com.example.financacelular.caracterizacao.esperarPor
import com.example.financacelular.dominio.modelo.Meta
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith

/** O que a pessoa vê na lista de metas depois de cada ação. */
@RunWith(AndroidJUnit4::class)
class MetaViewModelTest : TesteComBancoDoApp() {
    private val metas by lazy { tela(MetaViewModel::class.java, MetaViewModel.Fabrica) }
    private val viagem = Meta(id = 1, nome = "Viagem", valorAlvoCentavos = 100_050)
    private val semErro: (String) -> Unit = { throw AssertionError(it) }

    private suspend fun criarViagem(): Meta {
        metas.criar("Viagem", 1_000.50, semErro)
        metas.metas.esperarPor(listOf(viagem))
        return viagem
    }

    @Test
    fun semMetasAListaFicaVaziaENaoCarregandoParaSempre() = runBlocking { metas.metas.esperarPor(emptyList()) }

    @Test
    fun metaSemNomeOuSemValorNaoEGravada() = runBlocking {
        metas.criar(" ", 10.0, semErro)
        metas.criar("Carro", 0.0, semErro)
        criarViagem()
        metas.atualizar(viagem.copy(nome = ""), semErro)
        metas.atualizar(viagem.copy(valorAlvoCentavos = 0), semErro)
        metas.adicionarValor(viagem, 1.0, semErro)
        metas.metas.esperarPor(listOf(viagem.copy(valorAtualCentavos = 100)))
    }

    @Test
    fun guardarSomaAoQueEstaGravadoMesmoComATelaAtrasada() = runBlocking {
        val naTela = criarViagem()
        metas.adicionarValor(naTela, 10.10, semErro)
        metas.adicionarValor(naTela, 20.20, semErro)
        metas.metas.esperarPor(listOf(viagem.copy(valorAtualCentavos = 3_030)))
    }

    @Test
    fun editarMantemOGuardadoEExcluirTiraSoAquela() = runBlocking {
        criarViagem()
        metas.adicionarValor(viagem, 10.0, semErro)
        val guardada = viagem.copy(valorAtualCentavos = 1_000)
        metas.metas.esperarPor(listOf(guardada))

        val editada = guardada.copy(nome = "Praia", valorAlvoCentavos = 50_000)
        metas.atualizar(editada, semErro)
        metas.metas.esperarPor(listOf(editada))

        metas.criar("Carro", 10.0, semErro)
        val carro = Meta(id = 2, nome = "Carro", valorAlvoCentavos = 1_000)
        metas.metas.esperarPor(listOf(carro, editada))
        metas.excluir(metas.metas.first()!!.last(), semErro)
        metas.metas.esperarPor(listOf(carro))
    }
}
