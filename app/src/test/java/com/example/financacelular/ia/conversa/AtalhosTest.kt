package com.example.financacelular.ia.conversa

import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class AtalhosTest {
    private val hoje = LocalDate.of(2026, 11, 28)
    private val dados = listOf(
        Transacao(id = 1, valorCentavos = 200_000, data = hoje, categoriaId = 1, tipo = TipoTransacao.RECEITA),
        Transacao(id = 2, valorCentavos = 300_000, data = hoje, categoriaId = 2, tipo = TipoTransacao.DESPESA),
    )

    private fun r(texto: String) = Atalhos.responder(texto, dados, emptyList(), YearMonth.of(2026, 11), hoje)

    @Test
    fun `o que voce consegue fazer explica o assistente e nao recusa`() {
        val resposta = r("O que você consegue fazer?")!!
        assertEquals(false, resposta.recusa)
        assertTrue("economizar" in resposta.texto)
    }

    @Test
    fun `pedido de ajuda com gastos segue para o assistente`() {
        assertNull(r("Você vai me ajudar a diminuir os gastos?"))
    }

    @Test
    fun `cumprimento tem resposta`() {
        listOf("oi", "Oi tudo bem com você?", "olá, bom dia!").forEach { assertTrue(it, r(it)!!.texto.startsWith("Oi!")) }
    }

    @Test
    fun `cumprimento usa o primeiro nome e varia`() {
        fun oi(v: Int) = Atalhos.responder("oi", dados, emptyList(), YearMonth.of(2026, 11), hoje, "Ana Souza", v)!!.texto
        assertTrue(oi(0), oi(0).startsWith("Oi, Ana! "))
        assertTrue(oi(0) != oi(1))
    }

    @Test
    fun `perguntas sobre os dados seguem para o assistente`() {
        listOf(
            "oi, quanto gastei este mês?", "Com o que eu mais gastei em comida e qual dia?", "como posso economizar",
            "quantos % da comida foi no mercado", "quanto custou o botijão",
        ).forEach { assertNull(it, r(it)) }
    }

    @Test
    fun `assunto fora de financas e recusado`() {
        listOf("qual a capital da frança?", "como se faz um bolo de cenoura", "escreve um poema sobre o mar").forEach {
            assertTrue(it, r(it)!!.texto.startsWith("Só consigo ajudar"))
            assertTrue(it, r(it)!!.recusa)
        }
    }

    @Test
    fun `registra gasto com e sem valor`() {
        assertEquals(GastoPedido("Cachorro quente", null), r("Adiciona um gasto de cachorro quente")!!.gasto)
        assertEquals(GastoPedido("Cachorro quente", 1250), r("adiciona um gasto de cachorro quente de R$ 12,50")!!.gasto)
        assertEquals(GastoPedido("Mercado", 120_000), r("anota 1.200 reais no mercado")!!.gasto)
        assertEquals(GastoPedido("2 pastéis", 1800), r("lança 2 pastéis por 18 reais")!!.gasto)
    }

    private fun completar(pendente: GastoPedido, resposta: String) =
        Atalhos.completar(pendente, resposta, categorias, hoje)

    @Test
    fun `lanche escrito sozinho nao perde o nome`() {
        assertEquals(GastoPedido("Lanche", 1200), r("lanche 12")!!.gasto)
        assertEquals(GastoPedido("Lanchonete", 2000), r("lança lanchonete 20 reais")!!.gasto)
    }

    @Test
    fun `resposta curta completa o registro pendente`() {
        val semNada = GastoPedido("", null)
        assertEquals(GastoPedido("Lanche", 1200), completar(semNada, "lanche 12")!!.gasto)
        assertEquals(GastoPedido("Lanche", 1200), completar(semNada, "Foi um lanche, 12 reais")!!.gasto)
        assertEquals(GastoPedido("Uber", 2550), completar(semNada, "foi 25,50 no uber")!!.gasto)
        assertEquals("Confira e confirme: Lanche, R$ 12,00.", completar(semNada, "lanche 12")!!.texto)
        val lanche = GastoPedido("Lanche", null)
        listOf("12", "12 reais", "foi 12 reais", "custou 12", "R$ 12,00", "uns 12 reais", "o valor é 12", "foi 12 no dinheiro")
            .forEach { assertEquals(it, GastoPedido("Lanche", 1200), completar(lanche, it)?.gasto) }
    }

    @Test
    fun `a data e a categoria ditas antes ou na resposta valem`() {
        val ontem = LocalDate.of(2026, 11, 27)
        assertEquals(GastoPedido("Lanche", 1200, ontem), completar(GastoPedido("Lanche", null), "deu 12 ontem")!!.gasto)
        assertEquals(GastoPedido("Ração", 4000, ontem, 3), completar(GastoPedido("Ração", null, ontem, 3), "40")!!.gasto)
    }

    @Test
    fun `pergunta ou outro assunto nao completa o registro`() {
        listOf(
            "quanto gastei em 2025?", "quanto gastei nos últimos 3 meses", "e nos 4 ultimos meses", "posso gastar 50",
            "meu salário é 3000", "recebi 200", "em outubro de 2025", "obrigado", "deixa pra lá",
            "adiciona uber 20 reais", "ontem", "o que gastei no dia 5",
        ).forEach { assertNull(it, completar(GastoPedido("Lanche", null), it)) }
    }

    @Test
    fun `pergunta de valor ficou curta`() {
        assertEquals("Qual foi o valor de \"Lanche\"?", r("anota um gasto de lanche")!!.texto)
    }

    @Test
    fun `porcentagem compara gasto e renda`() {
        val esperado = "Em novembro você gastou 150% do que recebeu: 50% a mais do que recebeu."
        assertEquals(esperado, r("quantos % eu gasto a mais do que eu ganho nesse mês?")!!.texto)
        assertEquals(esperado, r("e isso é quantos em porcentagem")!!.texto)
    }

    @Test
    fun `investimento com conta negativa manda ajustar antes`() {
        assertTrue(r("quanto devo investir todo mês?")!!.texto.contains("Antes de investir"))
    }

    private val categorias = listOf(
        Categoria(id = 1, nome = "Salário", tipo = TipoTransacao.RECEITA),
        Categoria(id = 2, nome = "Alimentação", tipo = TipoTransacao.DESPESA),
        Categoria(id = 3, nome = "Lazer", tipo = TipoTransacao.DESPESA),
    )

    private fun gasto(texto: String) = Atalhos.responder(texto, dados, categorias, YearMonth.of(2026, 11), hoje)?.gasto

    @Test
    fun `pedido generico de anotar abre o registro`() {
        listOf("Vamos anotar um gasto", "quero registrar uma despesa", "preciso lançar um gasto", "bora anotar um gasto")
            .forEach { assertEquals(it, GastoPedido("", null), gasto(it)) }
        assertEquals(
            "O que foi e quanto custou?",
            r("Vamos anotar um gasto")!!.texto,
        )
    }

    @Test
    fun `categoria e data ditas saem da descricao`() {
        assertEquals(
            GastoPedido("Cachorro quente", 1200, LocalDate.of(2026, 11, 27), 2),
            gasto("Adiciona cachorro quente 12 reais, Categoria alimentação no dia de ontem"),
        )
        assertEquals(
            GastoPedido("Cinema", 3000, LocalDate.of(2026, 11, 26), 3),
            gasto("anota cinema anteontem na categoria de lazer por 30 reais"),
        )
    }

    @Test
    fun `datas aceitas no registro`() {
        fun data(texto: String) = gasto(texto)!!.data
        assertEquals(hoje, data("adiciona pão 5 reais hoje"))
        assertEquals(LocalDate.of(2026, 11, 5), data("adiciona pão 12 reais no dia 5"))
        assertEquals(LocalDate.of(2026, 10, 30), data("adiciona pão 12 reais dia 30"))
        assertEquals(LocalDate.of(2026, 11, 3), data("adiciona pão 12 reais em 03/11"))
        assertEquals(LocalDate.of(2025, 12, 24), data("adiciona pão 12 reais em 24/12"))
        assertEquals(LocalDate.of(2025, 1, 2), data("adiciona pão 12 reais em 02/01/2025"))
        assertNull(data("adiciona pão 12 reais"))
        assertEquals(GastoPedido("Pão", 1200, LocalDate.of(2026, 11, 5)), gasto("adiciona pão no dia 5, 12 reais"))
        assertEquals(GastoPedido("Pão do dia", 700), gasto("adiciona pão do dia 7 reais"))
    }

    @Test
    fun `categoria que nao existe fica na descricao`() {
        assertEquals(GastoPedido("Ração categoria pet", 4000), gasto("adiciona ração categoria pet 40 reais"))
    }

    @Test
    fun `pergunta de compra valor ou nome lancado segue para o assistente`() {
        val comNome = dados + Transacao(
            id = 3, valorCentavos = 2_000, data = hoje, categoriaId = 2, tipo = TipoTransacao.DESPESA, descricao = "Starbucks",
        )
        listOf("posso pedir uma pizza?", "dá pra comprar um fone?", "e se for R$ 80?", "fui muito no Starbucks?").forEach {
            assertNull(it, Atalhos.responder(it, comNome, emptyList(), YearMonth.of(2026, 11), hoje))
        }
    }
}
