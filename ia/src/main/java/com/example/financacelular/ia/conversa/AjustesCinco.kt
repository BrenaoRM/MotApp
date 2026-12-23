package com.example.financacelular.ia.conversa

import com.example.financacelular.dominio.formato.NormalizacaoTexto
import com.example.financacelular.ia.calculos.Perguntas
import java.time.LocalDate
import java.time.YearMonth

private val MESES_SEM_ACENTO = Perguntas.NOMES_DOS_MESES.map { NormalizacaoTexto.semAcento(it) }
private val ANO_DITO = Regex("\\b(20[0-9]{2})\\b")
private val AAAA_MM = Regex("([0-9]{4})-(0[1-9]|1[0-2])")
private val CHAVES_DE_MES = listOf("periodo", "mes", "ate_mes", "comparar_com")
private val RELATIVO = Regex("\\b(mes passado|mes anterior|este mes|esse mes|neste mes|nesse mes|este ano|esse ano|ultimos)\\b")
private val PEDE_CATEGORIA = Regex(
    "\\b(maior(es)? fontes?|principais? fontes?|fontes? de (ganho|renda|receita|dinheiro)|" +
        "onde (eu )?(mais )?(ganhei|recebi|gastei)|maior categoria|categoria (que )?mais|" +
        "qual categoria .*(gast|ganh|receb)\\w* mais)\\b",
)
private val PEDE_GANHO = Regex("\\b(ganhei|recebi|ganho|ganhos|renda|receita|receitas|fonte de ganho|fontes de ganho)\\b")
private const val GASTO = "(gastei|gasto|gastos|gastou|despesas?)"
private const val GANHO = "(ganhei|recebi|ganho|ganhos|ganhou|receitas?|renda)"
private val MAIS_OU_MENOS = "(mais|menos)( ou (mais|menos))? (do )?que"
private val BALANCO = Regex("\\b$GASTO\\b.*\\b$MAIS_OU_MENOS\\b.*\\b$GANHO\\b|\\b$GANHO\\b.*\\b$MAIS_OU_MENOS\\b.*\\b$GASTO\\b")
private const val MAX_CHAMADAS = 4

/**
 * O que a pergunta diz com todas as letras e o plano do modelo de 2 bilhões erra: o ano de um mês dito pelo nome, o
 * resumo de um mês que não é o aberto, "maior fonte" lida como maior lançamento e "gastei mais ou menos do que ganhei"
 * sem o cruzamento. Só mexe quando a pergunta é clara; na dúvida, o plano fica como veio.
 */
internal fun ajustarChamadasCinco(
    pergunta: String, chamadas: List<ChamadaCinco>, hoje: LocalDate, ordem: (String) -> List<String>,
    anteriores: List<List<ChamadaCinco>> = emptyList(), perguntasAnteriores: List<String> = emptyList(),
): List<ChamadaCinco> {
    if (chamadas.isEmpty()) return chamadas
    val t = soPalavras(pergunta)
    var c = comFatura(t, chamadas)
    c = comMesesDoPedido(t, hoje, c)
    c = comResumoDoPeriodo(t, hoje, c)
    c = comDoisMeses(t, hoje, c)
    c = comoCategoria(t, c)
    c = comTipoDito(t, c)
    c = comTipoHerdado(t, c, anteriores, perguntasAnteriores.lastOrNull()?.let(::soPalavras))
    c = comQuantos(t, c)
    c = comMesDaMudanca(t, hoje, c)
    c = comValorDito(pergunta, c)
    c = comSaldoGeral(t, c)
    c = comIntervalo(t, hoje, c)
    c = comDiferenca(t, c)
    c = comComparacao(t, hoje, c)
    c = comDuplicados(t, c)
    c = comAnoDito(t, c)
    c = comSobraOuAgenda(t, c)
    c = comQualMes(t, c)
    val ajustadas = comBalanco(t, c).distinct()
    return ajustadas.map { c -> c.copy(args = c.args.entries.sortedBy { ordem(c.funcao).indexOf(it.key) }.associate { it.key to it.value }) }
}

