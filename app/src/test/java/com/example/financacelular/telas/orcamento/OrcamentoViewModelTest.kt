package com.example.financacelular.telas.orcamento

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.financacelular.caracterizacao.OUTUBRO
import com.example.financacelular.caracterizacao.TesteComBancoDoApp
import com.example.financacelular.caracterizacao.esperarPor
import com.example.financacelular.dominio.modelo.Categoria
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Collections

/** Definir limite pela tela e trocar de mês. O que cada mês mostra está em `TotaisDasTelasTest`. */
@RunWith(AndroidJUnit4::class)
class OrcamentoViewModelTest : TesteComBancoDoApp() {
    private val orcamento by lazy { tela(OrcamentoViewModel::class.java, OrcamentoViewModel.Fabrica) }
    private val semErro: (String) -> Unit = { throw AssertionError(it) }

    private fun doMercado() = orcamento.itens.map { l -> l.find { it.categoria.nome == "Mercado" }?.let { Triple(it.gasto, it.limite, it.limiteHerdado) } }

    private suspend fun mercado(): Categoria {
        gravarDadosComuns()
        return repo.categorias.listarCategorias().first().single { it.nome == "Mercado" }
    }

    @Test
    fun oLimiteEDoMesEscolhidoESegueParaOsSeguintes() = runBlocking {
        val mercado = mercado()
        mes.definir(OUTUBRO)
        orcamento.definirLimite(mercado, 300.50, semErro)
        doMercado().esperarPor(Triple(170.0, 300.5, false))

        // Definir de novo troca o valor, sem criar outro
        orcamento.definirLimite(mercado, 200.0, semErro)
        doMercado().esperarPor(Triple(170.0, 200.0, false))
        assertEquals(1, repo.planejamento.listarHistoricoOrcamentos("2099-12").first().size)

        mes.definir(OUTUBRO.plusMonths(1))
        doMercado().esperarPor(Triple(0.0, 200.0, true))
        mes.definir(OUTUBRO.minusMonths(1))
        doMercado().esperarPor(Triple(0.0, null, false))
    }

    @Test
    fun limiteZeroTiraOLimiteDoMes() = runBlocking {
        val mercado = mercado()
        mes.definir(OUTUBRO)
        orcamento.definirLimite(mercado, 300.0, semErro)
        doMercado().esperarPor(Triple(170.0, 300.0, false))
        orcamento.definirLimite(mercado, 0.0, semErro)
        doMercado().esperarPor(Triple(170.0, null, false))
    }

    @Test
    fun aoTrocarDeMesOGastoNuncaApareceComOLimiteDoOutro() = runBlocking {
        val mercado = mercado()
        val novembro = OUTUBRO.plusMonths(1)
        repo.planejamento.definirLimite(mercado.id, "2026-10", 30_000)
        repo.planejamento.definirLimite(mercado.id, "2026-11", 90_000)
        mes.definir(OUTUBRO)
        val deOutubro = Triple(170.0, 300.0, false)
        val deNovembro = Triple(0.0, 900.0, false)
        val vistos = Collections.synchronizedSet(mutableSetOf<Any?>())
        manterColetando(doMercado().onEach { if (it != null) vistos += it })

        repeat(30) {
            mes.definir(novembro)
            doMercado().esperarPor(deNovembro)
            mes.definir(OUTUBRO)
            doMercado().esperarPor(deOutubro)
        }

        assertEquals(setOf<Any?>(deOutubro, deNovembro), vistos.toSet())
    }
}
