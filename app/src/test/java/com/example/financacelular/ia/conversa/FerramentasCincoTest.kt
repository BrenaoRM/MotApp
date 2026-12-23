package com.example.financacelular.ia.conversa

import com.example.financacelular.dominio.modelo.AfazerEntity
import com.example.financacelular.dominio.modelo.CartaoEntity
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.FormaPagamento
import com.example.financacelular.dominio.modelo.Meta
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao
import com.example.financacelular.ia.GoldenIa
import com.example.financacelular.ia.calculos.DadosDaConversa
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** Cada função do contrato 5, da chamada lida ao resultado que volta para o modelo. */
class FerramentasCincoTest {
    private val contrato = ContratoCinco(GoldenIa.asset("llm/contrato5.json").readText(Charsets.UTF_8))
    private val ferramentas = FerramentasCinco(contrato)
    private val hoje = LocalDate.of(2026, 11, 20)
    private val categorias = listOf("Comida", "Lazer", "Fatura").mapIndexed { i, n -> Categoria(i + 1L, n, TipoTransacao.DESPESA) } +
        Categoria(4, "Salário", TipoTransacao.RECEITA)
    private var id = 0L
    private fun t(
        reais: Long, mes: Int, categoria: Long = 1, tipo: TipoTransacao = TipoTransacao.DESPESA, nome: String? = null,
        dia: Int = 10,
    ) = Transacao(
        id = ++id, valorCentavos = reais * 100, data = LocalDate.of(2026, mes, dia), categoriaId = categoria, tipo = tipo,
        descricao = nome,
    )

    private val dados = DadosDaConversa(
        listOf(
            t(900, 11, nome = "Mercado"), t(300, 11, 2, nome = "Cinema", dia = 14),
            t(3000, 11, 4, TipoTransacao.RECEITA), t(700, 10), t(2000, 10, 4, TipoTransacao.RECEITA),
            t(50, 11).copy(formaPagamento = FormaPagamento.CARTAO_CREDITO, cartaoId = 2, anoMes = "2026-11"),
        ),
        categorias, emptyList(), emptyList(), emptyList(), emptyList(), YearMonth.of(2026, 11), hoje,
        cartoes = listOf(CartaoEntity(1, "Nubank", 25, 5), CartaoEntity(2, "Inter", 25, 5)),
        metas = (1..8L).map { Meta(it, "Meta $it", 100_000, it * 1_000) },
        afazeres = listOf(AfazerEntity(1, LocalDate.of(2026, 11, 19), "pagar luz", concluido = true)),
    )

    private fun executar(funcao: String, vararg args: Pair<String, String>) =
        ferramentas.executar(ChamadaCinco(funcao, mapOf(*args)), dados).frase

    @Test fun nomesSemACategoriaFatura() = assertEquals(
        NomesDaPessoa(listOf("Comida", "Lazer"), listOf("Salário"), listOf("Nubank", "Inter")),
        ferramentas.nomes(dados),
    )

    @Test fun semArgumentoObrigatorioNadaEConsultado() {
        assertEquals("FALTA: periodo", executar("consultar", "categoria" to "Comida"))
        assertEquals("FALTA: cartao", executar("fatura"))
        assertEquals("FALTA: periodo", executar("poupanca"))
        assertEquals("ERRO: categoria inválido", executar("consultar", "periodo" to "atual", "categoria" to "Pets"))
    }

    @Test fun consultarComOsFiltros() {
        assertEquals("Em novembro você gastou R$ 900 em Comida.", executar("consultar", "periodo" to "atual", "categoria" to "Comida"))
        assertEquals(
            "De 12 a 15 de novembro você gastou R$ 300.",
            executar("consultar", "periodo" to "atual", "dia" to "12", "ate_dia" to "15"),
        )
        val semana = executar("consultar", "periodo" to "tudo", "agrupar" to "mes")
        assertTrue(semana, "outubro R$ 700" in semana && "novembro R$ 1.200" in semana)
    }

    @Test fun categoriaDeGanhoVaiParaOsGanhosSemPrecisarDizerOTipo() = assertEquals(
        "Em novembro você recebeu R$ 3.000 em Salário.",
        executar("consultar", "periodo" to "atual", "categoria" to "Salário"),
    )

    @Test fun textoIgualAoNomeDaCategoriaValeComoCategoria() = assertEquals(
        "Em novembro você gastou R$ 300 em Lazer.",
        executar("consultar", "periodo" to "atual", "texto" to "lazer"),
    )

    @Test fun poupancaDeTudoEOSaldoAcumulado() =
        assertTrue(executar("poupanca", "periodo" to "tudo").startsWith("De outubro a novembro: ganhos R$ 5.000"))

    @Test fun outrasFuncoes() {
        assertTrue(executar("fatura", "cartao" to "Inter").startsWith("Fatura de novembro: Inter R$ 50"))
        assertTrue(executar("cartoes").startsWith("Cartões:\n- Nubank: sem compras"))
        assertTrue("Meta 1 R$ 10" in executar("metas"))
        assertEquals("Afazeres (ontem):\n- 19/11 pagar luz (feito)", executar("agenda", "periodo" to "ontem", "concluidos" to "true"))
        assertTrue(executar("simular", "categoria" to "Comida", "percentual" to "20").contains("para R$ 720"))
        assertTrue(executar("posso_gastar", "valor" to "100").contains("R$ 100"))
        assertEquals("Não há orçamento definido para outubro.", executar("orcamentos", "mes" to "anterior"))
        assertEquals("Não há gastos nem ganhos fixos cadastrados.", executar("recorrentes"))
        assertTrue(executar("atipicos", "periodo" to "tudo").contains("fora do padrão"))
        for (f in listOf("parcelas", "divergencias", "projecao_mes", "resumo_do_mes", "como_economizar", "investimentos", "saldo", "explicar_mudanca")) {
            val r = executar(f)
            assertTrue("$f: $r", r.isNotBlank() && !r.startsWith("ERRO") && !r.startsWith("FALTA") && "Ainda não sei" !in r)
        }
    }

    @Test fun registrarGastoSoAvisaQueNadaFoiGravado() {
        val r = ferramentas.executar(ChamadaCinco("registrar_gasto", mapOf("valor" to "12.50", "descricao" to "lanche")), dados)
        assertEquals("Cartão de confirmação na tela, com R$ 12,50. Nada foi gravado ainda.", r.frase)
        assertTrue(Verificador.verificarFrase("São R$ 12,50.", listOf(r), null).first)
        assertEquals("Cartão de confirmação na tela. Nada foi gravado ainda.", executar("registrar_gasto"))
    }
}
