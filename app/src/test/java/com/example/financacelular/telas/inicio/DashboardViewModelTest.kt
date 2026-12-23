package com.example.financacelular.telas.inicio

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.financacelular.caracterizacao.OUTUBRO
import com.example.financacelular.caracterizacao.TesteComBancoDoApp
import com.example.financacelular.caracterizacao.esperarPor
import com.example.financacelular.dominio.modelo.CartaoEntity
import com.example.financacelular.dominio.modelo.FormaPagamento
import com.example.financacelular.dominio.modelo.InvestimentoEntity
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.YearMonth

/** O que o Início mostra além dos totais, que estão em `TotaisDasTelasTest`. */
@RunWith(AndroidJUnit4::class)
class DashboardViewModelTest : TesteComBancoDoApp() {
    private fun abrir() = tela(DashboardViewModel::class.java, DashboardViewModel.Fabrica)

    private fun aporte(id: Long, centavos: Long, data: LocalDate) =
        InvestimentoEntity(id = id, nome = "CDB", categoria = "Renda Fixa", valorInvestidoCentavos = centavos, data = data)

    @Test
    fun aFaixaDaFaturaApareceESoSomeQuandoAPessoaDispensa() = runBlocking {
        val amanha = LocalDate.now().plusDays(1)
        // Com fechamento no dia 31, a fatura que vence amanhã é a do mês anterior ao vencimento
        val fatura = YearMonth.from(amanha).minusMonths(if (amanha.dayOfMonth < 31) 1 else 0).toString()
        repo.cartoes.salvarCartao(CartaoEntity(id = 1, nome = "Cartão 1", diaFechamento = 31, diaVencimento = amanha.dayOfMonth))
        val inicio = abrir()
        manterColetando(inicio.alertaFaturaPendente)
        inicio.alertaFaturaPendente.esperarPor(false)

        repo.lancamentos.salvarTransacao(
            Transacao(
                id = 1, valorCentavos = 5_000, data = LocalDate.of(2026, 10, 5), anoMes = fatura, categoriaId = 1,
                tipo = TipoTransacao.DESPESA, formaPagamento = FormaPagamento.CARTAO_CREDITO, cartaoId = 1
            )
        )
        inicio.alertaFaturaPendente.esperarPor(true)

        inicio.marcarAlertaComoExibido()
        inicio.alertaFaturaPendente.esperarPor(false)
    }

    @Test
    fun oCartaoInvestidoMostraSeisMesesTerminandoNoMesEscolhido() = runBlocking {
        repo.planejamento.inserirInvestimento(aporte(1, 10_000, LocalDate.of(2026, 10, 2)))
        repo.planejamento.inserirInvestimento(aporte(2, 5_000, LocalDate.of(2026, 10, 20)))
        repo.planejamento.inserirInvestimento(aporte(3, 7_000, LocalDate.of(2026, 5, 9)))
        repo.planejamento.inserirInvestimento(aporte(4, 99_000, LocalDate.of(2026, 4, 9)))
        mes.definir(OUTUBRO)
        val aportes = abrir().aportesDosUltimosMeses.map { l -> l.map { it.anoMes to it.total } }

        aportes.esperarPor(
            listOf("2026-05" to 70.0, "2026-06" to 0.0, "2026-07" to 0.0, "2026-08" to 0.0, "2026-09" to 0.0, "2026-10" to 150.0)
        )
    }

    @Test
    fun trocarOMesTrocaAsCategorias() = runBlocking {
        gravarDadosComuns()
        val lazer = repo.categorias.listarCategorias().first().single { it.nome == "Lazer" }.id
        repo.lancamentos.salvarTransacao(
            Transacao(id = 20, valorCentavos = 900, data = LocalDate.of(2026, 9, 3), anoMes = "2026-09", categoriaId = lazer, tipo = TipoTransacao.DESPESA)
        )
        mes.definir(OUTUBRO)
        val titulos = abrir().resumoDoMes.map { l -> l.map { it.titulo to it.total } }
        titulos.esperarPor(listOf("Salário" to 3_000.0, "Mercado" to 100.0, "Fatura" to 70.0))

        mes.anterior()

        titulos.esperarPor(listOf("Lazer" to 9.0))
    }
}
