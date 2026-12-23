package com.example.financacelular.ia.conversa

import com.example.financacelular.dominio.modelo.AfazerEntity
import com.example.financacelular.dominio.modelo.CartaoEntity
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.DespesaRecorrente
import com.example.financacelular.dominio.modelo.FormaPagamento
import com.example.financacelular.dominio.modelo.InvestimentoEntity
import com.example.financacelular.dominio.modelo.Meta
import com.example.financacelular.dominio.modelo.Orcamento
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao
import com.example.financacelular.ia.calculos.Agrupamento
import com.example.financacelular.ia.calculos.Analises
import com.example.financacelular.ia.calculos.Carteira
import com.example.financacelular.ia.calculos.Consulta
import com.example.financacelular.ia.calculos.Consultas
import com.example.financacelular.ia.calculos.DadosDaConversa
import com.example.financacelular.ia.calculos.Fato
import com.example.financacelular.ia.calculos.Planejamento
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** Ferramentas novas e ampliadas do contrato 5. */
class FerramentasContratoCincoTest {
    private val hoje = LocalDate.of(2026, 11, 20)
    private val novembro = YearMonth.of(2026, 11)
    private val categorias = listOf("Comida", "Lazer", "Fatura").mapIndexed { i, n -> Categoria(i + 1L, n, TipoTransacao.DESPESA) } +
        Categoria(4, "Salário", TipoTransacao.RECEITA)
    private val cartoes = listOf(CartaoEntity(1, "Nubank", 25, 5))
    private var id = 0L
    private fun t(
        reais: Long, mes: Int, categoria: Long = 1, tipo: TipoTransacao = TipoTransacao.DESPESA, nome: String? = null,
    ) = Transacao(
        id = ++id, valorCentavos = reais * 100, data = LocalDate.of(2026, mes, 10), categoriaId = categoria, tipo = tipo,
        descricao = nome,
    )

    private fun noCartao(reais: Long, anoMes: String) =
        t(reais, 11).copy(formaPagamento = FormaPagamento.CARTAO_CREDITO, cartaoId = 1, anoMes = anoMes)

    private val lancamentos = listOf(
        t(900, 11), t(300, 11, categoria = 2), t(3000, 11, 4, TipoTransacao.RECEITA),
        t(1000, 10), t(2000, 10, 4, TipoTransacao.RECEITA),
    )

    private fun dados(
        transacoes: List<Transacao> = lancamentos, orcamentos: List<Orcamento> = emptyList(),
        recorrentes: List<DespesaRecorrente> = emptyList(), metas: List<Meta> = emptyList(),
        investimentos: List<InvestimentoEntity> = emptyList(), afazeres: List<AfazerEntity> = emptyList(),
        cs: List<CartaoEntity> = cartoes,
    ) = DadosDaConversa(
        transacoes, categorias, recorrentes, orcamentos, emptyList(), emptyList(), novembro, hoje, cs,
        metas, investimentos, afazeres,
    )

    /** Todo número de cada linha do resultado é citável. */
    private fun aprovado(r: Fato): String {
        for (linha in r.frase.lines()) assertTrue(linha, Verificador.verificarFrase(linha, listOf(r), null).first)
        return r.frase
    }

    @Test fun cartoesMostramAFaturaAbertaEAProxima() {
        val t = listOf(noCartao(500, "2026-10"), noCartao(120, "2026-11"), noCartao(80, "2026-12"))
        assertEquals(
            "Cartões:\n" +
                "- Nubank: fatura de outubro R$ 500 em aberto, fecha 25/10, vence 05/11\n" +
                "- Nubank: fatura de novembro R$ 120 em aberto, fecha 25/11, vence 05/12\n" +
                "- Nubank: fatura de dezembro R$ 80 em aberto, fecha 25/12, vence 05/01/2027",
            aprovado(Carteira.cartoes(dados(t))),
        )
    }

    @Test fun cartaoPagoOuSemCompra() {
        val pago = t(120, 11).copy(pagaFaturaDoCartaoId = 1, anoMes = "2026-11", categoriaId = 3)
        val r = aprovado(Carteira.cartoes(dados(listOf(noCartao(120, "2026-11"), pago))))
        assertTrue(r, "- Nubank: fatura de novembro R$ 120 paga, fecha 25/11, vence 05/12" in r)
        assertEquals("Cartões:\n- Nubank: sem compras na fatura de novembro", Carteira.cartoes(dados(emptyList())).frase)
        assertEquals("Você não tem cartão cadastrado.", Carteira.cartoes(dados(cs = emptyList())).frase)
    }

    @Test fun orcamentosDoMesDoMaisUsadoAoMenos() {
        val o = listOf(Orcamento(1, 1, "2026-11", 500_000), Orcamento(2, 2, "2026-10", 25_000))
        assertEquals(
            "Orçamentos de novembro:\n" +
                "- Lazer R$ 300 de R$ 250 (120%, passou R$ 50)\n" +
                "- Comida R$ 900 de R$ 5.000 (18%, restam R$ 4.100)\n" +
                "Total: R$ 1.200 de R$ 5.250",
            aprovado(Planejamento.orcamentos(novembro, dados(orcamentos = o))),
        )
        assertEquals("Não há orçamento definido para novembro.", Planejamento.orcamentos(novembro, dados()).frase)
    }

