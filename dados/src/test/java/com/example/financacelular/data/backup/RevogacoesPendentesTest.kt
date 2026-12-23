package com.example.financacelular.data.backup

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.financacelular.data.preferencias.ContaDrive
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RevogacoesPendentesTest {
    private val app: Context = ApplicationProvider.getApplicationContext()
    private val prefs = ContaDrive.prefs(app)
    private val pendentes get() = prefs.getStringSet(ContaDrive.CONTAS_A_REVOGAR, null).orEmpty()
    private val pedidas = mutableListOf<String>()
    private var aoRevogar: (String) -> Boolean = { true }
    private val autorizacao = object : AutorizacaoDrive {
        override suspend fun pedir(context: Context, conta: String): AcessoDrive = error("não pede acesso")
        override fun lerConsentimento(activity: Activity, dados: Intent): AcessoDrive = error("não pede acesso")
        override suspend fun jaRetirada(conta: String): Boolean = error("não pergunta")
        override suspend fun revogar(conta: String): Boolean {
            pedidas += conta
            return aoRevogar(conta)
        }
    }
    private val revogacoes = RevogacoesPendentes(app, autorizacao)

    @After
    fun limpar() = prefs.edit(commit = true) { clear() }

    @Test
    fun oQueFalhaFicaNaListaESaiQuandoDerCerto() = runBlocking {
        aoRevogar = { it == "b@example.com" }
        revogacoes.revogarOuAdiar("a@example.com")
        revogacoes.revogarOuAdiar("b@example.com")
        assertEquals(setOf("a@example.com"), pendentes)

        revogacoes.tentarDeNovo()
        assertEquals("ainda sem rede", setOf("a@example.com"), pendentes)

        aoRevogar = { true }
        revogacoes.tentarDeNovo()
        assertEquals(emptySet<String>(), pendentes)
    }

    @Test
    fun aContaConectadaNuncaPerdeAPermissao() = runBlocking {
        revogacoes.adiar("a@example.com")
        prefs.edit(commit = true) { putString(ContaDrive.EMAIL, "A@example.com") }

        revogacoes.tentarDeNovo()

        assertEquals(emptyList<String>(), pedidas)
        assertEquals(emptySet<String>(), pendentes)
    }

    @Test
    fun contaAdotadaDuranteOLacoNaoERevogada() = runBlocking {
        revogacoes.adiar("a@example.com")
        revogacoes.adiar("b@example.com")
        // A primeira ainda está sendo revogada quando a pessoa conecta a outra
        aoRevogar = { emCurso ->
            (pendentes - emCurso).forEach(revogacoes::tirarDaLista)
            true
        }

        revogacoes.tentarDeNovo()

        assertEquals(1, pedidas.size)
        assertEquals(emptySet<String>(), pendentes)
    }

    @Test
    fun oTokenPrecisaSerDaContaPedida() {
        assertTrue(contaConfere("Ana@googlemail.com ", "ana@gmail.com"))
        assertFalse(contaConfere("bia@gmail.com", "ana@gmail.com"))
        assertTrue("sem saber de quem é, vale a conta do pedido", contaConfere(null, "ana@gmail.com"))
    }
}
