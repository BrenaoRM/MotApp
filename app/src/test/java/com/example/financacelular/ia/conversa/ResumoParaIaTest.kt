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
import com.example.financacelular.ia.calculos.Atipico
import com.example.financacelular.ia.calculos.CodigoRecomendacao
import com.example.financacelular.ia.calculos.DadosDaConversa
import com.example.financacelular.ia.calculos.MotivoAtipico
import com.example.financacelular.ia.calculos.Recomendacao
import com.example.financacelular.ia.calculos.Severidade
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class ResumoParaIaTest {
    private val hoje = LocalDate.of(2026, 11, 20)
    private val categorias = listOf("Comida", "Lazer", "Fatura").mapIndexed { i, n -> Categoria(i + 1L, n, TipoTransacao.DESPESA) } +
        Categoria(4, "Salário", TipoTransacao.RECEITA)
    private val nubank = CartaoEntity(1, "Nubank", 25, 5)
    private var id = 0L
    private fun t(
        reais: Long, mes: Int, categoria: Long = 1, dia: Int = 10, nome: String? = null,
        tipo: TipoTransacao = TipoTransacao.DESPESA,
    ) = Transacao(
        id = ++id, valorCentavos = reais * 100, data = LocalDate.of(2026, mes, dia), categoriaId = categoria, tipo = tipo,
        descricao = nome,
    )

    private fun noCartao(reais: Long, anoMes: String, n: Int = 1, de: Int = 1, grupo: String? = null) =
        t(reais, 11, nome = "Tênis").copy(
            formaPagamento = FormaPagamento.CARTAO_CREDITO, cartaoId = 1, anoMes = anoMes, numeroParcela = n,
            totalParcelas = de, grupoParcelamentoId = grupo,
        )

    private fun completos(): DadosDaConversa {
        val mercado = t(640, 11, dia = 12, nome = "Mercado")
        val desde = LocalDate.of(2026, 1, 1)
        val transacoes = listOf(
            mercado, t(270, 11), t(320, 11, categoria = 2), t(3000, 11, categoria = 4, tipo = TipoTransacao.RECEITA),
            t(600, 8), t(700, 9), t(800, 10), t(300, 10, categoria = 2),
            noCartao(120, "2026-11", 1, 2, "a"), noCartao(120, "2026-12", 2, 2, "a"),
        )
        return DadosDaConversa(
            transacoes, categorias,
            recorrentes = listOf(
                DespesaRecorrente(1, "Internet", 10_000, 2, 25, dataCriacao = desde, formaPagamento = FormaPagamento.DEBITO),
                DespesaRecorrente(2, "Salário", 300_000, 4, 30, TipoTransacao.RECEITA, desde),
                DespesaRecorrente(3, "Academia", 9_000, 2, 15, dataCriacao = desde),
            ),
            orcamentos = listOf(Orcamento(1, 2, "2026-11", 30_000), Orcamento(2, 1, "2026-11", 500_000)),
            recomendacoes = listOf(
                Recomendacao(CodigoRecomendacao.ASSINATURAS, Severidade.MEDIA, "Revise suas assinaturas", "", "", 9_000, null),
            ),
            atipicos = listOf(Atipico(mercado.id, 1.0, MotivoAtipico.VALOR_ALTO_NO_LOCAL, 64_000, 23_000)),
            mesAtual = YearMonth.of(2026, 11), hoje = hoje, cartoes = listOf(nubank),
            metas = listOf(Meta(1, "Viagem", 500_000, 120_000)),
            investimentos = listOf(InvestimentoEntity(1, "CDB", "Renda fixa", 800_000, LocalDate.of(2026, 5, 2))),
            afazeres = listOf(
                AfazerEntity(1, LocalDate.of(2026, 11, 22), "pagar condomínio"),
                AfazerEntity(2, LocalDate.of(2026, 11, 18), "ligar no banco"),
                AfazerEntity(3, LocalDate.of(2026, 11, 19), "feito", concluido = true),
            ),
            nome = "Ana",
        )
    }

    @Test fun resumoCompleto() {
        assertEquals(
            """
            RESUMO (valores em reais)
            Hoje: 20/11/2026. Mês aberto: novembro. Nome: Ana.
            Categorias: de gasto Comida, Lazer; de ganho Salário
            Novembro até hoje: gastos R$ 1.230; ganhos R$ 3.000; sobra R$ 1.770. Previsão no fim do mês: gastos R$ 2.155.
            Categorias em novembro (média de agosto a outubro):
            - Comida R$ 910 (média R$ 700)
            - Lazer R$ 320 (média R$ 100)
            Orçamentos: Lazer R$ 320 de R$ 300 (estourado)
            Cartões:
            - Nubank: fatura de novembro R$ 120 em aberto, fecha 25/11, vence 05/12
            Parcelas: 1 compra em andamento, R$ 120 por mês
            Fixos nos próximos 10 dias: 25/11 Internet R$ 100; 30/11 Salário +R$ 3.000
            Metas: Viagem R$ 1.200 de R$ 5.000
            Investimentos: R$ 8.000 (Renda fixa R$ 8.000)
            Fora do padrão: 12/11 Mercado R$ 640 (costume R$ 230)
            Afazeres: 18/11 ligar no banco (atrasado); 22/11 pagar condomínio
            Para economizar: Revise suas assinaturas (R$ 90 por mês)
            """.trimIndent(),
            ResumoParaIa.montar(completos()).frase,
        )
    }

    @Test fun todoNumeroDoResumoPassaNoVerificador() {
        val resumo = ResumoParaIa.montar(completos())
        for (linha in resumo.frase.lines()) {
            assertTrue(linha, Verificador.verificarFrase(linha, listOf(resumo), null).first)
        }
    }

    @Test fun semDadosSoSobramOCabecalhoEODia() {
        val vazio = DadosDaConversa(
            emptyList(), categorias, emptyList(), emptyList(), emptyList(), emptyList(), YearMonth.of(2026, 11), hoje,
        )
        assertEquals(
            "RESUMO (valores em reais)\nHoje: 20/11/2026. Mês aberto: novembro.",
            ResumoParaIa.montar(vazio.copy(categorias = emptyList())).frase,
        )
    }

    @Test fun fixoDoComecoDoMesSeguinteEntraNoFimDoMes() {
        val luz = DespesaRecorrente(9, "Luz", 8_000, 2, 3)
        val r = ResumoParaIa.montar(completos().copy(hoje = LocalDate.of(2026, 11, 28), recorrentes = listOf(luz))).frase
        assertTrue(r, "Fixos nos próximos 10 dias: 03/12 Luz R$ 80\n" in r)
    }

    @Test fun nomeDeCategoriaComNumeroNaoVaiParaOVerificadorComoValorSolto() {
        val carro = completos().copy(categorias = categorias + Categoria(5, "Carro 2", TipoTransacao.DESPESA))
        val r = ResumoParaIa.montar(carro)
        assertTrue(Verificador.verificarFrase("Você tem a categoria Carro 2.", listOf(r), null).first)
    }

    @Test fun mesAbertoDiferenteDeHojeNaoDizAteHojeNemPreve() {
        val r = ResumoParaIa.montar(completos().copy(mesAtual = YearMonth.of(2026, 10))).frase
        assertTrue(r, "\nOutubro: gastos R$ 1.100; ganhos R$ 0; gastou R$ 1.100 a mais do que ganhou.\n" in r)
        assertTrue(r, "Categorias em outubro (média de agosto a setembro):" in r)
    }
}
