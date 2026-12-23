package com.example.financacelular.caracterizacao

import android.database.sqlite.SQLiteDatabase
import androidx.core.content.edit
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.financacelular.data.AppDatabase
import com.example.financacelular.data.backup.RestauroBanco
import com.example.financacelular.data.preferencias.ContaDrive
import com.example.financacelular.data.repositorios.Repositorios
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.FormaPagamento
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate

/** C13 e C14: backup de versão antiga é migrado; backup que o Room recusa devolve o banco do aparelho. */
@RunWith(AndroidJUnit4::class)
class RestauroDeVersaoAntigaTest : TesteComBancoDoApp() {
    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java)

    private val bak get() = File(app.getDatabasePath(AppDatabase.NOME_ARQUIVO_BANCO).absolutePath + ".bak")

    @After
    fun limparConta() {
        ContaDrive.prefs(app).edit(commit = true) { clear() }
    }

    /** O repositório sobre o banco que estiver valendo agora (o de antes do restauro foi fechado). */
    private fun repoAtual() = Repositorios.de(app)

    @Test
    fun backupDoSchema8ERestauradoEMigradoAteAVersaoAtual() = runBlocking {
        repo.categorias.salvarCategoria(Categoria(nome = "SoNoAparelho", tipo = TipoTransacao.DESPESA))
        // Caminho completo pelo mesmo motivo de MigracaoBancoTest
        val antigo = app.getDatabasePath("backup-schema-8.db")
        helper.createDatabase(antigo.absolutePath, 8).apply {
            execSQL("INSERT INTO categorias (id, nome, tipo) VALUES (1, 'Mercado', 'DESPESA')")
            execSQL(
                "INSERT INTO transacoes (id, valor, data, categoriaId, tipo, descricao, formaPagamento, anoMes, numeroParcela, totalParcelas) " +
                    "VALUES (1, 50.0, '2026-10-06', 1, 'DESPESA', 'Pão', 'DEBITO', '2026-10', 1, 1)"
            )
            close()
        }
        val baixado = antigo.copyTo(File(app.cacheDir, "baixado.db"), overwrite = true)

        assertEquals(RestauroBanco.Resultado.OK, RestauroBanco.restaurar(app, baixado))
        assertTrue(RestauroBanco.temPendente(app))
        assertTrue(bak.exists())
        RestauroBanco.concluirPendente(app)

        assertEquals(20, AppDatabase.getInstance(app).openHelper.readableDatabase.version)
        assertEquals(
            listOf(
                Transacao(
                    id = 1, valorCentavos = 5_000, data = LocalDate.of(2026, 10, 6), anoMes = "2026-10", categoriaId = 1,
                    tipo = TipoTransacao.DESPESA, descricao = "Pão", formaPagamento = FormaPagamento.DEBITO
                )
            ),
            repoAtual().lancamentos.listarTransacoes().first()
        )
        // Mercado veio do backup; as outras três são criadas pela migração 18 -> 19
        assertEquals(
            setOf("Mercado", "Despesas médicas", "Assinaturas", "Vestuário"),
            repoAtual().categorias.listarCategorias().first().map { it.nome }.toSet()
        )
        assertFalse(bak.exists())
        assertFalse(RestauroBanco.temPendente(app))
        assertFalse(ContaDrive.prefs(app).getBoolean(ContaDrive.RESTAURO_REVERTIDO, false))
    }

    @Test
    fun backupQueORoomRecusaDevolveOsDadosDoAparelhoEDesconectaAConta() = runBlocking {
        val doAparelho = gravarDadosComuns()
        val categoriasAntes = repo.categorias.listarCategorias().first()
        val email = "pessoa.ficticia@example.com"
        ContaDrive.prefs(app).edit(commit = true) {
            putString(ContaDrive.EMAIL, email)
            putString(ContaDrive.ULTIMA_DATA_BACKUP, "20/10/2026 02:00")
        }
        val estranho = File(app.cacheDir, "estranho.db")
        SQLiteDatabase.openOrCreateDatabase(estranho, null).use {
            it.execSQL("CREATE TABLE outra_coisa (id INTEGER PRIMARY KEY)")
            it.version = 13
        }

        // A validação só olha a integridade e a versão: um banco de versão antiga com outras tabelas passa
        assertEquals(RestauroBanco.Resultado.OK, RestauroBanco.restaurar(app, estranho))
        RestauroBanco.concluirPendente(app)

        assertEquals(doAparelho.transacoes, repoAtual().lancamentos.listarTransacoes().first().sortedBy { it.id })
        assertEquals(categoriasAntes, repoAtual().categorias.listarCategorias().first())
        val conta = ContaDrive.prefs(app)
        assertFalse(conta.contains(ContaDrive.EMAIL))
        assertFalse(conta.contains(ContaDrive.ULTIMA_DATA_BACKUP))
        assertEquals(setOf(email), conta.getStringSet(ContaDrive.CONTAS_A_REVOGAR, null))
        assertTrue(conta.getBoolean(ContaDrive.RESTAURO_REVERTIDO, false))
        assertFalse(RestauroBanco.temPendente(app))
        assertFalse(bak.exists())
    }
}
