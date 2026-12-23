package com.example.financacelular.data.backup

import android.content.SharedPreferences
import android.database.sqlite.SQLiteDatabase
import androidx.core.content.edit
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.financacelular.caracterizacao.TesteComBancoDoApp
import com.example.financacelular.data.AppDatabase
import com.example.financacelular.data.FinancaRepository
import com.example.financacelular.data.preferencias.ContaDrive
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.TipoTransacao
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Restauro interrompido em cada ponto: os arquivos e a marca são montados como o processo morto os deixaria.
 * O e-mail e o banco têm de combinar sempre, porque o backup automático envia um para a conta do outro.
 */
@RunWith(AndroidJUnit4::class)
class RestauroInterrompidoTest : TesteComBancoDoApp() {
    private val antiga = "a@example.com"
    private val nova = "b@example.com"
    private val banco get() = app.getDatabasePath(AppDatabase.NOME_ARQUIVO_BANCO)
    private val bak get() = File(banco.absolutePath + ".bak")
    private val novo get() = File(banco.absolutePath + ".novo")
    private val prefs get() = ContaDrive.prefs(app)
    private val aRevogar get() = prefs.getStringSet(ContaDrive.CONTAS_A_REVOGAR, null).orEmpty()

    @Before
    fun preparar() {
        prefs.edit(commit = true) { putString(ContaDrive.EMAIL, antiga) }
        runBlocking { repo.salvarCategoria(Categoria(nome = "SoNoAparelho", tipo = TipoTransacao.DESPESA)) }
    }

    @After
    fun limpar() {
        prefs.edit(commit = true) { clear() }
        bak.deleteRecursively()
    }

    private fun nomes() = runBlocking {
        AppDatabase.getInstance(app).categoriaDao().listarTodasSync().map { it.nome }
    }

    private fun fecharTudo() {
        FinancaRepository.destruirInstancia()
        AppDatabase.destruirInstancia()
    }

    private fun backupDaNuvem(): File {
        val origem = Room.databaseBuilder(app, AppDatabase::class.java, "origem.db").build()
        runBlocking { origem.categoriaDao().inserir(Categoria(nome = "SoNoBackup", tipo = TipoTransacao.DESPESA)) }
        origem.close()
        return app.getDatabasePath("origem.db").copyTo(File(app.cacheDir, "baixado.db"), overwrite = true)
    }

    private fun marcar(etapa: String?, conta: String?) = prefs.edit(commit = true) {
        putBoolean(ContaDrive.RESTAURO_PENDENTE, true)
        etapa?.let { putString(ContaDrive.RESTAURO_ETAPA, it) }
        conta?.let { putString(ContaDrive.RESTAURO_CONTA, it) }
    }

    /** Duas vezes: abrir de novo depois de concluir não pode mudar nada. */
    private fun abrirOApp() = repeat(2) {
        RestauroBanco.concluirPendente(app)
        fecharTudo()
    }

    private fun assertDadosAntigosNaContaAntiga() {
        assertTrue("dados do aparelho", nomes().contains("SoNoAparelho"))
        assertEquals(antiga, ContaDrive.email(app))
        assertSemRestos()
    }

    private fun assertDadosDoBackupNaContaNova() {
        assertTrue("dados do backup", nomes().contains("SoNoBackup"))
        assertEquals(nova, ContaDrive.email(app))
        assertEquals(setOf(antiga), aRevogar)
        assertSemRestos()
    }

    private fun assertSemRestos() {
        assertFalse("pendente", RestauroBanco.temPendente(app))
        assertFalse(".bak", bak.exists())
        assertFalse(".novo", novo.exists())
        assertFalse("conta de destino", prefs.contains(ContaDrive.RESTAURO_CONTA))
        assertFalse("etapa", prefs.contains(ContaDrive.RESTAURO_ETAPA))
    }

    // --- 1.2 ---

    @Test
    fun paradoDepoisDaTrocaAbreComAContaDoBackup() {
        prefs.edit(commit = true) { putStringSet(ContaDrive.CONTAS_A_REVOGAR, setOf(nova)) }
        assertEquals(RestauroBanco.Resultado.OK, RestauroBanco.restaurar(app, backupDaNuvem(), nova))
        assertEquals("a conta só muda com o banco aberto", antiga, ContaDrive.email(app))

        abrirOApp()

        assertDadosDoBackupNaContaNova()
        assertTrue(prefs.contains(ContaDrive.ULTIMA_DATA_BACKUP))
    }