private val PEDE_FATURA = Regex("\\bfaturas?\\b")
private val QUAL_MES_MAIS = Regex("\\b(qual|em qual) mes\\b.*\\b(mais|menos)\\b")
private val PERIODOS_LONGOS = Regex("^(tudo|ano|ano_anterior|ultimos_([2-9]|[1-9][0-9])|[0-9]{4})$")

/** "Soma das faturas de novembro e dezembro": o modelo às vezes consulta gastos; a fatura é a função do cartão. */
private fun comFatura(t: String, chamadas: List<ChamadaCinco>): List<ChamadaCinco> {
    if (!PEDE_FATURA.containsMatchIn(t) || chamadas.any { it.funcao == "fatura" }) return chamadas
    val simples = chamadas.all { it.funcao == "consultar" && it.args.keys.all { k -> k == "periodo" || k == "tipo" } }
    if (!simples) return chamadas
    return chamadas.map { c -> ChamadaCinco("fatura", c.args["periodo"]?.let { mapOf("mes" to it) } ?: emptyMap()) }
}

/** "Em qual mês ganhei mais?": um valor por mês, não o maior lançamento. Só em período de vários meses. */
private fun comQualMes(t: String, chamadas: List<ChamadaCinco>): List<ChamadaCinco> {
    if (!QUAL_MES_MAIS.containsMatchIn(t) || mesesCitados(t).size >= 2) return chamadas
    return chamadas.map { c ->
        val periodo = c.args["periodo"]
        if (c.funcao != "consultar" || periodo == null || !PERIODOS_LONGOS.matches(periodo) || c.args["agrupar"] == "mes") c
        else c.copy(args = LinkedHashMap(c.args).apply { remove("medida"); put("agrupar", "mes") })
    }
}

private val MES_NOMES = MESES_SEM_ACENTO.joinToString("|")
private const val DIA_DE = "(?:([0-9]{1,2}) de )?"
private const val DO_ANO = "(?: de 20[0-9]{2})?"
private val INTERVALO = Regex(
    "\\b(?:(?:de|do|desde) $DIA_DE($MES_NOMES)$DO_ANO (?:a|ate) $DIA_DE($MES_NOMES)|entre $DIA_DE($MES_NOMES)$DO_ANO e $DIA_DE($MES_NOMES))\\b",
)

/**
 * "Entre 1 de outubro e 30 de novembro", "de março a maio": um intervalo, não dois meses lado a lado. Uma só consulta,
 * do primeiro ao segundo mês; o dia só vai quando não é a ponta do mês.
 */
private fun comIntervalo(t: String, hoje: LocalDate, chamadas: List<ChamadaCinco>): List<ChamadaCinco> {
    val g = INTERVALO.find(t)?.groupValues ?: return chamadas
    val (d1, n1, d2, n2) = if (g[2].isNotEmpty()) g.subList(1, 5) else g.subList(5, 9)
    val i1 = MESES_SEM_ACENTO.indexOf(n1) + 1
    val i2 = MESES_SEM_ACENTO.indexOf(n2) + 1
    if (i1 == i2 || chamadas.none { it.funcao == "consultar" }) return chamadas
    var a1 = anoDoMesCitado(t, i1, hoje) ?: return chamadas
    val a2 = anoDoMesCitado(t, i2, hoje) ?: return chamadas
    if (YearMonth.of(a1, i1) > YearMonth.of(a2, i2)) a1 -= 1
    val base = LinkedHashMap(chamadas.first { it.funcao == "consultar" }.args).apply {
        remove("comparar_com")
        put("periodo", "%04d-%02d".format(a1, i1))
        put("ate_mes", "%04d-%02d".format(a2, i2))
        d1.toIntOrNull()?.takeIf { it != 1 }?.let { put("dia", it.toString()) }
        d2.toIntOrNull()?.takeIf { it < YearMonth.of(a2, i2).lengthOfMonth() }?.let { put("ate_dia", it.toString()) }
    }
    var posto = false
    return chamadas.mapNotNull { c ->
        when {
            c.funcao != "consultar" -> c
            !posto -> c.copy(args = base).also { posto = true }
            else -> null
        }
    }
}

private val PEDE_DIFERENCA = Regex("\\bdiferenca\\b")

