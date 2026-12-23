package com.example.financacelular.ia.calculos

import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class AnaliseDoAssistenteTest {
    private val hoje = LocalDate.of(2026, 11, 30)
    private val novembro = YearMonth.of(2026, 11)
    private val outubro = YearMonth.of(2026, 10)
    private val categorias = listOf(
        Categoria(1, "Mercado", TipoTransacao.DESPESA),
        Categoria(2, "Moradia", TipoTransacao.DESPESA),
        Categoria(3, "Salário", TipoTransacao.RECEITA),
    )
    private val lugares = listOf("Padaria Pão", "Mercado Bom", "Farmácia Vida", "Açaí Top", "Lanche Rei")

    private fun despesa(id: Long, data: LocalDate, centavos: Long, descricao: String, categoria: Long = 1, recorrente: Long? = null) =
        Transacao(id = id, valorCentavos = centavos, data = data, categoriaId = categoria, tipo = TipoTransacao.DESPESA, descricao = descricao, recorrenteId = recorrente)

    /** 5 meses (jul a nov), cada um com salário de 4000, aluguel de 3000 (recorrente) e 6 gastos de ~R$ 100 a R$ 140. */
    private fun historico(): List<Transacao> {
        var id = 1L
        val saida = mutableListOf<Transacao>()
        for (m in 7..11) {
            val mes = YearMonth.of(2026, m)
            saida += Transacao(id = id++, valorCentavos = 400000, data = mes.atDay(5), categoriaId = 3, tipo = TipoTransacao.RECEITA, descricao = "Salário")
            saida += despesa(id++, mes.atDay(6), 300000, "Aluguel", 2, recorrente = 1)
            repeat(6) { i -> saida += despesa(id++, mes.atDay(8 + i * 3), 10000L + (i * 7 % 5) * 1000, lugares[i % 5]) }
        }
        return saida
    }

    private val emOutubro = despesa(900, LocalDate.of(2026, 10, 20), 500000, "Padaria Pão")
    private val emNovembro = despesa(901, LocalDate.of(2026, 11, 12), 180000, "Mercado Bom")
    private val tudo = historico() + emOutubro + emNovembro

    private fun montar(
        t: List<Transacao>, mes: YearMonth = novembro, dispensados: Set<Long> = emptySet(),
        cats: List<Categoria> = categorias,
    ) = AnaliseDoAssistente.montar(t, cats, emptyList(), emptyList(), dispensados, mes, hoje)

    private fun avulsas(n: Int) = historico().filter { it.tipo == TipoTransacao.DESPESA && it.recorrenteId == null }.take(n)

    @Test
    fun poucosDadosAbaixoDe20() {
        val poucos = historico().filter { it.tipo == TipoTransacao.DESPESA && it.recorrenteId == null }.take(19)
        val estado = montar(poucos)
        assertEquals(EstadoAssistente.PoucosDados(19, 20), estado)
    }

    @Test
    fun economiaTotalEhSomaDasRecomendacoes() {
        val pronto = montar(tudo) as EstadoAssistente.Pronto
        assertTrue(pronto.recomendacoes.isNotEmpty())
        assertEquals(pronto.recomendacoes.sumOf { it.economiaMensalCentavos }, pronto.economiaTotalCentavos)
    }

    @Test
    fun economiaTotalTemValorConhecido() {
        // Jul a out: renda 4000, despesa 3000 + 700 = 3700 por mês. Guarda 7,5%; para chegar a 10% faltam R$ 100.
        val pronto = montar(historico()) as EstadoAssistente.Pronto
        assertEquals(listOf(CodigoRecomendacao.POUPANCA_BAIXA), pronto.recomendacoes.map { it.codigo })
        assertEquals(10000L, pronto.economiaTotalCentavos)
    }

    @Test
    fun pagamentoDeFaturaECategoriaFaturaNaoContam() {
        val cats = categorias + Categoria(9, "Fatura", TipoTransacao.DESPESA)
        val pagamento = despesa(800, LocalDate.of(2026, 11, 10), 300000, "Pagamento fatura").copy(pagaFaturaDoCartaoId = 1)
        val naFatura = despesa(801, LocalDate.of(2026, 11, 11), 120000, "Ajuste", categoria = 9)
        assertEquals(EstadoAssistente.PoucosDados(19, 20), montar(avulsas(19) + pagamento + naFatura, cats = cats))
    }

    @Test
    fun parcelasDeUmaCompraContamComoUmGasto() {
        val parcelas = (1..3).map { n ->
            despesa(950L + n, LocalDate.of(2026, 10, 25).plusMonths(n - 1L), 100000, "Lanche Rei").copy(
                numeroParcela = n, totalParcelas = 3, grupoParcelamentoId = "g1", dataCompra = LocalDate.of(2026, 10, 20),
            )
        }
        // 18 avulsas + 1 compra = 19 (se as 3 parcelas contassem separadas seriam 21)
        assertEquals(EstadoAssistente.PoucosDados(19, 20), montar(avulsas(18) + parcelas))
    }

    @Test
    fun mesDaCompraParceladaEhODaDataDeCompra() {
        val parcelas = (1..2).map { n ->
            despesa(950L + n, LocalDate.of(2026, 10, 25).plusMonths(n - 1L), 250000, "Lanche Rei").copy(
                numeroParcela = n, totalParcelas = 2, grupoParcelamentoId = "g1", dataCompra = LocalDate.of(2026, 10, 20),
            )
        }
        val base = historico() + parcelas
        val out = montar(base, outubro) as EstadoAssistente.Pronto
        val nov = montar(base, novembro) as EstadoAssistente.Pronto
        val ids = out.atipicosDoMes.map { it.atipico.transacaoId }
        assertTrue(951L in ids)
        assertEquals(LocalDate.of(2026, 10, 20), out.atipicosDoMes.first { it.atipico.transacaoId == 951L }.data)
        assertTrue(nov.atipicosDoMes.none { it.atipico.transacaoId == 951L })
    }

    @Test
    fun atipicosDoMesSoDoMesGlobal() {
        val nov = montar(tudo, novembro) as EstadoAssistente.Pronto
        assertEquals(listOf(901L), nov.atipicosDoMes.map { it.atipico.transacaoId })
        assertEquals("Mercado Bom", nov.atipicosDoMes.single().descricao)
        assertEquals("Mercado", nov.atipicosDoMes.single().nomeCategoria)
        val out = montar(tudo, outubro) as EstadoAssistente.Pronto
        assertEquals(listOf(900L), out.atipicosDoMes.map { it.atipico.transacaoId })
    }

    @Test
    fun dispensadoSomeDaLista() {
        val pronto = montar(tudo, novembro, dispensados = setOf(901L)) as EstadoAssistente.Pronto
        assertTrue(pronto.atipicosDoMes.isEmpty())
    }

    @Test
    fun categoriaDiscricionariaEhReconhecidaPeloNome() {
        // Lazer: 700 de 4000 por mês = 17,5% da renda, acima dos 10%; "Mercado" não tem limite
        val comLazer = historico().map { if (it.categoriaId == 1L) it.copy(categoriaId = 4) else it }
        val cats = categorias + Categoria(4, "  LAZER ", TipoTransacao.DESPESA)
        val pronto = montar(comLazer, cats = cats) as EstadoAssistente.Pronto
        assertEquals(listOf(4L), pronto.recomendacoes.filter { it.codigo == CodigoRecomendacao.EXCESSO_CATEGORIA }.map { it.categoriaId })
        val semNome = montar(historico()) as EstadoAssistente.Pronto
        assertTrue(semNome.recomendacoes.none { it.codigo == CodigoRecomendacao.EXCESSO_CATEGORIA })
    }

    @Test
    fun atipicoDoMesCorrenteNaoEntraNoImpactoDoRecomendador() {
        // Um gasto enorme neste mês (incompleto) não pode ser dividido pelos 4 meses fechados
        val grande = despesa(902, LocalDate.of(2026, 11, 15), 1800000, "Padaria Pão")
        val pronto = montar(historico() + grande, novembro) as EstadoAssistente.Pronto
        assertEquals(listOf(902L), pronto.atipicosDoMes.map { it.atipico.transacaoId })
        assertTrue(pronto.recomendacoes.none { it.codigo == CodigoRecomendacao.GASTOS_ATIPICOS })
    }

    @Test
    fun atipicoDeMesFechadoEntraNoImpacto() {
        val grande = despesa(902, LocalDate.of(2026, 10, 15), 1800000, "Padaria Pão")
        val pronto = montar(historico() + grande, novembro) as EstadoAssistente.Pronto
        assertTrue(pronto.recomendacoes.any { it.codigo == CodigoRecomendacao.GASTOS_ATIPICOS })
    }

    @Test
    fun lancamentoFuturoNaoApareceNemDesloca() {
        val futuro = despesa(903, LocalDate.of(2026, 12, 15), 900000, "Viagem Futura")
        val sem = montar(tudo, novembro) as EstadoAssistente.Pronto
        val com = montar(tudo + futuro, novembro) as EstadoAssistente.Pronto
        assertEquals(sem.atipicosDoMes.map { it.atipico.transacaoId }, com.atipicosDoMes.map { it.atipico.transacaoId })
        val dez = montar(tudo + futuro, YearMonth.of(2026, 12)) as EstadoAssistente.Pronto
        assertTrue(dez.atipicosDoMes.isEmpty())
        assertEquals(sem.recomendacoes, com.recomendacoes)
    }
}
