package com.example.financacelular.importacao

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
}