private fun posicaoDoPeriodo(p: String): String? = when {
    p == "anterior" -> "0"
    p == "atual" -> "1"
    AAAA_MM.matches(p) -> "2$p"
    else -> null
}

/** "Qual a diferença entre os dois meses?": uma consulta do mês mais novo comparada com o mais velho. */
private fun comDiferenca(t: String, chamadas: List<ChamadaCinco>): List<ChamadaCinco> {
    if (!PEDE_DIFERENCA.containsMatchIn(t) || chamadas.size != 2 || chamadas.any { it.funcao != "consultar" }) return chamadas
    val (a, b) = chamadas
    val pa = a.args["periodo"]?.let { posicaoDoPeriodo(it) } ?: return chamadas
    val pb = b.args["periodo"]?.let { posicaoDoPeriodo(it) } ?: return chamadas
    if (pa == pb || pa[0] != pb[0] || a.args - "periodo" != b.args - "periodo") return chamadas
    val (velho, novo) = if (pa < pb) a to b else b to a
    return listOf(
        ChamadaCinco(
            "consultar",
            LinkedHashMap(novo.args).apply { put("comparar_com", velho.args.getValue("periodo")) },
        ),
    )
}

private val MES_ABERTO = Regex("\\b(desse|esse|este|deste|nesse|neste) mes\\b")
private val ANO_ABERTO = Regex("\\b(desse|esse|este|deste|nesse|neste) ano\\b")
private val ANO_PASSADO = Regex("\\bano (passado|anterior)\\b")
private val MES_PASSADO = Regex("\\bmes (passado|anterior)\\b")

/** "Compara novembro com outubro": o modelo mistura "anterior" com o mês dito e compara um mês com ele mesmo. */
private fun comComparacao(t: String, hoje: LocalDate, chamadas: List<ChamadaCinco>): List<ChamadaCinco> {
    val citados = mesesCitados(t)
    val (velho, novo) = when {
        citados.size == 2 && !ANO_DITO.containsMatchIn(t) ->
            citados.map { "%04d-%02d".format(anoDoMes(it, hoje), it) }.sorted()
        citados.isEmpty() && MES_ABERTO.containsMatchIn(t) && MES_PASSADO.containsMatchIn(t) -> listOf("anterior", "atual")
        citados.isEmpty() && ANO_ABERTO.containsMatchIn(t) && ANO_PASSADO.containsMatchIn(t) -> listOf("ano_anterior", "ano")
        else -> return chamadas
    }
    return chamadas.map { c ->
        if (c.funcao != "consultar" || c.args["comparar_com"] == null || c.args["ate_mes"] != null) c
        else c.copy(args = LinkedHashMap(c.args).apply { put("periodo", novo); put("comparar_com", velho) })
    }
}

/** Gasto duplicado é um lançamento estranho, não uma categoria fora da média. */
private fun comDuplicados(t: String, chamadas: List<ChamadaCinco>): List<ChamadaCinco> {
    if (!Regex("\\bduplicad[oa]s?\\b").containsMatchIn(t)) return chamadas
    return chamadas.map { c ->
        if (c.funcao != "divergencias") c
        else ChamadaCinco("atipicos", c.args["mes"]?.let { mapOf("periodo" to it) } ?: emptyMap())
    }
}

/** "Quanto gastei em 2025?": o ano dito é o período, não o ano aberto nem um texto procurado nos lançamentos. */
private fun comAnoDito(t: String, chamadas: List<ChamadaCinco>): List<ChamadaCinco> {
    val ano = ANO_DITO.findAll(t).map { it.value }.distinct().singleOrNull() ?: return chamadas
    if (mesesCitados(t).isNotEmpty()) return chamadas
    return chamadas.map { c ->
        if (c.funcao !in listOf("consultar", "poupanca") || c.args["comparar_com"] != null ||
            c.args["periodo"] !in listOf("ano", "ano_anterior", "tudo")
        ) c
        else c.copy(args = LinkedHashMap(c.args).apply { put("periodo", ano); if (get("texto") == ano) remove("texto") })
    }
}

private val AZUL_OU_VERMELHO = Regex("\\bno (azul|vermelho)\\b")
private val O_QUE_VENCE = Regex("\\bo que vence\\b")

