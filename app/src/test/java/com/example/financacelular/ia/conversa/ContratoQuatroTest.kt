package com.example.financacelular.ia.conversa

import com.example.financacelular.dominio.modelo.CartaoEntity
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.FormaPagamento
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.ia.GoldenIa
import com.example.financacelular.ia.calculos.Agrupamento
import com.example.financacelular.ia.calculos.DadosDaConversa
import com.example.financacelular.ia.calculos.Intencao
import com.example.financacelular.ia.llm.MotorDeTexto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

/** Contrato 4: datas, pagamento, cartão, valor e lista em `consultar`; `fatura`, `parcelas` e `divergencias`. */
class ContratoQuatroTest {
    private val contrato = ContratoLlm(GoldenIa.asset("llm/contrato.json").readText(Charsets.UTF_8))
    private val mes = YearMonth.of(2026, 11)
    private val cartoes = mapOf(7L to "Inter", 8L to "Nubank")

    private fun ler(chamadas: String) = contrato.lerPlano("""{"chamadas":[$chamadas]}""", mes, mapOf(1L to "Lazer"), cartoes)!!

    @Test fun versaoQuatro() = assertEquals(4, contrato.versao)

    @Test fun consultaComTodosOsRecortes() {
        val c = ler(
            """{"f":"consultar","periodo":"anterior","dia":3,"ate_dia":10,"dia_semana":"sabado","pagamento":"credito",""" +
                """"cartao":"Inter","acima":50,"abaixo":200.50,"agrupar":"lancamento"}""",
        ).single().consulta!!
        assertEquals(listOf(3, 10), listOf(c.dia, c.ateDia))
        assertEquals(DayOfWeek.SATURDAY, c.diaSemana)
        assertEquals(FormaPagamento.CARTAO_CREDITO, c.pagamento)
        assertEquals(7L, c.cartaoId)
        assertEquals(listOf(5000L, 20050L), listOf(c.acimaDe, c.abaixoDe))
        assertEquals(Agrupamento.LANCAMENTO, c.agrupar)
        assertEquals("2025", ler("""{"f":"consultar","periodo":"2025"}""").single().consulta!!.periodo)
        assertEquals(Agrupamento.DIA_SEMANA, ler("""{"f":"consultar","agrupar":"dia_semana"}""").single().consulta!!.agrupar)
    }

    @Test fun campoInvalidoDescartaAChamada() {
        listOf(
            """"cartao":"Outro"""", """"dia":0""", """"dia":32""", """"dia_semana":"feriado"""", """"pagamento":"pix"""",
            """"acima":-1""", """"periodo":"20"""",
        ).forEach { assertTrue(it, ler("""{"f":"consultar",$it}""").isEmpty()) }
        assertNull(ler("""{"f":"consultar","ate_dia":10}""").single().consulta!!.ateDia)
    }

    @Test fun consultaDeUmMesAOutro() {
        val c = ler("""{"f":"consultar","periodo":"2026-10","dia":4,"ate_mes":"atual","ate_dia":6}""").single().consulta!!
        assertEquals(mes, c.ateMes)
        assertEquals(listOf(4, 6), listOf(c.dia, c.ateDia))
        val semInicio = ler("""{"f":"consultar","periodo":"2026-08","ate_mes":"2026-10","ate_dia":6}""").single().consulta!!
        assertEquals(6, semInicio.ateDia)
        // sem um mês de partida, o fim não vale
        assertNull(ler("""{"f":"consultar","periodo":"ano","ate_mes":"2026-10"}""").single().consulta!!.ateMes)
        assertTrue(ler("""{"f":"consultar","ate_mes":"ontem"}""").isEmpty())
        assertTrue("ate_mes" in contrato.gramaticaPlano(mes, listOf("Lazer")))
    }

