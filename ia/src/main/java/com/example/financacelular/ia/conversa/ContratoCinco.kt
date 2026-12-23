package com.example.financacelular.ia.conversa

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.YearMonth

/** Uma chamada de função escrita pelo modelo; os argumentos ainda como texto, na ordem em que vieram. */
data class ChamadaCinco(val funcao: String, val args: Map<String, String>)

/** Os nomes que as chamadas podem citar. */
data class NomesDaPessoa(val gastos: List<String>, val ganhos: List<String>, val cartoes: List<String>)

/**
 * Contrato 5: conversa contínua no formato do Qwen, com chamadas de função em XML. Textos e gramática idênticos byte a
 * byte aos de `ia/llm/contrato5.py`. O `<think>` vazio fica em todas as falas do assistente, para o começo já
 * processado nunca mudar.
 */
class ContratoCinco(json: String) {
    private class Parametro(val regra: String, val descricao: String)
    private class Funcao(val nome: String, val descricao: String, val parametros: List<String>, val obrigatorios: List<String>)

    private val raiz = JSONObject(json)
    private val sistema = raiz.getString("sistema")
    private val comoChamar = raiz.getString("como_chamar")
    private val valores: Map<String, List<String>> = raiz.getJSONObject("valores").let { v ->
        v.keys().asSequence().associateWith { v.getJSONArray(it).textos() }
    }
    private val parametros: Map<String, Parametro> = raiz.getJSONObject("parametros").let { p ->
        p.keys().asSequence().associateWith {
            val o = p.getJSONObject(it)
            Parametro(o.getString("regra"), o.getString("descricao"))
        }
    }
    private val funcoes: List<Funcao> = raiz.getJSONArray("ferramentas").let { a ->
        (0 until a.length()).map {
            val f = a.getJSONObject(it)
            Funcao(
                f.getString("nome"), f.getString("descricao"),
                f.getJSONArray("parametros").textos(), f.getJSONArray("obrigatorios").textos(),
            )
        }
    }

    val versao: Int = raiz.getInt("contrato")

    fun nomesDasFuncoes(): List<String> = funcoes.map { it.nome }

    /** Os parâmetros de uma função na ordem em que a gramática os aceita. */
    fun ordemDosParametros(funcao: String): List<String> = funcoes.first { it.nome == funcao }.parametros

    /** Os valores de uma lista do contrato (`dia_semana`, `periodo`...), na ordem. */
    fun valores(nome: String): List<String> = valores.getValue(nome)

    /** O que abre o turno de sistema antes das instruções: as funções e como chamar. */
    private fun cabecalho(): String {
        val linhas = funcoes.joinToString("") { "\n" + linha(it) }
        return "<|im_start|>system\n# Tools\n\nYou have access to the following functions:\n\n<tools>" + linhas +
            "\n</tools>\n\n" + comoChamar + "\n\n"
    }

    /** O começo igual para qualquer pessoa e qualquer dia: o motor guarda o processamento dele em arquivo. */
    fun comecoFixo(): String = cabecalho() + sistema + "\n\n"

    /** O turno de sistema: funções, como chamar, instruções e o resumo da pessoa. */
    fun prefixo(resumo: String): String = cabecalho() + "$sistema\n\n$resumo".trim() + FIM

    /** A linha JSON de uma função, como o `json.dumps` do Python escreve. */
    private fun linha(f: Funcao): String {
        fun texto(s: String) = ContratoLlm.jsonString(s)
        var saida = "{\"name\": ${texto(f.nome)}, \"description\": ${texto(f.descricao)}"
        if (f.parametros.isNotEmpty()) {
            saida += ", \"parameters\": {" +
                f.parametros.joinToString(", ") { "${texto(it)}: ${texto(parametros.getValue(it).descricao)}" } + "}"
        }
        if (f.obrigatorios.isNotEmpty()) saida += ", \"required\": [" + f.obrigatorios.joinToString(", ", transform = ::texto) + "]"
        return "$saida}"
    }

    fun turnoDoUsuario(texto: String): String = "<|im_start|>user\n" + texto.trim() + FIM

