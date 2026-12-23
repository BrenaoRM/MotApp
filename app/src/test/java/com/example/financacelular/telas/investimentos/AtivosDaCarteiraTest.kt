package com.example.financacelular.telas.investimentos

import androidx.compose.ui.graphics.Color
import com.example.financacelular.dominio.modelo.InvestimentoEntity
import com.example.financacelular.telas.graficos.PaletaComposicao
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class AtivosDaCarteiraTest {
    private fun aporte(id: Long, nome: String, tipo: String, centavos: Long, dia: Int = 1) = InvestimentoEntity(
        id = id, nome = nome, categoria = tipo, valorInvestidoCentavos = centavos, data = LocalDate.of(2026, 11, dia)
    )

    @Test
    fun aportesDoMesmoAtivoSeJuntamIgnorandoMaiusculasEEspacos() {
        val ativos = agruparAtivos(
            listOf(aporte(1, "BTC", "Cripto", 2_500), aporte(2, "Cdb", "Renda Fixa", 3_000, dia = 2), aporte(3, " CDB ", "Outros", 4_500, dia = 9))
        )

        // Vale o nome e o tipo do primeiro aporte; o maior ativo vem antes e os aportes, do mais novo para o mais antigo
        assertEquals(listOf("Cdb", "BTC"), ativos.map { it.nome })
        assertEquals(listOf("Renda Fixa", "Cripto"), ativos.map { it.categoria })
        assertEquals(listOf(75.0, 25.0), ativos.map { it.valorTotal })
        assertEquals(listOf(0.75f, 0.25f), ativos.map { it.percentualDoTotal })
        assertEquals(listOf(3L, 2L), ativos.first().aportes.map { it.id })
        assertEquals("cdb", ativos.first().chave)
    }

    @Test
    fun carteiraVaziaOuZeradaNaoDividePorZero() {
        assertEquals(emptyList<InvestimentoAgrupado>(), agruparAtivos(emptyList()))
        assertEquals(0f, agruparAtivos(listOf(aporte(1, "CDB", "Renda Fixa", 0))).single().percentualDoTotal)
        assertEquals(0, percentualInteiro(0.0, 0.0))
    }

    private val seisTipos = agruparAtivos(
        listOf(10L, 60, 50, 40, 30, 20).mapIndexed { i, reais -> aporte(i + 1L, "Ativo $i", "Tipo $i", reais * 100) }
    )

    @Test
    fun tiposVemDoMaiorParaOMenorSomandoOsAtivos() {
        val ativos = agruparAtivos(listOf(aporte(1, "A", "FIIs", 1_000), aporte(2, "B", "Ações", 1_500), aporte(3, "C", "FIIs", 1_000)))
        assertEquals(listOf("FIIs" to 20.0, "Ações" to 15.0), somarPorTipo(ativos))
    }

    @Test
    fun aComposicaoTemNoMaximoQuatroFaixasEOsMenoresViramOutros() {
        val faixas = faixasDaComposicao(somarPorTipo(seisTipos), corOutros = Color.Gray)

        assertEquals(listOf("Tipo 1", "Tipo 2", "Tipo 3", "Outros"), faixas.map { it.tipo.nome })
        assertEquals(60.0, faixas.last().tipo.total, 0.0)
        assertEquals(PaletaComposicao.take(3) + Color.Gray, faixas.map { it.cor })
        // Filtrar por um tipo que está dentro de "Outros" destaca a faixa "Outros"
        assertEquals(listOf(false, false, false, true), faixas.map { it.tipo.casa("tipo 5") })
        assertEquals(listOf(true, true, true, true), faixas.map { it.tipo.casa(TODOS_OS_TIPOS) })
    }

    @Test
    fun comQuatroTiposCadaUmTemSuaCor() {
        val faixas = faixasDaComposicao(somarPorTipo(seisTipos).take(4), corOutros = Color.Gray)
        assertEquals(PaletaComposicao, faixas.map { it.cor })
    }

    @Test
    fun oFiltroIgnoraMaiusculasETodasNaoEscondeNada() {
        assertEquals(listOf("Ativo 2"), ativosDoTipo(seisTipos, "TIPO 2").map { it.nome })
        assertEquals(seisTipos, ativosDoTipo(seisTipos, TODOS_OS_TIPOS))
    }

    @Test
    fun parteDoSaldoSaiComDuasCasasETudoEOSaldoExato() {
        assertEquals("33.33", textoDaParte(133.33, 0.25))
        assertEquals("133.33", textoDaParte(133.33, 1.0))
    }
}
