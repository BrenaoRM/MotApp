package com.example.financacelular.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.financacelular.data.repositorios.Repositorios
import com.example.financacelular.dominio.importacao.ModeloFalso
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class SugestaoPelaDescricaoTest {
    private lateinit var banco: AppDatabase
    private lateinit var repo: Repositorios

    @Before
    fun abrir() {
        val contexto = ApplicationProvider.getApplicationContext<Context>()
        banco = Room.inMemoryDatabaseBuilder(contexto, AppDatabase::class.java).allowMainThreadQueries().build()
        repo = Repositorios(banco)
    }

    @After
    fun fechar() = banco.close()

    private suspend fun categoria(nome: String, tipo: TipoTransacao = TipoTransacao.DESPESA) =
        repo.categorias.salvarCategoria(Categoria(nome = nome, tipo = tipo))

    private suspend fun lancar(categoriaId: Long, descricao: String, tipo: TipoTransacao = TipoTransacao.DESPESA) =
        repo.lancamentos.salvarTransacao(
            Transacao(
                valorCentavos = 1000, data = LocalDate.of(2026, 11, 1), categoriaId = categoriaId, tipo = tipo,
                descricao = descricao, anoMes = "2026-11",
            ),
        )

    private suspend fun sugerir(descricao: String, tipo: TipoTransacao = TipoTransacao.DESPESA) =
        sugerirPelaDescricao(repo, descricao, tipo) { ModeloFalso.modelo }

    @Test
    fun aprendeComOsLancamentosSalvosNaHora() = runBlocking {
        val pet = categoria("Pet")
        assertNull(sugerir("ração"))
        lancar(pet, "ração premium")
        assertEquals(pet, sugerir("ração"))
    }

    @Test
    fun usaOModeloQuandoNaoHaHistorico() = runBlocking {
        val comida = categoria("Alimentação")
        assertEquals(comida, sugerir("padaria"))
    }

    @Test
    fun receitaNaoUsaOModeloDeDespesas() = runBlocking {
        categoria("Alimentação", TipoTransacao.RECEITA)
        assertNull(sugerir("padaria", TipoTransacao.RECEITA))
        val salario = categoria("Salário", TipoTransacao.RECEITA)
        lancar(salario, "pagamento da empresa", TipoTransacao.RECEITA)
        assertEquals(salario, sugerir("empresa", TipoTransacao.RECEITA))
    }

    @Test
    fun aCategoriaFaturaNuncaEhSugerida() = runBlocking {
        val fatura = categoria("Fatura")
        lancar(fatura, "anuidade")
        assertNull(sugerir("anuidade"))
    }

    @Test
    fun modeloQueNaoAbreNaoDerrubaEOHistoricoContinuaValendo() = runBlocking {
        val pet = categoria("Pet")
        lancar(pet, "ração")
        val quebrado = { error("arquivo corrompido") }
        assertEquals(pet, sugerirPelaDescricao(repo, "ração", TipoTransacao.DESPESA, quebrado))
        assertNull(sugerirPelaDescricao(repo, "padaria", TipoTransacao.DESPESA, quebrado))
    }
}