/** "Tô no azul?" é a sobra do período, "o que vence essa semana?" é a agenda, e o compromisso de hoje é o de hoje. */
private fun comSobraOuAgenda(t: String, chamadas: List<ChamadaCinco>): List<ChamadaCinco> {
    val c = chamadas.singleOrNull() ?: return chamadas
    return when {
        c.funcao == "consultar" && AZUL_OU_VERMELHO.containsMatchIn(t) ->
            listOf(ChamadaCinco("poupanca", mapOf("periodo" to (c.args["periodo"] ?: "atual"))))
        c.funcao == "consultar" && O_QUE_VENCE.containsMatchIn(t) ->
            listOf(ChamadaCinco("agenda", c.args.filterKeys { it == "periodo" }))
        c.funcao == "agenda" && c.args["periodo"] == null && " hoje " in " $t " ->
            listOf(c.copy(args = LinkedHashMap(c.args).apply { put("periodo", "hoje") }))
        else -> chamadas
    }
}

private val DIZ_TIPO = Regex("\\b($GASTO|$GANHO|despesas?|economi\\w*)\\b")

/** "E em novembro?" depois de uma pergunta de ganhos continua sendo de ganhos. Só `receita` (gasto é o padrão). */
private fun comTipoHerdado(
    t: String, chamadas: List<ChamadaCinco>, anteriores: List<List<ChamadaCinco>>, perguntaAnterior: String?,
): List<ChamadaCinco> {
    if (DIZ_TIPO.containsMatchIn(t) || t.split(' ').size > 10) return chamadas
    val ultimo = anteriores.lastOrNull()
    // a anterior só perguntou o período ("De qual mês?"): o assunto está na pergunta dela
    val tipo = if (ultimo?.isEmpty() == true && perguntaAnterior != null && ENTROU.containsMatchIn(perguntaAnterior) &&
        !DIZ_GASTO.containsMatchIn(perguntaAnterior)) "receita"
    else ultimo?.firstOrNull { it.funcao == "consultar" && it.args["tipo"] != null }?.args?.get("tipo")
    if (tipo != "receita") return chamadas
    return chamadas.map { c ->
        val livre = c.funcao == "consultar" && c.args["tipo"] == null && c.args["categoria"] == null && c.args["texto"] == null
        if (livre) c.copy(args = LinkedHashMap(c.args).apply { put("tipo", tipo) }) else c
    }
}

private val ENTROU = Regex("\\b(entrou|entrada|entradas|recebi|ganhei|ganho|ganhos|renda|receita|receitas)\\b")
private val DIZ_GASTO = Regex("\\b$GASTO\\b")

/** "Quanto entrou em novembro?": entrada é ganho; o modelo lia "dinheiro" como forma de pagamento. */
private fun comTipoDito(t: String, chamadas: List<ChamadaCinco>): List<ChamadaCinco> {
    if (!ENTROU.containsMatchIn(t) || DIZ_GASTO.containsMatchIn(t)) return chamadas
    return chamadas.map { c ->
        if (c.funcao != "consultar" || c.args["tipo"] != null) c
        else c.copy(
            args = LinkedHashMap(c.args).apply {
                put("tipo", "receita")
                if (this["pagamento"] == "dinheiro" && " entrou " in " $t ") remove("pagamento")
            },
        )
    }
}

private val QUANTOS = Regex("\\bquantos (lancamentos|gastos|ganhos|registros|compras|pagamentos)\\b")

/** "Quantos lançamentos?" conta; não lista. */
private fun comQuantos(t: String, chamadas: List<ChamadaCinco>): List<ChamadaCinco> {
    if (!QUANTOS.containsMatchIn(t)) return chamadas
    return chamadas.map { c ->
        if (c.funcao != "consultar" || c.args["medida"] != null) c
        else c.copy(
            args = LinkedHashMap(c.args).apply {
                if (this["agrupar"] == "lancamento") remove("agrupar")
                put("medida", "quantidade")
            },
        )
    }
}

