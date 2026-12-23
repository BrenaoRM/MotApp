package com.example.financacelular.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.financacelular.data.repositorios.Repositorios
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.Meta
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/** Gravações que juntam mais de um passo: ou entra tudo, ou nada, e valendo o que está no banco agora. */
@RunWith(AndroidJUnit4::class)
class GravacaoConjuntaTest {
    private lateinit var banco: AppDatabase
    private lateinit var dados: Repositorios

    @Before
    fun abrir() {
        val contexto = ApplicationProvider.getApplicationContext<Context>()
        banco = Room.inMemoryDatabaseBuilder(contexto, AppDatabase::class.java).allowMainThreadQueries().build()
        dados = Repositorios(banco)
    }

    @After
    fun fechar() = banco.close()

    @Test
    fun falhaNoSegundoPassoDesfazOPrimeiro() = runBlocking {
        val semCategoria = Transacao(valorCentavos = 100, data = LocalDate.of(2026, 11, 1), categoriaId = 999, tipo = TipoTransacao.DESPESA)
        assertThrows(Exception::class.java) {
            runBlocking {
                dados.emTransacao {
                    dados.categorias.salvarCategoria(Categoria(nome = "Pets", tipo = TipoTransacao.DESPESA))
                    dados.lancamentos.salvarTransacao(semCategoria)
                }
            }
        }
        assertEquals(emptyList<Categoria>(), dados.categorias.listarCategorias().first())
    }

    @Test
    fun definirOLimiteDeNovoTrocaOValorSemCriarOutraLinha() = runBlocking {
        val pets = dados.categorias.salvarCategoria(Categoria(nome = "Pets", tipo = TipoTransacao.DESPESA))
        dados.planejamento.definirLimite(pets, "2026-11", 10_000)
        dados.planejamento.definirLimite(pets, "2026-11", 25_000)
        dados.planejamento.definirLimite(pets, "2026-12", 0)

        assertEquals(
            listOf("2026-12" to 0L, "2026-11" to 25_000L),
            dados.planejamento.listarHistoricoOrcamentos("2026-12").first().map { it.anoMes to it.valorLimiteCentavos }
        )
    }

    @Test
    fun guardarNaMetaSomaAoQueEstaGravado() = runBlocking {
        val id = dados.planejamento.salvarMeta(Meta(nome = "Viagem", valorAlvoCentavos = 100_000))
        dados.planejamento.salvarMeta(Meta(nome = "Carro", valorAlvoCentavos = 100_000))
        dados.planejamento.guardarNaMeta(id, 5_000)
        dados.planejamento.guardarNaMeta(id, 5_000)

        assertEquals(
            mapOf("Viagem" to 10_000L, "Carro" to 0L),
            dados.planejamento.listarMetas().first().associate { it.nome to it.valorAtualCentavos }
        )
    }
}
