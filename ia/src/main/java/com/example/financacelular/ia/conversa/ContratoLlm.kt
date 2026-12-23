package com.example.financacelular.ia.conversa

import android.content.Context
import com.example.financacelular.dominio.modelo.FormaPagamento
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.ia.calculos.Agrupamento
import com.example.financacelular.ia.calculos.Consulta
import com.example.financacelular.ia.calculos.Fato
import com.example.financacelular.ia.calculos.Intencao
import com.example.financacelular.ia.calculos.Medida
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.YearMonth
import java.util.Locale

data class Chamada(
    val ferramenta: String,
    val mes: YearMonth?,
    val categoriaId: Long?,
    val consulta: Consulta? = null,
    val valorCentavos: Long? = null,
    /** Código de período (`atipicos`, `poupanca`). */
    val periodo: String? = null,
    /** O que falta (`perguntar`). */
    val falta: String? = null,
    /** Cartão pedido em `fatura`. */
    val cartaoId: Long? = null,
)

/** Contrato com o LLM local: prompts e gramática idênticos byte a byte aos de `ia/llm/contrato.py` (no MotApp-treino). */
class ContratoLlm(json: String) {
    private class Ferramenta(val nome: String, val intencao: Intencao, val campos: List<String>, val obrigatorios: List<String>)

    private val raiz = JSONObject(json)
    private val sistemaPlano = raiz.getString("sistema_plano")
    private val sistemaResposta = raiz.getString("sistema_resposta")
    private val valores: Map<String, List<String>> = raiz.getJSONObject("valores").let { v ->
        v.keys().asSequence().associateWith { v.getJSONArray(it).textos() }
    }
    private val ferramentas: List<Ferramenta> = raiz.getJSONArray("ferramentas").let { a ->
        (0 until a.length()).map {
            val f = a.getJSONObject(it)
            Ferramenta(
                f.getString("nome"), Intencao.valueOf(f.getString("intencao")),
                f.getJSONArray("campos").textos(), f.getJSONArray("obrigatorios").textos(),
            )
        }
    }

    /** Versão do contrato: o modelo precisa ter sido treinado para ela. */
    val versao: Int = raiz.getInt("contrato")

    val textoRecusa: String = raiz.getString("texto_recusa")

    /** Início fixo de cada prompt (o turno de sistema): o motor guarda o processamento dele entre gerações. */
    val prefixoPlano: String = turno("system", sistemaPlano)
    val prefixoResposta: String = turno("system", sistemaResposta)

    fun promptPlano(
        pergunta: String, mesAtual: YearMonth, categorias: List<String>, historico: List<Pair<String, String>>,
        cartoes: List<String> = emptyList(),
    ): String {
        val texto = StringBuilder(prefixoPlano)
        for ((p, plano) in historico.takeLast(2)) {
            texto.append(turno("user", "Pergunta: $p")).append(turno("assistant", plano))
        }
        val usuario = "Mês atual: " + nomeDoMes(mesAtual) + " (" + mesAtual + ")\n" +
            "Categorias: " + categorias.joinToString(", ") + "\n" +
            (if (cartoes.isEmpty()) "" else "Cartões: " + cartoes.joinToString(", ") + "\n") +
            "Pergunta: " + pergunta
        return texto.append(turno("user", usuario)).append("<|im_start|>assistant\n").toString()
    }

    /** [conversa] = (pergunta, resposta mostrada) das trocas anteriores; só as 2 últimas entram, cortadas. */
    fun promptResposta(pergunta: String, fatos: List<Fato>, conversa: List<Pair<String, String>> = emptyList()): String {
        val linhas = fatos.withIndex().joinToString("") { (i, f) -> "${i + 1}. ${f.frase}\n" }
        val usuario = "Pergunta: $pergunta\nFatos:\n" + linhas.trimEnd('\n')
        val antes = conversa.takeLast(2).joinToString("") { (p, r) ->
            turno("user", "Pergunta: $p") + turno("assistant", r.take(MAX_RESPOSTA_NA_CONVERSA))
        }
        return prefixoResposta + antes + turno("user", usuario) + "<|im_start|>assistant\n"
    }