/** "Por que gastei mais em novembro que em outubro?": o mês que mudou é o mais novo dos citados. */
private fun comMesDaMudanca(t: String, hoje: LocalDate, chamadas: List<ChamadaCinco>): List<ChamadaCinco> {
    val citados = mesesCitados(t)
    if (citados.size < 2) return chamadas
    val novo = citados.map { mesCitado(t, it, hoje) ?: return chamadas }.max()
    return chamadas.map { c ->
        if (c.funcao != "explicar_mudanca" || c.args["mes"] !in listOf(null, "atual", "anterior")) c
        else c.copy(args = LinkedHashMap(c.args).apply { put("mes", novo) })
    }
}

private const val MES_NA_FALA = "(?:janeiro|fevereiro|mar[cç]o|abril|maio|junho|julho|agosto|setembro|outubro|novembro|dezembro)"

/** "1.500" e "1.500,90" (milhar com ponto), "1500", "12,50"; o "mil" depois do número multiplica. Data não é valor. */
private val NUMERO_NA_FALA = Regex(
    "(?<![0-9/,.])(?<!\\bdia )(?<!\\b$MES_NA_FALA de )" +
        "([0-9]{1,3}(?:\\.[0-9]{3})+(?:,[0-9]{1,2})?|[0-9]{1,6}(?:[.,][0-9]{1,2})?)" +
        "(?![0-9/%]|[.,][0-9]|\\s*milh(?:ão|ao|ões|oes)|\\s+de $MES_NA_FALA)(\\s*(?:mil|k)\\b)?",
    RegexOption.IGNORE_CASE,
)
private val POR_EXTENSO = mapOf(
    "meio" to 500, "cem" to 100, "cento" to 100, "duzentos" to 200, "trezentos" to 300, "quatrocentos" to 400,
    "quinhentos" to 500, "seiscentos" to 600, "setecentos" to 700, "oitocentos" to 800, "novecentos" to 900,
    "dez" to 10, "onze" to 11, "doze" to 12, "treze" to 13, "quatorze" to 14, "catorze" to 14, "quinze" to 15,
    "dezesseis" to 16, "dezessete" to 17, "dezoito" to 18, "dezenove" to 19, "vinte" to 20, "trinta" to 30,
    "quarenta" to 40, "cinquenta" to 50, "sessenta" to 60, "setenta" to 70, "oitenta" to 80, "noventa" to 90,
)
private val UNIDADES = mapOf(
    "um" to 1, "dois" to 2, "tres" to 3, "quatro" to 4, "cinco" to 5, "seis" to 6, "sete" to 7, "oito" to 8, "nove" to 9,
)
private val EXTENSO = POR_EXTENSO.keys.joinToString("|")
private val MIL_E_POR_EXTENSO = Regex(
    "(?<![0-9] )\\b([0-9]{1,3}) ?(?:mil|k)((?: e)? (?:$EXTENSO)(?: e (?:$EXTENSO))*(?: e (?:${UNIDADES.keys.joinToString("|")}))?)\\b",
)

/** "2 mil e quinhentos" = 2000 (o que o modelo lê) e 2500 (o que a pessoa disse). */
private fun milEPorExtenso(pergunta: String): Pair<Int, Int>? {
    val m = MIL_E_POR_EXTENSO.findAll(soPalavras(pergunta)).singleOrNull() ?: return null
    val milhar = m.groupValues[1].toInt() * 1000
    return milhar to milhar + m.groupValues[2].split(' ').sumOf { POR_EXTENSO[it] ?: UNIDADES[it] ?: 0 }
}
private val COM_MILHAR = Regex("[0-9]{1,3}(\\.[0-9]{3})+(,[0-9]{1,2})?")

private fun valorEscrito(numero: String, emMil: Boolean): String {
    val valor = (if (COM_MILHAR.matches(numero)) numero.replace(".", "") else numero).replace(',', '.')
    return if (emMil) valor.toBigDecimal().movePointRight(3).stripTrailingZeros().toPlainString() else valor
}

