package com.example.financacelular.ia.conversa

import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.ia.GoldenIa
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Os cenários inventados que alimentam o gerador de conversas (ia/llm/gerar_conversas.py). */
class CenariosDeConversaTest {
    /** Gerados uma vez para a classe toda: o JUnit cria uma instância por teste. Os testes só leem. */
    private companion object {
        val contrato = ContratoCinco(GoldenIa.asset("llm/contrato5.json").readText(Charsets.UTF_8))
        val cenarios by lazy { (0 until 70).map { CenariosDeConversa.gerar(it, contrato) } }
        val pessoas by lazy { (0 until 140).map { it to CenariosDeConversa.pessoa(it) } }
    }

    @Test fun oMesmoNumeroDaOMesmoCenario() =
        assertEquals(CenariosDeConversa.gerar(3, contrato).toString(), CenariosDeConversa.gerar(3, contrato).toString())

    @Test fun osPerfisSeRevezamEOsMesesVariam() {
        assertEquals(CenariosDeConversa.PERFIS.toSet(), cenarios.map { it.getString("perfil") }.toSet())
        assertTrue(cenarios.map { it.getString("mes_atual") }.toSet().size >= 12)
    }

    @Test fun oResumoCabeNoOrcamentoDeTokens() {
        for (c in cenarios) {
            val resumo = c.getJSONObject("resumo").getString("frase")
            assertTrue(resumo, resumo.startsWith("RESUMO") && resumo.length < 2_600)
        }
    }

    @Test fun todaChamadaDaTabelaEValidaESegueAOrdemDoContrato() {
        for (c in cenarios) {
            val nomes = c.getJSONObject("nomes")
            fun lista(n: String) = nomes.getJSONArray(n).let { a -> (0 until a.length()).map { a.getString(it) } }
            val pessoa = NomesDaPessoa(lista("gastos"), lista("ganhos"), lista("cartoes"))
            val chamadas = c.getJSONArray("chamadas")
            for (i in 0 until chamadas.length()) {
                val linha = chamadas.getJSONObject(i)
                val ordem = linha.getJSONArray("ordem").let { a -> (0 until a.length()).map { a.getString(it) } }
                val args = LinkedHashMap<String, String>()
                ordem.forEach { args[it] = linha.getJSONObject("args").getString(it) }
                val chamada = ChamadaCinco(linha.getString("f"), args)
                assertNull("$chamada", contrato.problema(chamada, pessoa))
                val resultado = linha.getJSONObject("resultado").getString("frase")
                assertTrue("$chamada: $resultado", resultado.isNotBlank() && "Não entendi" !in resultado && "Ainda não sei" !in resultado)
                // o texto da chamada é lido de volta igual: a ordem dos parâmetros é a que a gramática aceita
                val lida = contrato.lerChamadas(contrato.turnoDoAssistente("", listOf(chamada))).single()
                assertEquals(args.keys.toList(), lida.args.keys.toList())
                assertEquals(contrato.ordemDosParametros(chamada.funcao).filter { it in args }, args.keys.toList())
            }
        }
    }

    @Test fun aTabelaCobreAsFuncoesETemVariedade() {
        val funcoes = cenarios.flatMap { c ->
            val a = c.getJSONArray("chamadas")
            (0 until a.length()).map { a.getJSONObject(it).getString("f") }
        }
        assertEquals(contrato.nomesDasFuncoes().toSet(), funcoes.toSet())
        assertTrue(cenarios.map { it.getJSONArray("chamadas").length() }.average() >= 40)
    }

    /** Gasto sobre ganho nos meses fechados. */
    private fun razoes(perfil: String) = pessoas.filter { CenariosDeConversa.PERFIS[it.first % CenariosDeConversa.PERFIS.size] == perfil }
        .mapNotNull { (_, d) ->
            val fechados = d.transacoes.filter { it.pagaFaturaDoCartaoId == null && it.anoMes!! < java.time.YearMonth.from(d.hoje).toString() }
            val ganho = fechados.filter { it.tipo == TipoTransacao.RECEITA }.sumOf { it.valorCentavos }
            if (ganho == 0L) null else fechados.filter { it.tipo == TipoTransacao.DESPESA }.sumOf { it.valorCentavos }.toDouble() / ganho
        }

    @Test fun osGastosSaoCompativeisComARendaDoPerfil() {
        for (perfil in listOf("estudante", "assalariado", "autonomo", "familia", "endividado", "poupador")) {
            val r = razoes(perfil)
            assertTrue("$perfil $r", r.all { it in 0.15..1.9 })
        }
        assertTrue(razoes("poupador").average() < 0.75)
        assertTrue(razoes("endividado").average() > 1.0)
    }

    @Test fun nenhumaCompraAvulsaPesaDemaisNaRenda() {
        for ((numero, d) in pessoas) {
            val porMes = d.transacoes.filter { it.tipo == TipoTransacao.RECEITA }.groupBy { it.anoMes }.values.map { l -> l.sumOf { it.valorCentavos } }
            if (porMes.isEmpty()) continue
            val renda = porMes.max()
            val avulsas = d.transacoes.filter {
                it.tipo == TipoTransacao.DESPESA && it.pagaFaturaDoCartaoId == null && it.grupoParcelamentoId == null && it.recorrenteId == null
            }
            val caras = avulsas.count { it.valorCentavos > renda / 4 }
            assertTrue("cenário $numero: $caras de ${avulsas.size}", caras * 20 <= avulsas.size)
        }
    }

    @Test fun oQueEFixoJaVemLancadoELigadoAoFixo() {
        for ((numero, d) in pessoas) {
            val mes = java.time.YearMonth.from(d.hoje).toString()
            for (r in d.recorrentes.filter { it.diaDoMes <= d.hoje.dayOfMonth }) {
                assertEquals("cenário $numero ${r.nome}", 1, d.transacoes.count { it.recorrenteId == r.id && it.data.toString().startsWith(mes) })
            }
            // salário com ganho fixo não aparece uma segunda vez solto
            val fixos = d.recorrentes.filter { it.tipo == TipoTransacao.RECEITA }.map { it.categoriaId }.toSet()
            assertTrue("cenário $numero", d.transacoes.none { it.categoriaId in fixos && it.recorrenteId == null })
        }
    }

    @Test fun cadaLinhaEJsonDeUmaLinha() {
        val linha = cenarios[0].toString()
        assertTrue('\n' !in linha)
        assertEquals(0, JSONObject(linha).getInt("id"))
    }
}