    fun turnoDoAssistente(conteudo: String, chamadas: List<ChamadaCinco> = emptyList()): String {
        val dito = conteudo.trim()
        val texto = StringBuilder(ABRE_RESPOSTA).append(dito)
        chamadas.forEachIndexed { i, c ->
            if (i > 0) texto.append('\n') else if (dito.isNotEmpty()) texto.append("\n\n")
            texto.append("<tool_call>\n<function=").append(c.funcao).append(">\n")
            for ((nome, valor) in c.args) texto.append("<parameter=").append(nome).append(">\n").append(valor).append("\n</parameter>\n")
            texto.append("</function>\n</tool_call>")
        }
        return texto.append(FIM).toString()
    }

    fun turnoDosResultados(resultados: List<String>): String = "<|im_start|>user" +
        resultados.joinToString("") { "\n<tool_response>\n" + it.trim() + "\n</tool_response>" } + FIM

    /** As chamadas completas do texto (até [MAX_CHAMADAS]); parâmetro que a função não tem é descartado. */
    fun lerChamadas(texto: String): List<ChamadaCinco> = CHAMADA.findAll(texto).take(MAX_CHAMADAS).map { m ->
        val nome = m.groupValues[1]
        val conhecidos = funcoes.firstOrNull { it.nome == nome }?.parametros
        val args = LinkedHashMap<String, String>()
        for (p in PARAMETRO.findAll(m.groupValues[2])) {
            val chave = p.groupValues[1]
            if (conhecidos == null || chave in conhecidos) args[chave] = p.groupValues[2].trim()
        }
        ChamadaCinco(nome, args)
    }.toList()

    /** null = pode executar; senão o texto que volta como resultado ("FALTA: periodo", "ERRO: dia inválido"). */
    fun problema(c: ChamadaCinco, nomes: NomesDaPessoa): String? {
        val f = funcoes.firstOrNull { it.nome == c.funcao } ?: return "ERRO: função desconhecida"
        f.obrigatorios.firstOrNull { c.args[it].isNullOrEmpty() }?.let { return "FALTA: $it" }
        if (f.nome == "fatura" && c.args["cartao"].isNullOrEmpty() && nomes.cartoes.size > 1) return "FALTA: cartao"
        return f.parametros.firstOrNull { p ->
            c.args[p]?.let { !valido(f.nome, parametros.getValue(p).regra, it, nomes) } == true
        }?.let { "ERRO: $it inválido" }
    }

    private fun valido(funcao: String, regra: String, v: String, nomes: NomesDaPessoa): Boolean {
        fun inteiro(max: Int) = INTEIRO.matches(v) && v.toInt() in 1..max
        return when (regra) {
            "periodo" -> v in valores("periodo") || MES.matches(v) || ANO.matches(v) ||
                ULTIMOS.matchEntire(v)?.let { it.groupValues[1].toInt() in 1..ULTIMOS_MAXIMO } == true
            "mes" -> v == "atual" || v == "anterior" || (v == "proximo" && funcao == "fatura") || MES.matches(v)
            "categoria" -> v in if (funcao in SO_DE_GASTO) nomes.gastos else nomes.gastos + nomes.ganhos
            "cartao" -> v in nomes.cartoes
            "dia" -> inteiro(31)
            "percentual" -> inteiro(100)
            "valor" -> VALOR.matches(v) && v.toDouble() > 0
            "texto" -> v.codePointCount(0, v.length) in 1..30
            "booleano" -> v == "true" || v == "false"
            "data" -> v == "hoje" || v == "ontem" || (DATA.matches(v) && runCatching { LocalDate.parse(v) }.isSuccess)
            else -> v in valores(regra)
        }
    }