    fun gramaticaPlano(mesAtual: YearMonth, categorias: List<String>, cartoes: List<String> = emptyList()): String {
        // sem categorias ou sem cartões: o campo some
        val semCampo = listOfNotNull("categoria".takeIf { categorias.isEmpty() }, "cartao".takeIf { cartoes.isEmpty() })
        val fs = ferramentas.map { Ferramenta(it.nome, it.intencao, it.campos - semCampo.toSet(), it.obrigatorios) }
        val meses = (0 until MESES_NA_GRAMATICA).map { mesAtual.minusMonths(it.toLong()).toString() }
        fun opcoes(lista: List<String>) = lista.joinToString(" | ") { gbnf("\"" + it + "\"") }
        val regras = ArrayList<String>()
        regras.add(
            "root ::= " + gbnf("{\"chamadas\":[") + " (chamada (" + gbnf(",") + " chamada){0," + (MAX_CHAMADAS - 1) + "})? " + gbnf("]}"),
        )
        regras.add("chamada ::= " + fs.joinToString(" | ") { "c-" + it.nome.replace("_", "-") })
        for (f in fs) {
            var corpo = gbnf("{\"f\":\"" + f.nome + "\"")
            for (campo in f.campos) {
                val regra = if (f.nome == "fatura" && campo == "mes") "mes-fatura" else REGRA_DO_CAMPO[campo] ?: campo
                val parte = gbnf(",\"" + campo + "\":") + " " + regra
                corpo += " " + if (campo in f.obrigatorios) parte else "($parte)?"
            }
            corpo += " " + gbnf("}")
            regras.add("c-" + f.nome.replace("_", "-") + " ::= " + corpo)
        }
        regras.add("mes ::= " + opcoes(listOf("atual", "anterior") + meses))
        regras.add("mes-fatura ::= " + gbnf("\"proximo\"") + " | mes")
        regras.add("tipo ::= " + opcoes(valores.getValue("tipo")))
        val anos = (0 until ANOS_NA_GRAMATICA).map { (mesAtual.year - it).toString() }
        regras.add("periodo ::= " + opcoes(valores.getValue("periodo") + anos + meses))
        regras.add("pagamento ::= " + opcoes(valores.getValue("pagamento")))
        regras.add("dia-semana ::= " + opcoes(valores.getValue("dia_semana")))
        regras.add(REGRA_DIA)
        regras.add("agrupar ::= " + opcoes(valores.getValue("agrupar")))
        regras.add("medida ::= " + opcoes(valores.getValue("medida")))
        regras.add("falta ::= " + opcoes(valores.getValue("falta")))
        regras.add(REGRA_TEXTO)
        regras.add(REGRA_VALOR)
        if (categorias.isNotEmpty()) {
            regras.add("categoria ::= " + categorias.joinToString(" | ") { gbnf(jsonString(it)) })
        }
        if (cartoes.isNotEmpty()) {
            regras.add("cartao ::= " + cartoes.joinToString(" | ") { gbnf(jsonString(it)) })
        }
        return regras.joinToString("\n") + "\n"
    }

    /** null = JSON inválido; lista vazia = fora do escopo. Descarta chamada com campo inválido ou obrigatório ausente. */
    fun lerPlano(
        json: String, mesAtual: YearMonth, categorias: Map<Long, String>, cartoes: Map<Long, String> = emptyMap(),
    ): List<Chamada>? {
        val chamadas: JSONArray = try {
            JSONObject(json).getJSONArray("chamadas")
        } catch (_: Exception) {
            return null
        }
        val porNome = categorias.entries.associate { it.value to it.key }
        val cartaoPorNome = cartoes.entries.associate { it.value to it.key }
        val lidas = (0 until minOf(chamadas.length(), MAX_CHAMADAS)).mapNotNull { i ->
            chamadas.optJSONObject(i)?.let { lerChamada(it, mesAtual, porNome, cartaoPorNome) }
        }
        // perguntar só vale sozinho: com alguma consulta válida, responde a consulta
        val consultas = lidas.filter { it.ferramenta != "perguntar" }
        return consultas.ifEmpty { lidas.take(1) }
    }