/** "Anota 12 de pão": o modelo esquece o valor que a pessoa disse; um número só na fala é o valor. */
private fun comValorDito(pergunta: String, chamadas: List<ChamadaCinco>): List<ChamadaCinco> {
    if (chamadas.none { it.funcao == "registrar_gasto" }) return chamadas
    val porExtenso = milEPorExtenso(pergunta)
    val dito = NUMERO_NA_FALA.findAll(pergunta).map { valorEscrito(it.groupValues[1], it.groupValues[2].isNotEmpty()) }
        .toList().singleOrNull()?.let { porExtenso?.second?.toString() ?: it }
    return chamadas.map { c ->
        val valor = c.args["valor"]
        val certo = when {
            c.funcao != "registrar_gasto" -> null
            valor == null -> dito
            valor.toDoubleOrNull() == porExtenso?.first?.toDouble() -> porExtenso?.second?.toString()
            else -> null
        }
        if (certo == null) c else c.copy(args = LinkedHashMap(c.args).apply { put("valor", certo) })
    }
}

private val DIZ_SALDO = Regex("\\bsaldo\\b")

/** "E o saldo geral?": sem mês, é o saldo acumulado, não a poupança de um mês. */
private fun comSaldoGeral(t: String, chamadas: List<ChamadaCinco>): List<ChamadaCinco> {
    if (!DIZ_SALDO.containsMatchIn(t) || mesesCitados(t).isNotEmpty() || RELATIVO.containsMatchIn(t)) return chamadas
    return chamadas.map { c -> if (c.funcao == "poupanca" && c.args.isEmpty()) ChamadaCinco("saldo", emptyMap()) else c }
}

private fun anoDoMes(numero: Int, hoje: LocalDate) = if (numero <= hoje.monthValue) hoje.year else hoje.year - 1

/** Os números (1..12) dos meses que a pergunta cita pelo nome. */
private fun mesesCitados(t: String) =
    MESES_SEM_ACENTO.withIndex().filter { (_, nome) -> " $nome " in " $t " }.map { it.index + 1 }

private val MES_COM_ANO = Regex("\\b(${MESES_SEM_ACENTO.joinToString("|")})(?: de| do ano de)? (20[0-9]{2})\\b")

/**
 * "novembro" sem ano é o mais recente que já passou (ou o atual); com um ano na pergunta, o ano dito, menos em "janeiro de
 * 2026 com dezembro", em que dezembro ainda não chegou e é o do ano anterior. Com dois anos, cada mês fica com o ano dito
 * junto dele; null = não dá para saber qual é o ano deste mês.
 */
private fun anoDoMesCitado(t: String, numero: Int, hoje: LocalDate): Int? {
    val anos = ANO_DITO.findAll(t).map { it.value.toInt() }.toList()
    if (anos.isEmpty()) return anoDoMes(numero, hoje)
    val juntos = mesesComAno(t)
    if (anos.distinct().size == 1) {
        val dito = juntos.singleOrNull()
        val atual = YearMonth.from(hoje)
        val virada = dito != null && dito <= atual && numero > dito.monthValue && YearMonth.of(dito.year, numero) > atual
        return if (virada) anos.first() - 1 else anos.first()
    }
    if (juntos.size != anos.size) return null
    return juntos.filter { it.monthValue == numero }.map { it.year }.distinct().singleOrNull()
}

/** Os meses ditos com o ano junto ("outubro de 2024"), na ordem da pergunta. */
private fun mesesComAno(t: String): List<YearMonth> = MES_COM_ANO.findAll(t)
    .map { YearMonth.of(it.groupValues[2].toInt(), MESES_SEM_ACENTO.indexOf(it.groupValues[1]) + 1) }.toList()

/** O mês citado como AAAA-MM; null = a pergunta tem mais de um ano e não diz qual é o deste mês. */
private fun mesCitado(t: String, numero: Int, hoje: LocalDate): String? =
    anoDoMesCitado(t, numero, hoje)?.let { "%04d-%02d".format(it, numero) }

/** Como [mesCitado]; na dúvida, o primeiro dito com ano: melhor que um mês relativo, que a pessoa não pediu. */
private fun mesCitadoOuPrimeiro(t: String, numero: Int, hoje: LocalDate): String? =
    mesCitado(t, numero, hoje) ?: mesesComAno(t).firstOrNull { it.monthValue == numero }?.toString()

