package com.example.financacelular.telas.extrato

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.financacelular.caracterizacao.TesteComBancoDoApp
import com.example.financacelular.caracterizacao.esperarPor
import com.example.financacelular.dominio.modelo.FormaPagamento
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.YearMonth
import java.util.concurrent.CopyOnWriteArrayList

@RunWith(AndroidJUnit4::class)
class ExtratoViewModelTest : TesteComBancoDoApp() {
    private val extrato by lazy { tela(ExtratoViewModel::class.java, ExtratoViewModel.Fabrica) }

    @Test
    fun pagarAFaturaPassaACompraDePendenteParaRealizadaDeUmaVez() = runBlocking {
        val d = gravarDadosComuns()
        val vistos = CopyOnWriteArrayList<LancamentosDoExtrato>()
        val coleta = launch(Dispatchers.Default) { extrato.lancamentos.collect { if (it != null) vistos += it } }
        extrato.lancamentos.map { l -> l?.pendentes?.map { it.id } }.esperarPor(listOf(4L, 6L))

        repo.cartoes.pagarFaturaCartao(d.cartao2.id, "2026-10")

        extrato.lancamentos.map { l -> l?.pendentes?.map { it.id } }.esperarPor(listOf(6L))
        coleta.cancel()
        vistos.forEach { l ->
            assertEquals("a compra some ou aparece duas vezes", 1, (l.realizados + l.pendentes).count { it.id == d.t4CartaoFaturaAberta.id })
        }
    }

    @Test
    fun editarEExcluirMudamSoOLancamentoTocado() = runBlocking {
        val d = gravarDadosComuns()
        manterColetando(extrato.lancamentos)
        val editado = d.t2Mercado.copy(valorCentavos = 1, descricao = "Outra")
        extrato.atualizar(editado) {}
        extrato.excluir(d.t1Salario) {}

        repo.lancamentos.listarTransacoes().map { it.toSet() }.esperarPor((d.transacoes - d.t1Salario - d.t2Mercado + editado).toSet())
    }

    @Test
    fun cobrancaApagadaVoltaComoPrevistaIgualAQueOGeradorGravou() = runBlocking {
        val d = gravarDadosComuns()
        val hoje = LocalDate.now()
        repo.recorrentes.salvarAssinaturaCartao("Academia", 99.0, d.t2Mercado.categoriaId, 28, 2, TipoTransacao.DESPESA, dataInicio = hoje.withDayOfMonth(1))
        val doMes = transacoesGravadas().single { it.recorrenteId != null && YearMonth.from(it.data) == YearMonth.from(hoje) }
        assertEquals(FormaPagamento.CARTAO_CREDITO, doMes.formaPagamento)

        extrato.excluir(doMes) {}

        val previsto = extrato.lancamentos.map { l -> l?.pendentes?.find { it.id == -1L } }.first { it != null }
        assertEquals(doMes.copy(id = -1, descricao = "Academia (Previsto)", recorrenteId = null), previsto)

        // O previsto não está no banco: editar ou excluir não grava nada
        val antes: List<Transacao> = transacoesGravadas()
        extrato.atualizar(previsto!!) {}
        extrato.excluir(previsto) {}
        extrato.excluir(d.t6Futura) {}
        repo.lancamentos.listarTransacoes().map { it.toSet() }.esperarPor((antes - d.t6Futura).toSet())
    }
}