    private fun lerChamada(
        c: JSONObject, mesAtual: YearMonth, porNome: Map<String, Long>, cartaoPorNome: Map<String, Long>,
    ): Chamada? {
        val f = ferramentas.firstOrNull { it.nome == c.optString("f") } ?: return null
        fun campo(n: String): String? = if (n in f.campos && c.has(n) && !c.isNull(n)) c.get(n).toString() else null
        if (f.obrigatorios.any { campo(it) == null }) return null
        val mes = if ("mes" in f.campos) lerMes(campo("mes") ?: "atual", mesAtual) ?: return null else null
        val categoriaId = campo("categoria")?.let { porNome[it] ?: return null }
        fun emCentavos(v: String) = v.toBigDecimalOrNull()?.movePointRight(2)?.toLong()?.takeIf { it > 0 }
        val centavos = campo("valor")?.let { emCentavos(it) ?: return null }
        val cartaoId = campo("cartao")?.let { cartaoPorNome[it] ?: return null }
        fun periodo(v: String) = v.takeIf {
            it in valores.getValue("periodo") || ANO.matches(it) || runCatching { YearMonth.parse(it) }.isSuccess
        }
        if (f.nome != "consultar") {
            val quando = if ("periodo" in f.campos) periodo(campo("periodo") ?: "atual") ?: return null else null
            val falta = campo("falta")?.takeIf { it in valores.getValue("falta") }
            if ("falta" in f.campos && falta == null) return null
            return Chamada(f.nome, mes, categoriaId, valorCentavos = centavos, periodo = quando, falta = falta, cartaoId = cartaoId)
        }
        fun opcao(n: String, padrao: String?): Pair<Boolean, String?> {
            val v = campo(n) ?: padrao
            return (v == null || v in valores.getValue(n)) to v
        }
        val (tipoOk, tipo) = opcao("tipo", "despesa")
        val (grupoOk, grupo) = opcao("agrupar", null)
        val (medidaOk, medida) = opcao("medida", "total")
        if (!tipoOk || !grupoOk || !medidaOk) return null
        // média mensal sem período dito: um mês só seria o próprio total
        val semRecorte = listOf("dia", "ate_mes", "comparar_com").all { campo(it) == null }
        val quando = periodo(campo("periodo") ?: if (medida == "media" && semRecorte) "ultimos_6" else "atual") ?: return null
        val comparar = campo("comparar_com")?.let { periodo(it) ?: return null }
        val texto = campo("texto")?.trim()?.takeIf { it.isNotEmpty() && it.length <= 30 }
        if (campo("texto") != null && texto == null) return null
        fun dia(n: String): Int? = campo(n)?.toIntOrNull()?.takeIf { it in 1..31 }
        if (listOf("dia", "ate_dia").any { campo(it) != null && dia(it) == null }) return null
        val diaSemana = campo("dia_semana")?.let { v ->
            valores.getValue("dia_semana").indexOf(v).takeIf { it >= 0 }?.let { DayOfWeek.of(it + 1) } ?: return null
        }
        val pagamento = campo("pagamento")?.let { FORMAS[it] ?: return null }
        val acima = campo("acima")?.let { emCentavos(it) ?: return null }
        val abaixo = campo("abaixo")?.let { emCentavos(it) ?: return null }
        // o fim em outro mês só vale quando o período de partida é um mês
        val ateMes = campo("ate_mes")?.let { lerMes(it, mesAtual) ?: return null }
            ?.takeIf { quando == "atual" || quando == "anterior" || runCatching { YearMonth.parse(quando) }.isSuccess }
        // o modelo às vezes procura o nome de uma categoria como texto ("lanche"): vale a categoria
        val citada = texto?.takeIf { categoriaId == null && tipo == "despesa" }
            ?.let { dito -> porNome.entries.firstOrNull { soPalavras(it.key) == soPalavras(dito) }?.value }
        val consulta = Consulta(
            tipo = if (tipo == "receita") TipoTransacao.RECEITA else TipoTransacao.DESPESA,
            periodo = quando,
            categoriaId = categoriaId ?: citada,
            texto = texto.takeIf { citada == null },
            agrupar = grupo?.let { Agrupamento.valueOf(it.uppercase(Locale.ROOT)) },
            medida = Medida.valueOf(medida!!.uppercase(Locale.ROOT)),
            compararCom = comparar,
            dia = dia("dia"),
            ateDia = dia("ate_dia")?.takeIf { dia("dia") != null || ateMes != null },
            ateMes = ateMes,
            diaSemana = diaSemana,
            pagamento = pagamento,
            cartaoId = cartaoId,
            acimaDe = acima,
            abaixoDe = abaixo,
        )
        return Chamada(f.nome, null, consulta.categoriaId, consulta)
    }