private fun periodoCitado(t: String, hoje: LocalDate): String? {
    val meses = mesesCitados(t)
    meses.singleOrNull()?.let { return mesCitadoOuPrimeiro(t, it, hoje) }
    if (meses.isEmpty() && (" mes passado " in " $t " || " mes anterior " in " $t ")) return "anterior"
    return null
}

/** O modelo escreve o ano que sabe de cor ("2025-11"); o mês dito pelo nome vale o ano da pessoa. */
private fun comMesesDoPedido(t: String, hoje: LocalDate, chamadas: List<ChamadaCinco>): List<ChamadaCinco> {
    val citados = mesesCitados(t)
    if (citados.isEmpty()) return chamadas
    val unico = citados.singleOrNull()?.takeUnless { RELATIVO.containsMatchIn(t) }
    return chamadas.map { c ->
        val args = LinkedHashMap(c.args)
        for (chave in CHAVES_DE_MES) {
            val v = args[chave] ?: continue
            val m = AAAA_MM.matchEntire(v)
            if (m != null) {
                val numero = m.groupValues[2].toInt()
                val anoFoiDito = ANO_DITO.findAll(t).any { it.value == m.groupValues[1] }
                val dito = if (anoFoiDito) mesCitado(t, numero, hoje) else mesCitadoOuPrimeiro(t, numero, hoje)
                if (numero in citados && dito != null) args[chave] = dito
            } else if (unico != null && chave != "comparar_com" && (v == "atual" || v == "anterior")) {
                // o mês dito pelo nome ("de outubro") não é o relativo ao mês aberto
                mesCitadoOuPrimeiro(t, unico, hoje)?.let { args[chave] = it }
            }
        }
        c.copy(args = args)
    }
}

/** `resumo_do_mes` não tem período: com um mês pedido, o resumo é o saldo mais as categorias dele. */
private fun comResumoDoPeriodo(t: String, hoje: LocalDate, chamadas: List<ChamadaCinco>): List<ChamadaCinco> {
    val periodo = periodoCitado(t, hoje) ?: return chamadas
    return chamadas.flatMap { c ->
        if (c.funcao != "resumo_do_mes") listOf(c)
        else listOf(
            ChamadaCinco("poupanca", mapOf("periodo" to periodo)),
            ChamadaCinco("consultar", mapOf("periodo" to periodo, "agrupar" to "categoria")),
        )
    }
}

/** "Maior fonte de ganho" é a categoria que mais somou; o maior lançamento vem como complemento. */
private fun comoCategoria(t: String, chamadas: List<ChamadaCinco>): List<ChamadaCinco> {
    if (!PEDE_CATEGORIA.containsMatchIn(t)) return chamadas
    val saida = ArrayList<ChamadaCinco>()
    for (c in chamadas) {
        val a = c.args
        val deLancamento = c.funcao == "consultar" && a["agrupar"].let { it == null || it == "lancamento" } &&
            a["medida"].let { it == null || it == "total" || it == "maior" }
        if (!deLancamento) {
            saida += c
            continue
        }
        val porCategoria = LinkedHashMap(a).apply {
            remove("medida"); put("agrupar", "categoria")
            // "onde mais ganhei" pede todas as categorias: a que o modelo inventou ("Freela") sai, e ganho é receita
            if (this["categoria"]?.let { NormalizacaoTexto.semAcento(it) in t } != true) remove("categoria")
            if (this["tipo"] == null && PEDE_GANHO.containsMatchIn(t)) put("tipo", "receita")
        }
        saida += c.copy(args = porCategoria)
        if (a["categoria"] == null && saida.size < MAX_CHAMADAS) {
            saida += c.copy(args = LinkedHashMap(a).apply { remove("agrupar"); put("medida", "maior") })
        }
    }
    return saida.take(MAX_CHAMADAS)
}

/**
 * "Fatura de novembro e dezembro", "gastos imprevistos em outubro e setembro": o modelo faz uma chamada só; a que falta
 * é a mesma com o outro mês. Só quando a pergunta cita dois meses e há uma única chamada da função, sem comparação.
 */
