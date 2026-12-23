package com.example.financacelular.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.financacelular.data.repositorios.Repositorios
import com.example.financacelular.dominio.importacao.EscolhaDeImportacao
import com.example.financacelular.dominio.importacao.ImportadorDeExtrato
import com.example.financacelular.dominio.importacao.LinhaDoExtrato
import com.example.financacelular.dominio.importacao.ModeloFalso
import com.example.financacelular.dominio.importacao.SugestaoDeImportacao
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.FormaPagamento
import com.example.financacelular.dominio.modelo.TipoTransacao
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class ImportarLancamentosTest {
    private lateinit var banco: AppDatabase
    private lateinit var repo: Repositorios
    private val importador = ImportadorDeExtrato(ModeloFalso.modelo)
    private val dia = LocalDate.of(2026, 11, 10)
    private val pessoa = "Transferência enviada pelo Pix - FULANO DE TAL - •••.123.456-•• - BANCO X (0001) Agência: 1 Conta: 1-2"

    @Before
    fun abrir() {
        val contexto = ApplicationProvider.getApplicationContext<Context>()
        banco = Room.inMemoryDatabaseBuilder(contexto, AppDatabase::class.java).allowMainThreadQueries().build()
        repo = Repositorios(banco)
    }

    @After
    fun fechar() = banco.close()

    private suspend fun categoria(nome: String, tipo: TipoTransacao = TipoTransacao.DESPESA): Long =
        repo.categorias.salvarCategoria(Categoria(nome = nome, tipo = tipo))

    private suspend fun sugerir(desc: String, centavos: Long, id: String): SugestaoDeImportacao =
        importador.sugerir(listOf(LinhaDoExtrato(2, dia, centavos, id, desc)), repo.importacao.contextoDeImportacao()).single()

    private suspend fun memoria() = repo.importacao.contextoDeImportacao().memoria
    private suspend fun transacoes() = repo.lancamentos.listarTransacoes().first()

    @Test fun insereEMarcaIdentificador() = runBlocking {
        val alim = categoria("Alimentação")
        categoria("Outros")
        val s = sugerir("Compra no débito - PADARIA X", -4000, "abc-1")
        val n = repo.importacao.importarLancamentos(listOf(EscolhaDeImportacao(s, alim, false)))
        assertEquals(1, n)
        val t = transacoes().single()
        assertEquals(4000L, t.valorCentavos)
        assertEquals(TipoTransacao.DESPESA, t.tipo)
        assertEquals(FormaPagamento.DEBITO, t.formaPagamento)
        assertEquals("abc-1", t.identificadorExterno)
        assertEquals(alim, t.categoriaId)
        assertEquals(dia, t.data)
        assertEquals("Compra no débito - PADARIA X", t.descricao)
        assertNull(t.cartaoId)
    }

    @Test fun naoDuplicaIdentificador() = runBlocking {
        val alim = categoria("Alimentação")
        val s = sugerir("Compra no débito - PADARIA X", -4000, "abc-1")
        val e = EscolhaDeImportacao(s, alim, false)
        assertEquals(1, repo.importacao.importarLancamentos(listOf(e)))
        assertEquals(0, repo.importacao.importarLancamentos(listOf(e)))
        assertEquals(1, transacoes().size)
        val outra = EscolhaDeImportacao(s.copy(linha = s.linha.copy(identificador = "abc-2")), alim, false)
        // repetido dentro da própria lista também é ignorado
        assertEquals(1, repo.importacao.importarLancamentos(listOf(e, outra, outra)))
        assertEquals(2, transacoes().size)
    }

    @Test fun memoriaSoQuandoAlteradaOuConfiante() = runBlocking {
        val alim = categoria("Alimentação")
        val transp = categoria("Transporte")
        val outros = categoria("Outros")
        // modelo confiante e sem fallback -> grava
        val confiante = sugerir("Compra no débito - PADARIA X", -4000, "c1")
        // modelo confiante mas caiu em Outros por fallback (Habitação não existe) -> não grava
        val fallback = sugerir("Compra no débito - ALUGUEL ZE", -90000, "c2")
        // incerto -> não grava
        val incerta = sugerir("Compra no débito - LOJA ZZ", -1000, "c3")
        // pessoa, mesmo com categoria alterada -> não grava
        val p = sugerir(pessoa, -5000, "c4")
        repo.importacao.importarLancamentos(listOf(
            EscolhaDeImportacao(confiante, alim, false),
            EscolhaDeImportacao(fallback, outros, false),
            EscolhaDeImportacao(incerta, outros, false),
            EscolhaDeImportacao(p, transp, true),
        ))
        assertEquals(mapOf(("padaria x" to TipoTransacao.DESPESA) to alim), memoria())

        // linha incerta alterada pelo usuário -> grava
        repo.importacao.importarLancamentos(listOf(EscolhaDeImportacao(sugerir("Compra no débito - LOJA YY", -1000, "c5"), transp, true)))
        assertEquals(transp, memoria()[("loja yy" to TipoTransacao.DESPESA)])

        // memória existente: sem alteração não muda; com alteração muda
        val viaMemoria = sugerir("Compra no débito - PADARIA X", -4100, "c6")
        repo.importacao.importarLancamentos(listOf(EscolhaDeImportacao(viaMemoria, outros, false)))
        assertEquals(alim, memoria()[("padaria x" to TipoTransacao.DESPESA)])
        val outra = sugerir("Compra no débito - PADARIA X", -4200, "c7")
        repo.importacao.importarLancamentos(listOf(EscolhaDeImportacao(outra, transp, true)))
        assertEquals(transp, memoria()[("padaria x" to TipoTransacao.DESPESA)])
    }

    @Test fun minhaContaNaoGravaMemoria() = runBlocking {
        val outros = categoria("Outros")
        repo.importacao.marcarContaPropria("fulano de tal", true)
        val s = sugerir(pessoa, -5000, "m1")
        repo.importacao.importarLancamentos(listOf(EscolhaDeImportacao(s, outros, true)))
        assertEquals(1, transacoes().size)
        assertEquals(emptyMap<Pair<String, TipoTransacao>, Long>(), memoria())
        repo.importacao.marcarContaPropria("fulano de tal", false)
        assertFalse("fulano de tal" in repo.importacao.contextoDeImportacao().contasProprias)
    }

    @Test fun contextoTrazUsoEIdentificadores() = runBlocking {
        val sal = categoria("Salário", TipoTransacao.RECEITA)
        val s = sugerir("Transferência Recebida pelo Pix - BELTRANO SILVA - •••.222.333-•• - BANCO X", 10000, "r1")
        assertEquals(sal, s.categoriaId)
        repo.importacao.importarLancamentos(listOf(EscolhaDeImportacao(s, sal, false)))
        val c = repo.importacao.contextoDeImportacao()
        assertEquals(1, c.usoPorCategoria[sal])
        assertEquals(setOf("r1"), c.identificadoresJaImportados)
        assertEquals(1, c.existentes.size)
    }
}
