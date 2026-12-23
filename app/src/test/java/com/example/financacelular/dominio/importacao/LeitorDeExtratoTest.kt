package com.example.financacelular.dominio.importacao

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.LocalDate

class LeitorDeExtratoTest {
    private fun bytes(nome: String): ByteArray =
        checkNotNull(javaClass.classLoader!!.getResourceAsStream("ia/extrato/$nome")) { nome }.use { it.readBytes() }

    private fun esperado(nome: String): List<LinhaDoExtrato> {
        val json = JSONObject(String(bytes("extrato_esperado.json"), Charsets.UTF_8))
        val arr = json.getJSONArray(nome)
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            LinhaDoExtrato(
                numero = i + 2,
                data = LocalDate.parse(o.getString("data")),
                valorCentavos = o.getLong("valor_centavos"),
                identificador = o.getString("identificador"),
                descricao = o.getString("descricao"),
            )
        }
    }

    private fun assertFormatoInvalido(b: ByteArray) {
        try {
            LeitorDeExtrato.ler(b)
            fail("esperava FormatoInvalido")
        } catch (_: FormatoInvalido) {
        }
    }

    @Test
    fun virgulaComPontoDecimal() {
        val r = LeitorDeExtrato.ler(bytes("extrato_virgula.csv"))
        assertEquals(esperado("extrato_virgula.csv"), r.linhas)
        assertTrue(r.linhasInvalidas.isEmpty())
    }

    @Test
    fun windows1252ComPontoEVirgula() {
        val r = LeitorDeExtrato.ler(bytes("extrato_ponto_e_virgula_cp1252.csv"))
        assertEquals(esperado("extrato_ponto_e_virgula_cp1252.csv"), r.linhas)
        assertTrue(r.linhasInvalidas.isEmpty())
    }

    @Test
    fun colunasFaltandoLancaFormatoInvalido() {
        assertFormatoInvalido("Data,Valor,Descrição\n01/10/2026,1.00,x\n".toByteArray())
    }

    @Test
    fun vazioLancaFormatoInvalido() {
        assertFormatoInvalido(ByteArray(0))
        assertFormatoInvalido("Data,Valor,Identificador,Descrição\n".toByteArray())
    }

    @Test
    fun linhaComDataRuimViraInvalida() {
        val csv = "Data,Valor,Identificador,Descrição\n" +
            "01/10/2026,1.00,a,um\n" +
            "32/13/2026,2.00,b,dois\n" +
            "03/10/2026,3.00,c,tres\n"
        val r = LeitorDeExtrato.ler(csv.toByteArray())
        assertEquals(listOf(3), r.linhasInvalidas)
        assertEquals(listOf("a", "c"), r.linhas.map { it.identificador })
        assertEquals(listOf(2, 4), r.linhas.map { it.numero })
    }

    @Test
    fun aspasComVirgulaNaDescricao() {
        val csv = "Data,Valor,Identificador,Descrição\n" +
            "01/10/2026,-1.50,a,\"Loja, filial \"\"1\"\"\"\n"
        val r = LeitorDeExtrato.ler(csv.toByteArray())
        assertEquals("Loja, filial \"1\"", r.linhas.single().descricao)
        assertEquals(-150L, r.linhas.single().valorCentavos)
    }

    @Test
    fun valorComMaisDeDuasCasasViraInvalido() {
        val csv = "Data,Valor,Identificador,Descrição\n" +
            "01/10/2026,1.234,a,um\n" +
            "02/10/2026,10.005,b,dois\n" +
            "03/10/2026,1355.62,c,tres\n"
        val r = LeitorDeExtrato.ler(csv.toByteArray())
        assertEquals(listOf(2, 3), r.linhasInvalidas)
        assertEquals(listOf(135562L), r.linhas.map { it.valorCentavos })
    }

    @Test
    fun aceitaCrlf() {
        val crlf = String(bytes("extrato_virgula.csv"), Charsets.UTF_8).replace("\n", "\r\n")
        val r = LeitorDeExtrato.ler(crlf.toByteArray(Charsets.UTF_8))
        assertEquals(esperado("extrato_virgula.csv"), r.linhas)
    }

    @Test fun cabecalhoDepoisDePreambulo() {
        val csv = "Extrato da conta\nGerado em 01/11/2026\n\n" +
            "Data,Valor,Identificador,Descrição\n01/10/2026,1.00,a,um\n"
        val r = LeitorDeExtrato.ler(csv.toByteArray())
        assertEquals(listOf("a"), r.linhas.map { it.identificador })
        assertEquals(listOf(5), r.linhas.map { it.numero })
        assertEquals("Nubank", r.banco)
    }

    @Test fun cabecalhoDesconhecidoLancaFormatoInvalido() {
        assertFormatoInvalido("Foo;Bar\n1;2\n".toByteArray())
    }

    @Test fun aspasNoMeioDoCampoSaoLiterais() {
        val csv = "Data,Valor,Identificador,Descrição\n" +
            "06/11/2026,-4.00,id-1,Monitor 27\" LG\n" +
            "07/11/2026,-5.00,id-2,Compra no débito - A\n" +
            "08/11/2026,-6.00,id-3,Compra no débito - B\n"
        val r = LeitorDeExtrato.ler(csv.toByteArray(Charsets.UTF_8))
        assertEquals(3, r.linhas.size)
        assertEquals("Monitor 27\" LG", r.linhas[0].descricao)
    }

    private fun nubank(vararg linhas: String) =
        LeitorDeExtrato.ler(("Data,Valor,Identificador,Descrição\n" + linhas.joinToString("") { "$it\n" }).toByteArray())

    @Test fun aspaSemParNaoEngoleAsLinhasSeguintes() {
        val r = nubank("06/11/2026,-4.00,a,\"Loja sem par", "07/11/2026,-5.00,b,Padaria", "08/11/2026,-6.00,c,Mercado")
        assertEquals(listOf("\"Loja sem par", "Padaria", "Mercado"), r.linhas.map { it.descricao })
        assertEquals(listOf(-400L, -500L, -600L), r.linhas.map { it.valorCentavos })
        assertEquals(listOf(2, 3, 4), r.linhas.map { it.numero })
        assertTrue(r.linhasInvalidas.isEmpty())
    }

    @Test fun aspaSemParNaUltimaLinha() =
        assertEquals(listOf("Padaria", "\"Loja"), nubank("06/11/2026,-4.00,a,Padaria", "07/11/2026,-5.00,b,\"Loja").linhas.map { it.descricao })

    /** Com duas, a segunda parece fechar a primeira; com três, sobra uma aberta no fim. */
    @Test fun variasAspasSemPar() {
        for (n in 2..5) {
            val r = nubank(*Array(n * 2) { i -> "06/11/2026,-4.00,id$i,${if (i % 2 == 0) "\"" else ""}Loja $i" })
            assertEquals(List(n * 2) { i -> (if (i % 2 == 0) "\"" else "") + "Loja $i" }, r.linhas.map { it.descricao })
            assertEquals(List(n * 2) { it + 2 }, r.linhas.map { it.numero })
        }
    }

    @Test fun aspaSemParAntesDeCampoComAspasCertas() {
        val r = nubank(
            "06/11/2026,-4.00,a,\"Loja", "07/11/2026,-5.00,b,\"Bar, filial \"\"1\"\"\"",
            "08/11/2026,-6.00,c,Monitor 27\" LG", "09/11/2026,-7.00,d,\"duas\nlinhas\"", "10/11/2026,-8.00,e,Fim",
        )
        assertEquals(listOf("\"Loja", "Bar, filial \"1\"", "Monitor 27\" LG", "duas\nlinhas", "Fim"), r.linhas.map { it.descricao })
        assertEquals(listOf(2, 3, 4, 5, 7), r.linhas.map { it.numero })
    }

    @Test fun avisoDeLinhaInvalidaDepoisDaAspaSemParTemONumeroCerto() {
        val r = nubank("06/11/2026,-4.00,a,\"Loja", "32/13/2026,-5.00,b,Ruim", "08/11/2026,-6.00,c,Fim")
        assertEquals(listOf(3), r.linhasInvalidas)
        assertEquals(listOf(2, 4), r.linhas.map { it.numero })
    }

    @Test fun quebraDeLinhaDentroDeAspasContinuaNoCampo() {
        val r = nubank("06/11/2026,-4.00,a,\"Loja\r\ncentro, 2\"", "07/11/2026,-5.00,b,Fim")
        assertEquals(listOf("Loja\r\ncentro, 2", "Fim"), r.linhas.map { it.descricao })
        assertEquals(listOf(2, 4), r.linhas.map { it.numero })
    }

    /** Uma aspa sem par por linha, cerca de 5 MB: reler tudo a cada aspa levaria horas. */
    @Test(timeout = 60_000) fun arquivoGrandeComAspaSemParEmTodaLinha() {
        val n = 150_000
        val r = nubank(*Array(n) { "06/11/2026,-4.00,id$it,\"Loja" })
        assertEquals(n, r.linhas.size)
        assertEquals(n + 1, r.linhas.last().numero)
    }

    @Test fun interComPreambulo() {
        val r = LeitorDeExtrato.ler(bytes("extrato_inter.csv"))
        assertEquals("Inter", r.banco)
        assertEquals(7, r.linhas.size)
        assertTrue(r.linhasInvalidas.isEmpty())
        val primeira = r.linhas.first()
        assertEquals(LocalDate.of(2026, 11, 10), primeira.data)
        assertEquals(-3000L, primeira.valorCentavos)
        assertEquals("Pix enviado - Fulano De Tal", primeira.descricao)
        assertEquals(7, primeira.numero)
        assertTrue(primeira.identificador.startsWith("inter:"))
    }

    @Test fun valorComMilhar() =
        assertEquals(123456L, LeitorDeExtrato.ler(bytes("extrato_inter.csv")).linhas[5].valorCentavos)

    @Test fun comprasIguaisNoMesmoDiaTemIdsDiferentes() {
        val ids = LeitorDeExtrato.ler(bytes("extrato_inter.csv")).linhas.map { it.identificador }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test fun idNaoDependeDaPosicao() {
        val linhas = String(bytes("extrato_inter.csv"), Charsets.UTF_8).lines()
        val iCab = linhas.indexOfFirst { it.startsWith("Data Lan") }
        // Mesmas linhas sem o preâmbulo e sem a primeira linha de dados: os demais ids não mudam.
        val recortado = (listOf(linhas[iCab]) + linhas.drop(iCab + 2)).joinToString("\n")
        val antes = LeitorDeExtrato.ler(bytes("extrato_inter.csv")).linhas.drop(1).map { it.identificador }
        val depois = LeitorDeExtrato.ler(recortado.toByteArray()).linhas.map { it.identificador }
        assertEquals(antes, depois)
    }

    @Test fun linhasTotalmenteIguaisNaoSomem() {
        val csv = "Data Lançamento;Histórico;Descrição;Valor;Saldo\n" +
            "10/11/2026;Compra no débito;X;-1,00;5,00\n" +
            "10/11/2026;Compra no débito;X;-1,00;5,00\n"
        val ids = LeitorDeExtrato.ler(csv.toByteArray()).linhas.map { it.identificador }
        assertEquals(2, ids.toSet().size)
        assertTrue(ids[1].startsWith(ids[0] + "#"))
    }

    @Test fun nubankComIdRepetidoNaoGanhaSufixo() {
        val csv = "Data,Valor,Identificador,Descrição\n01/10/2026,1.00,a,um\n02/10/2026,2.00,a,dois\n"
        assertEquals(listOf("a", "a"), LeitorDeExtrato.ler(csv.toByteArray()).linhas.map { it.identificador })
    }
}