private fun comDoisMeses(t: String, hoje: LocalDate, chamadas: List<ChamadaCinco>): List<ChamadaCinco> {
    val citados = mesesCitados(t)
    val relativos = " mes passado " in " $t " && Regex("\\b(desse|esse|este|deste) mes\\b").containsMatchIn(t)
    if (citados.size != 2 && !relativos) return chamadas
    val doisMeses = if (citados.size == 2) citados.map { mesCitado(t, it, hoje) ?: return chamadas }.sorted() else null
    val saida = ArrayList<ChamadaCinco>()
    // "outubro de 2024 e março de 2025" sai como periodo=2024 com ate_mes=2025-03: o app ignoraria o fim e somaria o ano
    fun anoComFim(c: ChamadaCinco) = doisMeses != null && c.funcao == "consultar" && c.args["ate_mes"] != null &&
        c.args["comparar_com"] == null && c.args["agrupar"] != "mes" && c.args["periodo"]?.let { PERIODOS_LONGOS.matches(it) } == true
    val qualMes = citados.size == 2 && Regex("\\b(qual|em qual) mes\\b").containsMatchIn(t) && " ou " in " $t "
    for (original in chamadas) {
        val c = if (anoComFim(original)) original.copy(args = original.args - "periodo" - "ate_mes") else original
        saida += c
        if (qualMes && c.funcao == "consultar") {
            // "em qual mês gastei mais: outubro ou novembro?" = os dois meses lado a lado, um por linha
            val dois = doisMeses.orEmpty()
            val args = LinkedHashMap(c.args).apply {
                remove("comparar_com"); put("periodo", dois.first()); put("ate_mes", dois.last()); put("agrupar", "mes")
            }
            saida[saida.lastIndex] = c.copy(args = args)
            continue
        }
        val chave = if (c.funcao == "fatura") "mes" else "periodo"
        val unica = chamadas.count { it.funcao == c.funcao } == 1
        val simples = c.funcao in setOf("fatura", "atipicos") ||
            (c.funcao == "consultar" && c.args["comparar_com"] == null && c.args["agrupar"] != "mes" &&
                c.args["ate_mes"] == null)
        if (!unica || !simples || saida.size >= MAX_CHAMADAS) continue
        val dito = doisMeses ?: listOf("atual", "anterior")
        val atual = c.args[chave]
        val outro = dito.firstOrNull { it != atual } ?: continue
        if (atual != null && atual !in dito) continue
        val primeira = if (atual == null) dito.first() else atual
        val segunda = if (atual == null) dito.last() else outro
        saida[saida.lastIndex] = c.copy(args = LinkedHashMap(c.args).apply { put(chave, primeira) })
        saida += c.copy(args = LinkedHashMap(c.args).apply { put(chave, segunda) })
    }
    return saida
}

/** "Gastei mais ou menos do que ganhei": o saldo do período, com os dois lados. */
private fun comBalanco(t: String, chamadas: List<ChamadaCinco>): List<ChamadaCinco> {
    if (!BALANCO.containsMatchIn(t) || chamadas.any { it.funcao == "poupanca" || it.funcao == "saldo" }) return chamadas
    val periodo = chamadas.firstNotNullOfOrNull { it.args["periodo"] ?: it.args["mes"] } ?: "atual"
    return listOf(ChamadaCinco("poupanca", mapOf("periodo" to periodo)))
}

private val ITEM_COM_NUMERO = Regex("[0-9]")

/**
 * Uma frase que é uma lista ("Em novembro, seus gastos por categoria: A R$ 1; B R$ 2; C R$ 3.") vira uma linha de
 * abertura e um tópico por item, para ler no celular. Só vale com 3 itens ou mais, todos com número.
 */
internal fun emTopicos(frase: String): List<String> {
    val dois = frase.indexOf(": ")
    if (dois < 0) return listOf(frase)
    val itens = frase.substring(dois + 2).split("; ")
    if (itens.size < 3 || !itens.all { ITEM_COM_NUMERO.containsMatchIn(it) }) return listOf(frase)
    return listOf(frase.substring(0, dois + 1)) + itens.mapIndexed { i, item ->
        "• " + if (i == itens.lastIndex) item.removeSuffix(".") else item
    }
}
