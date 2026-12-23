package com.example.financacelular.telas.investimentos

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.financacelular.caracterizacao.TesteComBancoDoApp
import com.example.financacelular.dominio.modelo.InvestimentoEntity
import com.example.financacelular.telas.comum.avisoDe
import com.example.financacelular.telas.comum.falharAo
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/** O resgate é uma gravação só e parte do que está no banco, não do que a tela mostrava. */
@RunWith(AndroidJUnit4::class)
class ResgateNoBancoTest : TesteComBancoDoApp() {
    private val antigo = InvestimentoEntity(id = 1, nome = "CDB", categoria = "Renda Fixa", valorInvestidoCentavos = 10_000, data = LocalDate.of(2026, 11, 1))
    private val recente = InvestimentoEntity(id = 2, nome = "CDB", categoria = "Renda Fixa", valorInvestidoCentavos = 5_000, data = LocalDate.of(2026, 11, 5))

    private suspend fun gravados() = repo.planejamento.listarInvestimentos().first().sortedBy { it.id }

    private suspend fun resgatar(aportes: List<InvestimentoEntity>, valor: Double) =
        avisoDe { aoErro, aoConcluir -> tela(InvestimentoViewModel::class.java, InvestimentoViewModel.Fabrica).resgatarDoAtivo(aportes, valor, aoErro, aoConcluir) }

    @Test
    fun resgateConsomeDoAporteMaisRecenteParaOMaisAntigo() = runBlocking {
        listOf(antigo, recente).forEach { repo.planejamento.inserirInvestimento(it) }
        assertEquals("concluiu", resgatar(listOf(recente, antigo), 70.0))
        assertEquals(listOf(antigo.copy(valorInvestidoCentavos = 8_000)), gravados())
    }

    @Test
    fun falhaNoMeioDoResgateNaoAlteraNada() = runBlocking {
        listOf(antigo, recente).forEach { repo.planejamento.inserirInvestimento(it) }
        // O mais recente é apagado antes de o mais antigo ser reduzido
        falharAo(app, "UPDATE", "investimentos")

        val aviso = resgatar(listOf(recente, antigo), 70.0)

        assertEquals(listOf(antigo, recente), gravados())
        assertEquals("Não foi possível resgatar. Tente de novo", aviso)
    }

    @Test
    fun resgateUsaOValorAtualDoAporte() = runBlocking {
        repo.planejamento.inserirInvestimento(antigo.copy(valorInvestidoCentavos = 6_000))
        // A tela ainda mostrava 100,00
        assertEquals("concluiu", resgatar(listOf(antigo), 20.0))
        assertEquals(listOf(antigo.copy(valorInvestidoCentavos = 4_000)), gravados())
    }

    @Test
    fun resgateMaiorQueOSaldoNaoAlteraNada() = runBlocking {
        listOf(antigo, recente).forEach { repo.planejamento.inserirInvestimento(it) }
        assertEquals("Não foi possível resgatar. Tente de novo", resgatar(listOf(recente, antigo), 150.01))
        assertEquals(listOf(antigo, recente), gravados())
    }

    @Test
    fun resgateDoSaldoInteiroApagaTodosOsAportes() = runBlocking {
        listOf(antigo, recente).forEach { repo.planejamento.inserirInvestimento(it) }
        assertEquals("concluiu", resgatar(listOf(recente, antigo), 150.0))
        assertEquals(emptyList<InvestimentoEntity>(), gravados())
    }
}
