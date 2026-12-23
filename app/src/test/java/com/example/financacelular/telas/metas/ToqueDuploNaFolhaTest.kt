package com.example.financacelular.telas.metas

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.financacelular.caracterizacao.TesteComBancoDoApp
import com.example.financacelular.dominio.modelo.Meta
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Dois toques antes de a folha sumir valem por um. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class ToqueDuploNaFolhaTest : TesteComBancoDoApp() {
    @get:Rule val regra = createComposeRule()
    private var nova by mutableStateOf(false)
    private var guardar by mutableStateOf(false)

    private fun abrirTela() {
        val metas = tela(MetaViewModel::class.java, MetaViewModel.Fabrica)
        manterColetando(metas.metas)
        regra.setContent { MetaScreen(metas, nova, { nova = false }, guardar, { guardar = false }, rememberLazyListState()) }
    }

    /** O banco responde em outra thread e a tela só recebe quando o teste a deixa trabalhar. */
    private fun esperarATela(oQue: String, condicao: () -> Boolean) {
        val limite = System.nanoTime() + 10_000_000_000L
        while (true) {
            regra.waitForIdle()
            if (condicao()) return
            if (System.nanoTime() > limite) throw AssertionError("não aconteceu: $oQue")
            Thread.sleep(10)
        }
    }

    /** Os dois cliques chegam no mesmo quadro, sem a tela se redesenhar entre eles. */
    private fun tocarDuasVezes(texto: String) {
        val clique = regra.onNode(hasText(texto) and hasClickAction()).fetchSemanticsNode().config[SemanticsActions.OnClick].action!!
        regra.runOnUiThread { clique(); clique() }
        regra.waitForIdle()
    }

    private fun noBanco(): List<Meta> = runBlocking { repo.planejamento.listarMetas().first() }

    /** O que está no banco depois da [primeira] gravação e de um tempo para a segunda, indevida, aparecer. */
    private fun gravadas(primeira: (List<Meta>) -> Boolean): List<Meta> {
        esperarATela("a primeira gravação") { primeira(noBanco()) }
        repeat(40) {
            regra.waitForIdle()
            Thread.sleep(10)
        }
        return noBanco()
    }

    @Test
    fun criarMeta() {
        abrirTela()
        nova = true
        regra.waitForIdle()
        regra.onAllNodes(hasSetTextAction())[0].performTextReplacement("10000")
        regra.onAllNodes(hasSetTextAction())[1].performTextReplacement("Viagem")

        tocarDuasVezes("Criar")

        assertEquals(listOf("Viagem"), gravadas { it.isNotEmpty() }.map { it.nome })
    }

    @Test
    fun guardarValor() {
        runBlocking { repo.planejamento.salvarMeta(Meta(id = 1, nome = "Viagem", valorAlvoCentavos = 100_000)) }
        abrirTela()
        guardar = true
        esperarATela("a folha abrir com a meta carregada") { !guardar }
        regra.onNodeWithText("+50").performClick()

        tocarDuasVezes("Guardar R$\u00a050,00")

        assertEquals(listOf(Meta(1, "Viagem", 100_000, 5_000)), gravadas { it.single().valorAtualCentavos > 0 })
    }
}
