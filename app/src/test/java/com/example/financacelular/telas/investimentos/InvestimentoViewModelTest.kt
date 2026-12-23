package com.example.financacelular.telas.investimentos

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.financacelular.caracterizacao.TesteComBancoDoApp
import com.example.financacelular.caracterizacao.esperarPor
import com.example.financacelular.dominio.modelo.InvestimentoEntity
import com.example.financacelular.telas.comum.avisoDe
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/** Aportar e excluir pela tela, com o efeito na lista. O resgate está em [ResgateNoBancoTest]. */
@RunWith(AndroidJUnit4::class)
class InvestimentoViewModelTest : TesteComBancoDoApp() {
    private val investimentos by lazy { tela(InvestimentoViewModel::class.java, InvestimentoViewModel.Fabrica) }

    private fun naLista() = investimentos.investimentosAgrupados.map { l -> l?.map { Triple(it.nome, it.valorTotal, it.aportes.size) } }

    private suspend fun aportar(nome: String, valor: Double, data: LocalDate) =
        avisoDe { aoErro, ok -> investimentos.inserirAporte(nome, "Renda Fixa", valor, data, aoErro, ok) }

    @Test
    fun carteiraSemAportesFicaVaziaENaoCarregandoParaSempre() = runBlocking {
        naLista().esperarPor(emptyList())
    }

    @Test
    fun aporteEmAtivoQueJaExisteSomaNeleEFicaNoMesDaData() = runBlocking {
        assertEquals("concluiu", aportar("CDB", 100.10, LocalDate.of(2026, 9, 30)))
        assertEquals("concluiu", aportar("cdb ", 50.25, LocalDate.of(2026, 10, 1)))
        assertEquals("concluiu", aportar("Tesouro", 200.0, LocalDate.of(2026, 10, 1)))

        naLista().esperarPor(listOf(Triple("Tesouro", 200.0, 1), Triple("CDB", 150.35, 2)))
        assertEquals(
            InvestimentoEntity(1, "CDB", "Renda Fixa", 10_010, LocalDate.of(2026, 9, 30), "2026-09"),
            repo.planejamento.listarInvestimentos().first().minBy { it.id }
        )
    }

    @Test
    fun excluirUmAporteDescontaSoEleEOUltimoTiraOAtivoDaLista() = runBlocking {
        aportar("CDB", 100.0, LocalDate.of(2026, 9, 30))
        aportar("CDB", 50.0, LocalDate.of(2026, 10, 1))
        val (antigo, novo) = repo.planejamento.listarInvestimentos().first().sortedBy { it.id }

        assertEquals("concluiu", avisoDe { aoErro, ok -> investimentos.deletarAporte(antigo, aoErro, ok) })
        naLista().esperarPor(listOf(Triple("CDB", 50.0, 1)))

        assertEquals("concluiu", avisoDe { aoErro, ok -> investimentos.deletarAporte(novo, aoErro, ok) })
        naLista().esperarPor(emptyList())
    }
}
