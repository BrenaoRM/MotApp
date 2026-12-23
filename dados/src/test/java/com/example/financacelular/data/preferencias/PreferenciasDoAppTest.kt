package com.example.financacelular.data.preferencias

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.financacelular.dominio.modelo.TemaPreferencia
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Arquivo e chaves escritos por extenso: são os que já estão gravados nos aparelhos. */
@RunWith(AndroidJUnit4::class)
class PreferenciasDoAppTest {
    private val app: Context = ApplicationProvider.getApplicationContext()
    private val arquivo: SharedPreferences = app.getSharedPreferences("financacelular_prefs", Context.MODE_PRIVATE)

    @Before
    fun limpar() = arquivo.edit(commit = true) { clear() }

    @Test
    fun leOQueAsVersoesAnterioresGravaram() {
        arquivo.edit(commit = true) {
            putString("tema", "CLARO")
            putString("nome_utilizador", "Ana")
            putBoolean("dica_deteccao_dispensada", true)
            putStringSet("deteccao_bancos_ativos", setOf("com.itau"))
            putBoolean("permissao_pedida_CALENDARIO", true)
        }

        val preferencias = PreferenciasDoApp(app)

        assertEquals(TemaPreferencia.CLARO, preferencias.tema.value)
        assertEquals("Ana", preferencias.nome.value)
        assertTrue(preferencias.dicaDeteccaoDispensada.value)
        assertEquals(setOf("com.itau"), preferencias.bancosAtivos.value)
        assertTrue(preferencias.permissaoJaPedida("CALENDARIO"))
        assertFalse(preferencias.permissaoJaPedida("NOTIFICACOES"))
    }

    @Test
    fun gravaNasMesmasChaves() {
        val preferencias = PreferenciasDoApp(app)

        preferencias.definirTema(TemaPreferencia.ESCURO)
        preferencias.definirNome("  Ana ")
        preferencias.concluirBoasVindas()
        preferencias.dispensarDicaDeteccao()
        preferencias.definirBancoAtivo("com.itau", true)
        preferencias.definirBancoAtivo("com.picpay", true)
        preferencias.definirBancoAtivo("com.itau", false)
        preferencias.marcarPermissaoPedida("NOTIFICACOES")

        assertEquals(
            mapOf(
                "tema" to "ESCURO",
                "nome_utilizador" to "Ana",
                "completou_boas_vindas" to true,
                "dica_deteccao_dispensada" to true,
                "deteccao_bancos_ativos" to setOf("com.picpay"),
                "permissao_pedida_NOTIFICACOES" to true
            ),
            arquivo.all
        )
        assertEquals("Ana", preferencias.nome.value)
        assertEquals(setOf("com.picpay"), preferencias.bancosAtivos.value)
    }

    @Test
    fun temaAntigoViraEscuroEDesconhecidoSegueOSistema() {
        fun temaCom(gravado: String): TemaPreferencia {
            arquivo.edit(commit = true) { putString("tema", gravado) }
            return PreferenciasDoApp(app).tema.value
        }

        assertEquals(TemaPreferencia.ESCURO, temaCom("AMOLED"))
        assertEquals(TemaPreferencia.SISTEMA, temaCom("SEPIA"))
    }

    @Test
    fun boasVindasGravadasSoValemComContaOuBanco() {
        arquivo.edit(commit = true) { putBoolean("completou_boas_vindas", true) }
        val preferencias = PreferenciasDoApp(app)

        preferencias.conferirBoasVindas(temConta = false, temBanco = false)
        assertFalse(preferencias.boasVindasConcluidas.value)
        assertTrue("o que estava gravado fica", arquivo.getBoolean("completou_boas_vindas", false))

        preferencias.conferirBoasVindas(temConta = false, temBanco = true)
        assertTrue(preferencias.boasVindasConcluidas.value)
    }

    @Test
    fun contaConectadaConcluiAsBoasVindasEFicaGravado() {
        val preferencias = PreferenciasDoApp(app)

        preferencias.conferirBoasVindas(temConta = true, temBanco = false)

        assertTrue(preferencias.boasVindasConcluidas.value)
        assertTrue(arquivo.getBoolean("completou_boas_vindas", false))
    }

    @Test
    fun bancoSozinhoNaoConcluiAsBoasVindas() {
        val preferencias = PreferenciasDoApp(app)

        preferencias.conferirBoasVindas(temConta = false, temBanco = true)

        assertFalse(preferencias.boasVindasConcluidas.value)
    }
}
