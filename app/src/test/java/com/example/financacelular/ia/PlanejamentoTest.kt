package com.example.financacelular.ia

import com.example.financacelular.data.AfazerEntity
import com.example.financacelular.data.Categoria
import com.example.financacelular.data.InvestimentoEntity
import com.example.financacelular.data.Meta
import com.example.financacelular.data.TipoTransacao
import com.example.financacelular.data.Transacao
import com.example.financacelular.ia.llm.AssistenteLlm
import com.example.financacelular.ia.llm.ContratoLlm
import com.example.financacelular.ia.llm.DadosDaConversa
import com.example.financacelular.ia.llm.Fato
import com.example.financacelular.ia.llm.MotorDeTexto
import com.example.financacelular.ia.llm.TipoValor
import com.example.financacelular.ia.llm.Verificador
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** Etapa 3, parte 3: metas, investimentos e agenda. */
class PlanejamentoTest {
    private val hoje = LocalDate.of(2026, 11, 20)
    private val categorias = listOf(
        Categoria(1, "Comida", TipoTransacao.DESPESA), Categoria(2, "Salário", TipoTransacao.RECEITA),
    )
    private var id = 0L
    private fun t(reais: Long, mes: Int, tipo: TipoTransacao) = Transacao(
        id = ++id, valorCentavos = reais * 100, data = LocalDate.of(2026, mes, 5),
        categoriaId = if (tipo == TipoTransacao.RECEITA) 2 else 1, tipo = tipo,
    )

    // sobra de R$ 500 por mês em agosto, setembro e outubro
    private val lancamentos = (8..10).flatMap { listOf(t(2000, it, TipoTransacao.RECEITA), t(1500, it, TipoTransacao.DESPESA)) }

    private fun dados(
        metas: List<Meta> = emptyList(), investimentos: List<InvestimentoEntity> = emptyList(),
        afazeres: List<AfazerEntity> = emptyList(), t: List<Transacao> = lancamentos,
    ) = DadosDaConversa(
        t, categorias, emptyList(), emptyList(), emptyList(), emptyList(), YearMonth.of(2026, 11), hoje,
        metas = metas, investimentos = investimentos, afazeres = afazeres,
    )

    private fun aprovada(r: Fato) = r.also {
        var vigente: String? = null
        for (frase in Verificador.frases(r.frase)) {
            val (ok, novo) = Verificador.verificarFrase(frase, listOf(r), vigente)
            assertTrue(r.frase, ok)
            vigente = novo
        }
    }

    private fun Fato.reais() = itens.filter { it.tipo == TipoValor.REAIS }.map { it.valor }

    @Test fun metasComAndamentoEPrazoPeloQueSobra() {
        val metas = listOf(Meta(1, "Viagem", 300_000, 100_000), Meta(2, "Notebook", 400_000, 400_000))
        val r = aprovada(Planejamento.metas(dados(metas)))
        assertTrue(r.frase, "Viagem R$ 1.000 de R$ 3.000 (33%), faltam R$ 2.000" in r.frase)
        assertTrue(r.frase, "Notebook alcançada" in r.frase)
        assertTrue(r.frase, "sobra média de R$ 500 por mês, Viagem levaria 4 meses" in r.frase)
    }

    @Test fun metasSemSobraNaoPrometemPrazo() {
        val r = aprovada(Planejamento.metas(dados(listOf(Meta(1, "Viagem", 300_000, 0)), t = emptyList())))
        assertTrue(r.frase, "levaria" !in r.frase)
        assertEquals("Você não tem metas cadastradas.", Planejamento.metas(dados()).frase)
    }

    @Test fun investimentosPorTipoEAportesDoMes() {
        val inv = listOf(
            InvestimentoEntity(1, "CDB", "Renda fixa", 300_000, LocalDate.of(2026, 9, 1)),
            InvestimentoEntity(2, "Tesouro", "Renda fixa", 100_000, LocalDate.of(2026, 11, 2)),
            InvestimentoEntity(3, "PETR", "Ações", 100_000, LocalDate.of(2026, 10, 2)),
        )
        val r = aprovada(Planejamento.investimentos(dados(investimentos = inv)))
        assertTrue(r.frase, "R$ 5.000 investidos" in r.frase)
        assertTrue(r.frase, "Renda fixa R$ 4.000 (80%)" in r.frase)
        assertTrue(r.frase, "em novembro, R$ 1.000" in r.frase)
        assertEquals("Você não tem investimentos registrados.", Planejamento.investimentos(dados()).frase)
    }

    @Test fun agendaMostraAtrasadosEProximos() {
        val a = listOf(
            AfazerEntity(1, hoje.minusDays(2), "Pagar luz"), AfazerEntity(2, hoje, "Mercado"),
            AfazerEntity(3, hoje.plusDays(3), "IPVA"), AfazerEntity(4, hoje.plusDays(1), "Feito", concluido = true),
        )
        val r = aprovada(Planejamento.agenda(dados(afazeres = a)))
        assertTrue(r.frase, "Feito" !in r.frase)
        assertTrue(r.frase, "atrasados: Pagar luz (18 de novembro)" in r.frase)
        assertTrue(r.frase, "Mercado (hoje)" in r.frase && "IPVA (23 de novembro)" in r.frase)
        assertEquals("Não há afazeres pendentes na agenda.", Planejamento.agenda(dados()).frase)
    }

    @Test fun oContratoLeEExecutaAsTres() {
        val contrato = ContratoLlm(GoldenIa.asset("llm/contrato.json").readText(Charsets.UTF_8))
        val motor = object : MotorDeTexto {
            override suspend fun gerar(prompt: String, gramatica: String?, maxTokens: Int, prefixo: String, aoPedaco: (String) -> Unit) = ""
            override fun liberar() = Unit
        }
        val assistente = AssistenteLlm(motor, contrato, 1_000)
        val nomes = listOf("metas", "investimentos", "agenda")
        val lidas = contrato.lerPlano(
            """{"chamadas":[${nomes.joinToString(",") { """{"f":"$it"}""" }}]}""", YearMonth.of(2026, 11), emptyMap(),
        )!!
        assertEquals(
            listOf(Intencao.METAS, Intencao.INVESTIMENTOS, Intencao.AGENDA), lidas.map { assistente.executar(it, dados()).ferramenta },
        )
    }
}