    @Test fun recorrentesComGastosGanhosDiaECartao() {
        val r = listOf(
            DespesaRecorrente(1, "Internet", 10_000, 2, 25, formaPagamento = FormaPagamento.DEBITO),
            DespesaRecorrente(2, "Academia", 12_000, 2, 15, cartaoId = 1),
            DespesaRecorrente(3, "Salário", 300_000, 4, 5, TipoTransacao.RECEITA),
        )
        assertEquals(
            "Fixos por mês:\n" +
                "- Gasto: Academia R$ 120, dia 15, cartão Nubank\n" +
                "- Gasto: Internet R$ 100, dia 25, débito\n" +
                "- Ganho: Salário R$ 3.000, dia 5\n" +
                "Total por mês: gastos R$ 220; ganhos R$ 3.000",
            aprovado(Planejamento.recorrentes(dados(recorrentes = r))),
        )
        assertEquals("Não há gastos nem ganhos fixos cadastrados.", Planejamento.recorrentes(dados()).frase)
    }

    @Test fun saldoAcumuladoETaxaDePoupanca() {
        assertEquals(
            "De outubro a novembro: ganhos R$ 5.000; gastos R$ 2.200; sobra acumulada R$ 2.800 (guardou 56% do que ganhou).",
            aprovado(Analises.saldo(dados())),
        )
        val soGasto = aprovado(Analises.saldo(dados(listOf(t(100, 11)))))
        assertEquals("Em novembro: ganhos R$ 0; gastos R$ 100; faltam R$ 100.", soGasto)
        assertEquals("Ainda não há lançamentos para calcular o saldo.", Analises.saldo(dados(emptyList())).frase)
    }

    @Test fun simularCorteNaCategoria() {
        assertEquals(
            "Cortando 10% de Comida em novembro: de R$ 900 para R$ 810, economia de R$ 90.\n" +
                "O gasto do mês iria de R$ 1.200 para R$ 1.110.",
            aprovado(Analises.simular(1, 10, dados())),
        )
        assertEquals(
            "Não há gastos em Comida em novembro para simular.",
            Analises.simular(1, 10, dados(emptyList())).frase,
        )
    }

    @Test fun investimentosComNomesEAportesPorMes() {
        val i = listOf(
            InvestimentoEntity(1, "CDB", "Renda fixa", 800_000, LocalDate.of(2026, 5, 2)),
            InvestimentoEntity(2, "PETR4", "Ações", 200_000, LocalDate.of(2026, 11, 3)),
        )
        assertEquals(
            "Investimentos: R$ 10.000 no total\n" +
                "- CDB (Renda fixa) R$ 8.000, aplicado em 02/05\n" +
                "- PETR4 (Ações) R$ 2.000, aplicado em 03/11\n" +
                "Por tipo: Renda fixa R$ 8.000 (80%); Ações R$ 2.000 (20%)\n" +
                "Aportes por mês: maio R$ 8.000; novembro R$ 2.000",
            aprovado(Planejamento.investimentosDetalhados(dados(investimentos = i))),
        )
        assertEquals("Você não tem investimentos registrados.", Planejamento.investimentosDetalhados(dados()).frase)
    }

    private val afazeres = listOf(
        AfazerEntity(1, LocalDate.of(2026, 11, 17), "ligar no banco"),
        AfazerEntity(2, LocalDate.of(2026, 11, 19), "pagar luz", concluido = true),
        AfazerEntity(3, LocalDate.of(2026, 11, 22), "pagar condomínio"),
        AfazerEntity(4, LocalDate.of(2026, 12, 1), "renovar seguro"),
    )

    @Test fun agendaPendenteSemPeriodo() {
        assertEquals(
            "Afazeres pendentes:\n- 17/11 ligar no banco (atrasado)\n- 22/11 pagar condomínio\n- 01/12 renovar seguro",
            aprovado(Planejamento.agendaNoPeriodo(null, false, dados(afazeres = afazeres))),
        )
    }

    @Test fun agendaDaSemanaInteiraComConcluidos() {
        assertEquals(
            "Afazeres (esta semana):\n- 17/11 ligar no banco (atrasado)\n- 19/11 pagar luz (feito)\n- 22/11 pagar condomínio",
            aprovado(Planejamento.agendaNoPeriodo("semana", true, dados(afazeres = afazeres))),
        )
        assertEquals(
            "Não há afazeres neste período.",
            Planejamento.agendaNoPeriodo("hoje", true, dados(afazeres = afazeres)).frase,
        )
    }

    @Test fun listasMaioresNoContratoCinco() {
        val muitos = (1..8L).map { t(it * 10, 11, nome = "Loja $it") }
        val porNome = Consulta(agrupar = Agrupamento.NOME)
        assertTrue(Consultas.consultar(porNome, dados(muitos)).frase.contains("outros"))
        val r = aprovado(Consultas.consultar(porNome, dados(muitos), maxLinhas = 15))
        assertTrue(r, "outros" !in r && "Loja 1 R$ 10" in r)
        val metas = (1..8L).map { Meta(it, "Meta $it", 100_000, it * 1_000) }
        assertTrue(Planejamento.metas(dados(metas = metas), maxLinhas = 15).frase.contains("Meta 1 R$ 10"))
        assertTrue(!Planejamento.metas(dados(metas = metas)).frase.contains("Meta 1 R$ 10"))
    }

    @Test fun faturaAbertaDosCartoesNaoQuebraComVencimentoNoMesmoMes() {
        val c = listOf(CartaoEntity(1, "Inter", 1, 10))
        val r = aprovado(Carteira.cartoes(dados(listOf(noCartao(50, "2026-12")), cs = c)))
        assertEquals("Cartões:\n- Inter: fatura de dezembro R$ 50 em aberto, fecha 01/12, vence 10/12", r)
    }
}