    @Test fun mediaSemPeriodoOlhaOsUltimosSeisMeses() {
        fun periodo(campos: String) = ler("""{"f":"consultar",$campos}""").single().consulta!!.periodo
        assertEquals("ultimos_6", periodo(""""medida":"media""""))
        // quem disse o período, o dia, o mês do fim ou pediu comparação continua como disse
        assertEquals("atual", periodo(""""medida":"media","periodo":"atual""""))
        assertEquals("2026-08", periodo(""""medida":"media","periodo":"2026-08""""))
        assertEquals("atual", periodo(""""medida":"media","dia":5"""))
        assertEquals("atual", periodo(""""medida":"media","ate_mes":"atual""""))
        assertEquals("atual", periodo(""""medida":"media","comparar_com":"anterior""""))
        assertEquals("atual", periodo(""""medida":"total""""))
    }

    @Test fun textoComNomeDeCategoriaViraACategoria() {
        val categorias = mapOf(1L to "🍔 Lanche", 2L to "Saúde")
        fun c(campos: String) =
            contrato.lerPlano("""{"chamadas":[{"f":"consultar",$campos}]}""", mes, categorias, emptyMap())!!.single()
        c(""""texto":"lanche"""").let {
            assertEquals(1L, it.categoriaId)
            assertEquals(1L, it.consulta!!.categoriaId)
            assertNull(it.consulta!!.texto)
        }
        assertEquals(2L, c(""""texto":"saude"""").consulta!!.categoriaId)
        c(""""texto":"uber"""").consulta!!.let { assertNull(it.categoriaId); assertEquals("uber", it.texto) }
        // com categoria já dita, ou em ganhos, o texto continua sendo texto
        c(""""categoria":"Saúde","texto":"lanche"""").consulta!!
            .let { assertEquals(2L, it.categoriaId); assertEquals("lanche", it.texto) }
        assertNull(c(""""tipo":"receita","texto":"lanche"""").consulta!!.categoriaId)
    }

    @Test fun ferramentasNovasSaoLidas() {
        val fatura = ler("""{"f":"fatura","mes":"proximo","cartao":"Nubank"}""").single()
        assertEquals(YearMonth.of(2026, 12), fatura.mes)
        assertEquals(8L, fatura.cartaoId)
        assertEquals(mes, ler("""{"f":"fatura"}""").single().mes)
        assertEquals("parcelas", ler("""{"f":"parcelas"}""").single().ferramenta)
        assertEquals(1L, ler("""{"f":"divergencias","mes":"anterior","categoria":"Lazer"}""").single().categoriaId)
    }

    @Test fun cartoesEntramNoPromptENaGramatica() {
        val com = contrato.promptPlano("x", mes, listOf("Lazer"), emptyList(), listOf("Inter", "Nubank"))
        assertTrue(com, "Categorias: Lazer\nCartões: Inter, Nubank\nPergunta: x" in com)
        assertFalse("Cartões:" in contrato.promptPlano("x", mes, listOf("Lazer"), emptyList()))
        assertTrue("cartao ::= " in contrato.gramaticaPlano(mes, listOf("Lazer"), listOf("Inter")))
        val sem = contrato.gramaticaPlano(mes, listOf("Lazer"))
        assertFalse(sem, "cartao" in sem)
    }

    @Test fun oAssistenteExecutaAsFerramentasNovas() {
        val dados = DadosDaConversa(
            emptyList(), listOf(Categoria(1, "Lazer", TipoTransacao.DESPESA)), emptyList(), emptyList(), emptyList(),
            emptyList(), mes, LocalDate.of(2026, 11, 20), listOf(CartaoEntity(7, "Inter", 25, 5)),
        )
        val motor = object : MotorDeTexto {
            override suspend fun gerar(prompt: String, gramatica: String?, maxTokens: Int, prefixo: String, aoPedaco: (String) -> Unit) = ""
            override fun liberar() = Unit
        }
        val assistente = AssistenteLlm(motor, contrato, 1_000)
        assertEquals(
            listOf(Intencao.FATURA, Intencao.PARCELAS, Intencao.DIVERGENCIAS),
            listOf("fatura", "parcelas", "divergencias")
                .map { assistente.executar(ler("""{"f":"$it"}""").single(), dados).ferramenta },
        )
    }
}
