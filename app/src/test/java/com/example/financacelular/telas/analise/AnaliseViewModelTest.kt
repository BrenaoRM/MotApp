package com.example.financacelular.telas.analise

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.financacelular.caracterizacao.OUTUBRO
import com.example.financacelular.caracterizacao.TesteComBancoDoApp
import com.example.financacelular.caracterizacao.esperarPor
import com.example.financacelular.dominio.modelo.InvestimentoEntity
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao
import com.example.financacelular.dominio.regras.Periodo
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.YearMonth

/** O período da Análise e o que muda com ele; os totais estão em `TotaisDasTelasTest`. */
@RunWith(AndroidJUnit4::class)
class AnaliseViewModelTest : TesteComBancoDoApp() {
    private val intervalo = Periodo(LocalDate.of(2026, 9, 15), LocalDate.of(2026, 9, 24))

    private fun abrir(): AnaliseViewModel {
        mes.definir(OUTUBRO)
        return tela(AnaliseViewModel::class.java, AnaliseViewModel.Fabrica)
    }

    @Test
    fun semIntervaloProprioAsSetasAndamOMesDeTodasAsTelas() = runBlocking {
        val analise = abrir()
        analise.periodo.esperarPor(Periodo.mes(OUTUBRO))

        analise.periodoAnterior()
        assertEquals(YearMonth.of(2026, 9), mes.mes.value)
        analise.periodo.esperarPor(Periodo.mes(YearMonth.of(2026, 9)))

        analise.periodoSeguinte()
        assertEquals(OUTUBRO, mes.mes.value)
    }

    @Test
    fun intervaloProprioAndaSozinhoENaoMexeNoMesDasOutrasTelas() = runBlocking {
        val analise = abrir()
        analise.definirPeriodo(intervalo)
        analise.periodoSeguinte()

        analise.periodo.esperarPor(Periodo(LocalDate.of(2026, 9, 25), LocalDate.of(2026, 10, 4)))
        assertEquals(OUTUBRO, mes.mes.value)
        // Trocar o mês em outra tela também não desfaz o intervalo
        mes.anterior()
        assertEquals(LocalDate.of(2026, 9, 25), analise.periodo.value.inicio)
    }

    @Test
    fun escolherUmMesInteiroVoltaASeguirOMesDoApp() = runBlocking {
        val analise = abrir()
        analise.definirPeriodo(intervalo)
        analise.definirPeriodo(Periodo.mes(YearMonth.of(2026, 7)))

        assertEquals(YearMonth.of(2026, 7), mes.mes.value)
        mes.seguinte()
        analise.periodo.esperarPor(Periodo.mes(YearMonth.of(2026, 8)))
    }

    @Test
    fun aportesSeguemOPeriodoEComparamComOAnterior() = runBlocking {
        listOf(9 to 10_000L, 10 to 15_000L).forEach { (m, centavos) ->
            repo.planejamento.inserirInvestimento(
                InvestimentoEntity(id = m.toLong(), nome = "CDB", categoria = "Renda Fixa", valorInvestidoCentavos = centavos, data = LocalDate.of(2026, m, 3))
            )
        }
        val analise = abrir()

        analise.aportes.map { it?.let { a -> Triple(a.total, a.totalAnterior, a.variacaoPercentual) } }.esperarPor(Triple(150.0, 100.0, 50))
        mes.anterior()
        analise.aportes.map { it?.total }.esperarPor(100.0)
    }

    @Test
    fun mesQueAindaNaoComecouNaoTemMinigrafico() = runBlocking {
        val d = gravarDadosComuns()
        repo.lancamentos.salvarTransacao(d.t1Salario.copy(id = 30, anoMes = "2099-01"))
        val analise = abrir()
        manterColetando(analise.serieDoPeriodo)
        analise.serieDoPeriodo.first { it.entradas.isNotEmpty() }
        mes.definir(YearMonth.of(2099, 1))

        analise.totalReceitasPeriodo.esperarPor(3_000.0)
        analise.serieDoPeriodo.esperarPor(AnaliseViewModel.SerieDoPeriodo())
    }

    @Test
    fun maioresGastosParamNoQuintoEUsamACategoriaSemDescricao() {
        val gastos = (1L..7L).map {
            Transacao(id = it, valorCentavos = it * 100, data = LocalDate.of(2026, 10, 1), categoriaId = 1, tipo = TipoTransacao.DESPESA, descricao = "g$it".takeIf { _ -> it != 7L })
        }
        assertEquals(listOf("Geral", "g6", "g5", "g4", "g3"), maioresDespesas(gastos, emptyList()).map { it.descricao })
    }

    @Test
    fun mediaPorDiaDivideOTotalPelosDiasDoPeriodoInteiro() {
        assertEquals(10.0, mediaPorDia(310.0, Periodo.mes(OUTUBRO)), 0.0)
        assertEquals(0.0, mediaPorDia(0.0, Periodo.mes(OUTUBRO)), 0.0)
    }
}