    /** Vale a partir de `<tool_call>`. Todo parâmetro é opcional: quando falta um obrigatório, o app devolve FALTA. */
    fun gramatica(mesAtual: YearMonth, nomes: NomesDaPessoa): String {
        val categorias = (nomes.gastos + nomes.ganhos).distinct()
        val sem = listOfNotNull("categoria".takeIf { categorias.isEmpty() }, "cartao".takeIf { nomes.cartoes.isEmpty() })
        val regras = ArrayList<String>()
        fun regra(nome: String) = "f-" + nome.replace("_", "-")
        regras += "root ::= chamada (" + gbnf("\n") + " chamada){0," + (MAX_CHAMADAS - 1) + "}"
        regras += "chamada ::= " + gbnf("<tool_call>\n") + " funcao " + gbnf("\n</tool_call>")
        regras += "funcao ::= " + funcoes.joinToString(" | ") { regra(it.nome) }
        for (f in funcoes) {
            // os parâmetros valem em qualquer ordem: os dados de treino misturam ordens ("agrupar" antes de "periodo"...) e
            // a ordem fixa do contrato proibia o "periodo" depois de outro parâmetro, forçando parâmetros inventados
            val opcoes = f.parametros.filter { it !in sem }.map { nome ->
                val tipo = if (f.nome == "fatura" && nome == "mes") "mes-fatura" else parametros.getValue(nome).regra
                "(" + gbnf("<parameter=$nome>\n") + " " + tipo.replace("_", "-") + " " + gbnf("\n</parameter>\n") + ")"
            }
            var corpo = gbnf("<function=" + f.nome + ">\n")
            if (opcoes.isNotEmpty()) corpo += " (" + opcoes.joinToString(" | ") + "){0,$MAX_PARAMETROS}"
            regras += regra(f.nome) + " ::= " + corpo + " " + gbnf("</function>")
        }
        val meses = (0 until MESES_NA_GRAMATICA).map { mesAtual.minusMonths(it.toLong()).toString() }
        val anos = (0 until ANOS_NA_GRAMATICA).map { (mesAtual.year - it).toString() }
        regras += "periodo ::= " + opcoes(valores("periodo")) + " | " + gbnf("ultimos_") + " ultimos | " + opcoes(anos + meses)
        regras += "ultimos ::= \"60\" | [1-5] [0-9] | [1-9]"
        regras += "mes ::= " + opcoes(listOf("atual", "anterior") + meses)
        regras += "mes-fatura ::= " + gbnf("proximo") + " | mes"
        for (nome in listOf("tipo", "agrupar", "medida", "pagamento", "dia_semana")) {
            regras += nome.replace("_", "-") + " ::= " + opcoes(valores(nome))
        }
        regras += "dia ::= \"3\" [0-1] | [1-2] [0-9] | [1-9]"
        regras += "percentual ::= \"100\" | [1-9] [0-9]?"
        regras += "valor ::= [1-9] [0-9]{0,8} (\".\" [0-9] [0-9])?"
        regras += "texto ::= [^<\\x00-\\x1F]{1,30}"
        regras += "booleano ::= \"true\" | \"false\""
        regras += "data ::= \"hoje\" | \"ontem\" | \"20\" [0-9] [0-9] \"-\" [0-1] [0-9] \"-\" [0-3] [0-9]"
        if (categorias.isNotEmpty()) regras += "categoria ::= " + opcoes(categorias)
        if (nomes.cartoes.isNotEmpty()) regras += "cartao ::= " + opcoes(nomes.cartoes)
        return regras.joinToString("\n") + "\n"
    }

    private fun JSONArray.textos(): List<String> = (0 until length()).map { getString(it) }

    companion object {
        const val ABRE_RESPOSTA = "<|im_start|>assistant\n<think>\n\n</think>\n\n"
        private const val FIM = "<|im_end|>\n"
        private const val MAX_CHAMADAS = 4
        private const val MAX_PARAMETROS = 6
        private const val MESES_NA_GRAMATICA = 24
        private const val ANOS_NA_GRAMATICA = 3
        private const val ULTIMOS_MAXIMO = 60
        private val SO_DE_GASTO = setOf("simular", "posso_gastar")
        private val CHAMADA = Regex(
            """<tool_call>\s*<function=([a-z_]+)>(.*?)</function>\s*</tool_call>""", RegexOption.DOT_MATCHES_ALL,
        )
        private val PARAMETRO = Regex("""<parameter=([a-z_]+)>(.*?)</parameter>""", RegexOption.DOT_MATCHES_ALL)
        private val MES = Regex("""[0-9]{4}-(0[1-9]|1[0-2])""")
        private val ANO = Regex("""[0-9]{4}""")
        private val ULTIMOS = Regex("""ultimos_([0-9]{1,2})""")
        private val VALOR = Regex("""[0-9]{1,9}(\.[0-9]{1,2})?""")
        private val INTEIRO = Regex("""[0-9]{1,3}""")
        private val DATA = Regex("""[0-9]{4}-[0-9]{2}-[0-9]{2}""")

        fun doAsset(context: Context): ContratoCinco =
            ContratoCinco(context.assets.open("ia/llm/contrato5.json").use { it.readBytes().toString(Charsets.UTF_8) })

        private fun gbnf(literal: String) = "\"" +
            literal.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r") + "\""

        private fun opcoes(lista: List<String>) = lista.joinToString(" | ") { gbnf(it) }
    }
}