    @Test
    fun contaEMarcaSaoGravadasJuntasAntesDeMexerNosArquivos() {
        val vistos = mutableListOf<String>()
        val ouvinte = SharedPreferences.OnSharedPreferenceChangeListener { p, chave ->
            if (chave == ContaDrive.RESTAURO_PENDENTE && p.getBoolean(chave, false)) {
                vistos += "conta=${p.getString(ContaDrive.RESTAURO_CONTA, null)} " +
                    "etapa=${p.contains(ContaDrive.RESTAURO_ETAPA)} banco=${banco.exists()} bak=${bak.exists()}"
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(ouvinte)
        RestauroBanco.restaurar(app, backupDaNuvem(), nova)
        prefs.unregisterOnSharedPreferenceChangeListener(ouvinte)

        assertEquals(listOf("conta=$nova etapa=true banco=true bak=false"), vistos)
    }

    @Test
    fun paradoAntesDeApagarOBakTerminaDeApagar() {
        val baixado = backupDaNuvem()
        fecharTudo()
        banco.copyTo(bak)
        baixado.copyTo(banco, overwrite = true)
        prefs.edit(commit = true) {
            putString(ContaDrive.EMAIL, nova)
            putStringSet(ContaDrive.CONTAS_A_REVOGAR, setOf(antiga))
            putString(ContaDrive.RESTAURO_ETAPA, "concluido")
        }

        abrirOApp()

        assertDadosDoBackupNaContaNova()
    }

    // --- 1.3 ---

    @Test
    fun paradoEntreAsDuasTrocasDevolveOsDadosAntigos() {
        val baixado = backupDaNuvem()
        fecharTudo()
        baixado.copyTo(novo)
        assertTrue(banco.renameTo(bak))
        marcar("trocando", nova)

        abrirOApp()

        assertDadosAntigosNaContaAntiga()
    }

    @Test
    fun paradoEntreAsDuasTrocasSemOArquivoNovoDevolveOsDadosAntigos() {
        fecharTudo()
        assertTrue(banco.renameTo(bak))
        marcar("trocando", nova)

        abrirOApp()

        assertDadosAntigosNaContaAntiga()
    }

    @Test
    fun paradoAntesDeTocarNosArquivosNadaMuda() {
        val baixado = backupDaNuvem()
        fecharTudo()
        baixado.copyTo(novo)
        marcar("trocando", nova)

        abrirOApp()

        assertDadosAntigosNaContaAntiga()
    }

    @Test
    fun paradoAntesDeTocarNosArquivosESemOArquivoNovoNadaMuda() {
        fecharTudo()
        marcar("trocando", nova)

        abrirOApp()

        assertDadosAntigosNaContaAntiga()
    }

    @Test
    fun paradoComOBakCopiadoEOBancoAindaNoLugarNadaMuda() {
        val baixado = backupDaNuvem()
        fecharTudo()
        baixado.copyTo(novo)
        banco.copyTo(bak)
        marcar("trocando", nova)

        abrirOApp()

        assertDadosAntigosNaContaAntiga()
    }

    @Test
    fun trocaFeitaEProcessoMortoAplicaAConta() {
        val baixado = backupDaNuvem()
        fecharTudo()
        assertTrue(banco.renameTo(bak))
        baixado.copyTo(banco)
        marcar("trocando", nova)

        abrirOApp()

        assertDadosDoBackupNaContaNova()
    }

    // --- marca antiga, deixada pela 1.33 (sem etapa nem conta) ---

    @Test
    fun marcaAntigaComATrocaFeitaMantemAContaGravada() {
        val baixado = backupDaNuvem()
        fecharTudo()
        assertTrue(banco.renameTo(bak))
        baixado.copyTo(banco)
        marcar(null, null)

        abrirOApp()

        assertTrue(nomes().contains("SoNoBackup"))
        assertEquals(antiga, ContaDrive.email(app))
        assertSemRestos()
    }

    @Test
    fun marcaAntigaParadaAoDesfazerDevolveOsDadosEDesconecta() {
        fecharTudo()
        assertTrue(banco.renameTo(bak))
        marcar(null, null)

        abrirOApp()

        assertTrue(nomes().contains("SoNoAparelho"))
        assertEquals("", ContaDrive.email(app))
        assertTrue(prefs.getBoolean(ContaDrive.RESTAURO_REVERTIDO, false))
        assertSemRestos()
    }

    // --- o Room (ou a verificação) recusa o banco restaurado ---

    private fun assertRecusado() {
        assertTrue(nomes().contains("SoNoAparelho"))
        assertEquals("", ContaDrive.email(app))
        assertEquals(setOf(antiga, nova), aRevogar)
        assertTrue(prefs.getBoolean(ContaDrive.RESTAURO_REVERTIDO, false))
        assertSemRestos()
    }

    @Test
    fun roomRecusaDevolveOsDadosEDesconectaAsDuasContas() {
        val estranho = File(app.cacheDir, "estranho.db")
        SQLiteDatabase.openOrCreateDatabase(estranho, null).use {
            it.execSQL("CREATE TABLE outra_coisa (id INTEGER PRIMARY KEY)")
            it.version = 13
        }
        assertEquals(RestauroBanco.Resultado.OK, RestauroBanco.restaurar(app, estranho, nova))

        abrirOApp()

        assertRecusado()
    }

    @Test
    fun restauradoQueSeDanificouDepoisDaTrocaNaoViraUmBancoVazio() {
        fecharTudo()
        assertTrue(banco.renameTo(bak))
        banco.writeText("danificado ".repeat(400))
        marcar("trocando", nova)

        abrirOApp()

        assertRecusado()
        assertFalse("o banco que vale está bom", prefs.getBoolean(ContaDrive.BANCO_CORROMPIDO, false))
    }

    @Test
    fun paradoAoDesfazerARecusaTerminaDeDesconectar() {
        fecharTudo()
        marcar("recusado", nova)

        abrirOApp()

        assertRecusado()
    }

    // --- falha sem processo morto ---

    @Test
    fun falhaNaTrocaNaoMudaNada() {
        // .bak que não dá para apagar nem substituir
        File(bak, "ocupado").apply { parentFile?.mkdirs() }.writeText("x")

        assertEquals(RestauroBanco.Resultado.FALHOU, RestauroBanco.restaurar(app, backupDaNuvem(), nova))
        bak.deleteRecursively()

        assertDadosAntigosNaContaAntiga()
    }

    @Test
    fun segundoRestauroConcluiOPrimeiroAntes() {
        assertEquals(RestauroBanco.Resultado.OK, RestauroBanco.restaurar(app, backupDaNuvem(), nova))
        val lixo = File(app.cacheDir, "lixo.db").apply { writeText("nada") }
        assertEquals(RestauroBanco.Resultado.INVALIDO, RestauroBanco.restaurar(app, lixo, "c@example.com"))

        assertDadosDoBackupNaContaNova()
    }
}