    fun intencao(ferramenta: String): Intencao = ferramentas.firstOrNull { it.nome == ferramenta }?.intencao ?: Intencao.DESCONHECIDA

    private fun JSONArray.textos(): List<String> = (0 until length()).map { getString(it) }

    private fun lerMes(texto: String, mesAtual: YearMonth): YearMonth? = when (texto) {
        "atual" -> mesAtual
        "anterior" -> mesAtual.minusMonths(1)
        "proximo" -> mesAtual.plusMonths(1)
        else -> try {
            YearMonth.parse(texto)
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private const val MAX_CHAMADAS = 4
        private const val MESES_NA_GRAMATICA = 24
        private const val MAX_RESPOSTA_NA_CONVERSA = 300
        private const val ANOS_NA_GRAMATICA = 3
        private const val REGRA_DIA = "dia ::= \"3\" [0-1] | [1-2] [0-9] | [1-9]"
        private val ANO = Regex("\\d{4}")
        private val REGRA_DO_CAMPO = mapOf(
            "comparar_com" to "periodo", "ate_mes" to "mes", "ate_dia" to "dia", "dia_semana" to "dia-semana", "acima" to "valor", "abaixo" to "valor",
        )
        internal val FORMAS = mapOf(
            "debito" to FormaPagamento.DEBITO, "credito" to FormaPagamento.CARTAO_CREDITO, "dinheiro" to FormaPagamento.DINHEIRO,
        )
        private const val REGRA_TEXTO = "texto ::= \"\\\"\" [^\"\\\\\\x00-\\x1F]{1,30} \"\\\"\""
        private const val REGRA_VALOR = "valor ::= [1-9] [0-9]{0,8} (\".\" [0-9] [0-9])?"
        private val NOMES_DOS_MESES = listOf(
            "janeiro", "fevereiro", "março", "abril", "maio", "junho",
            "julho", "agosto", "setembro", "outubro", "novembro", "dezembro",
        )

        fun doAsset(context: Context): ContratoLlm =
            ContratoLlm(context.assets.open("ia/llm/contrato.json").use { it.readBytes().toString(Charsets.UTF_8) })

        private fun turno(papel: String, texto: String) = "<|im_start|>$papel\n$texto<|im_end|>\n"

        private fun nomeDoMes(mes: YearMonth) = NOMES_DOS_MESES[mes.monthValue - 1] + " de " + mes.year

        /** Literal GBNF entre aspas: escapa `\` e `"`, nada mais. */
        private fun gbnf(literal: String) = "\"" + literal.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

        /** Igual a json.dumps(ensure_ascii=False): acentos e emoji ficam literais. */
        internal fun jsonString(s: String): String {
            val sb = StringBuilder("\"")
            for (ch in s) when {
                ch == '"' -> sb.append("\\\"")
                ch == '\\' -> sb.append("\\\\")
                ch == '\n' -> sb.append("\\n")
                ch == '\r' -> sb.append("\\r")
                ch == '\t' -> sb.append("\\t")
                ch == '\b' -> sb.append("\\b")
                ch == '\u000C' -> sb.append("\\f")
                ch < ' ' -> sb.append("\\u%04x".format(ch.code))
                else -> sb.append(ch)
            }
            return sb.append('"').toString()
        }
    }
}
