package com.example.financacelular.telas.lancamento

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.financacelular.design.componentes.LocalMensagem
import com.example.financacelular.design.componentes.Mensageiro
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate

/** Editar um lançamento pede o valor, como a Nova Transação: zerado ou vazio, avisa e não salva. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class EditarSemValorTest {
    @get:Rule val regra = createComposeRule()
    private val avisos = mutableListOf<Pair<String, Boolean>>()
    private val salvos = mutableListOf<Transacao>()

    private fun salvarComValor(digitos: String) {
        val original = Transacao(
            id = 1, tipo = TipoTransacao.DESPESA, valorCentavos = 3_000, categoriaId = 1,
            descricao = "Cinema", data = LocalDate.of(2026, 12, 10)
        )
        regra.setContent {
            CompositionLocalProvider(LocalMensagem provides Mensageiro { texto, erro -> avisos += texto to erro }) {
                BottomSheetEditarTransacao(
                    transacao = original,
                    categorias = listOf(Categoria(id = 1, nome = "Lazer", tipo = TipoTransacao.DESPESA)),
                    onDismiss = {},
                    onSalvar = { salvos += it },
                    onExcluir = {}
                )
            }
        }
        regra.onAllNodes(hasSetTextAction())[0].performTextReplacement(digitos)
        regra.onNodeWithText("Salvar").performSemanticsAction(SemanticsActions.OnClick)
        regra.waitForIdle()
    }

    @Test
    fun valorZeradoAvisaENaoSalva() {
        salvarComValor("000")
        assertEquals(listOf("Informe o valor" to true) to emptyList<Transacao>(), avisos to salvos)
    }

    @Test
    fun valorVazioAvisaENaoSalva() {
        salvarComValor("")
        assertEquals(listOf("Informe o valor" to true) to emptyList<Transacao>(), avisos to salvos)
    }

    @Test
    fun umCentavoSalva() {
        salvarComValor("1")
        assertEquals(emptyList<Pair<String, Boolean>>() to listOf(1L), avisos to salvos.map { it.valorCentavos })
    }
}
