package com.example.financacelular.ia.conversa

import com.example.financacelular.ia.calculos.Fato
import com.example.financacelular.ia.calculos.TipoValor
import java.text.Normalizer
import java.time.YearMonth

/**
 * Verificador de frases da IA avançada: todo número da resposta precisa vir dos [Fato]s.
 * Mesma semântica (e mesmos passos) de ia/llm/verificador.py (no MotApp-treino); os dois testes leem casos_verificador.jsonl.
 */
object Verificador {
    private val FIM_DE_FRASE = Regex("""(?<=[.!?])[ \t\r\n]+|[\r\n]+""")
    /** Fala interna ("nos fatos") ou "o dia foi" sem número depois: o modelo inventou o dia. */
    private val PROIBIDA = Regex("""\bfatos?\b|\bdia (foi|é|era)\b(?! *[0-9])""")
    private val ESPACOS = Regex("""[ \t\r\n\x0B\f]+""")
    // "sobraram R$ 353", "faltaram R$ 1.199": o verbo antes do valor
    private val SOBRA_OU_FALTA =
        Regex("""\b(sobr|falt)[a-z]*[^0-9.!?;:]{0,25}?r\$ ?([0-9]+(?:\.[0-9]{3})*(?:,[0-9]+)?)""")
    // "R$ 150 sobrando", "R$ 150 faltando": o verbo depois do valor
    private val VALOR_SOBRANDO = Regex("""r\$ ?([0-9]+(?:\.[0-9]{3})*(?:,[0-9]+)?) +(sobr|falt)ando\b""")
    // "acima da média de R$ 700", "mais alto que o valor de R$ 910": o valor depois é o comparado
    private val COMPARA = Regex(
        """\b(?:(acima d|maior (?:do )?que|mais alto (?:do )?que|superior ao?|""" +
            """supera(?:ndo|m)?\b|superou\b|ultrapass(?:a|ando|ou|am)\b)|""" +
            """(abaixo d|menor (?:do )?que|mais baixo (?:do )?que|inferior ao?))""" +
            """[^0-9.!?;:]{0,40}?r\$ ?([0-9]+(?:\.[0-9]{3})*(?:,[0-9]+)?)""",
    )
    // "…de R$ 700 e até o valor de R$ 910": o segundo valor herda a comparação anterior
    private val CADEIA = Regex(
        """,? e (?:ate|inclusive|mesmo) (?:mesmo )?d?[oa]s? (?:(?:valor|total) (?:de )?)?r\$ ?([0-9]+(?:\.[0-9]{3})*(?:,[0-9]+)?)""",
    )
    // "superando a média em R$ 80": o valor é a diferença, não o comparado
    private val E_DIFERENCA = Regex("""\bem (?:cerca de )?$""")
    private val MESES = listOf(
        "janeiro", "fevereiro", "marco", "abril", "maio", "junho",
        "julho", "agosto", "setembro", "outubro", "novembro", "dezembro",
    )
    private val MES_PASSADO = Regex("""\b(?:mes passado|ultimo mes)\b""")
    private val ANO_PASSADO = Regex("""\bano (?:passado|anterior)\b""")
    private val ESTE_MES = Regex("""\b(?:neste|nesse|deste|desse|este|esse) mes\b""")
    private val ESTE_ANO = Regex("""\b(?:neste|nesse|deste|desse|este|esse) ano\b""")
    private val ULTIMOS = Regex("ultimos (3|6|12) meses")
    private val POR_EXTENSO = mapOf("3" to "tres", "6" to "seis", "12" to "doze")
    private val REAIS = Regex("""r\$ ?([0-9]+(?:\.[0-9]{3})*(?:,[0-9]+)?)""")
    private val TERMINA_EM_VALOR = Regex("""r\$ ?[0-9]+(?:\.[0-9]{3})*(?:,[0-9]+)? *$""")
    /** Tempo que só vale se algum fato falar dele. */
    private val TEMPOS = listOf("semana", "ontem")
    // "R$ 1.200,00" = reais, "65%" = porcento, outro número = numero. O ponto só vale como milhar (".200").
    private val NUMERO = Regex("""(r\$ ?)?([0-9]+(?:\.[0-9]{3})*(?:,[0-9]+)?)( ?%)?""")

    /** Divide em frases sem quebrar "R$ 1.200": só corta em .!? seguido de espaço, ou em quebra de linha. */
    fun frases(texto: String): List<String> =
        texto.split(FIM_DE_FRASE).map { it.trim(' ', '\t', '\r', '\n') }.filter { it.isNotEmpty() }

    /**
     * periodoVigente: rótulo de mês em vigor antes desta frase. Devolve (aprovada, novo periodoVigente).
     * [mesAtual] é o mês aberto e [anoAtual] o ano de hoje; sem eles, "mês passado" e "outubro de <ano atual>"
     * não são reconhecidos.
     */
    fun verificarFrase(
        frase: String, fatos: List<Fato>, periodoVigente: String?,
        mesAtual: YearMonth? = null, anoAtual: Int? = mesAtual?.year,
    ): Pair<Boolean, String?> {
        val (periodo, casamentos) = casamentos(frase, fatos, periodoVigente, mesAtual, anoAtual)
        val aprovada = casamentos.all { it.isNotEmpty() } && !PROIBIDA.containsMatchIn(frase.lowercase()) &&
            !invertida(frase, fatos) && !comparacaoErrada(frase) && !tempoInventado(frase, fatos) &&
            !ingles(frase, fatos) && !totalDeItem(frase, fatos)
        return aprovada to periodo
    }

    // palavras em inglês que o modelo de 2 bilhões deixa escapar ("reduce"); só valem se algum fato as traz (nome de gasto)
    private val INGLES = setOf(
        "the", "and", "your", "with", "reduce", "spend", "spending", "save", "saving", "income", "expenses", "expense",
        "increase", "decrease", "month", "budget", "you", "this", "that", "from",
    )
    private val SO_LETRAS = Regex("[a-z]+")
    // "ao todo R$ 304": o valor depois é o total do fato, não um item com nome
    private val TOTAL = Regex(
        """\bao todo\b[^0-9.!?;:]{0,70}?r\$ ?([0-9]+(?:\.[0-9]{3})*(?:,[0-9]+)?)""",
    )

    private fun ingles(frase: String, fatos: List<Fato>): Boolean {
        val nosFatos = (fatos.map { normalizar(it.frase) } + fatos.flatMap { f -> f.itens.mapNotNull { it.rotulo }.map(::normalizar) })
            .flatMap { SO_LETRAS.findAll(it).map { m -> m.value }.toList() }.toSet()
        return SO_LETRAS.findAll(normalizar(frase)).map { it.value }.toSet().any { it in INGLES && it !in nosFatos }
    }

    /** A frase chama de total um valor que, nos fatos, é só de um item com nome (e o fato tem outro valor sem nome, o total). */
    private fun totalDeItem(frase: String, fatos: List<Fato>): Boolean {
        val itens = fatos.flatMap { it.itens }.filter { it.tipo == TipoValor.REAIS }
        val totais = itens.filter { it.rotulo == null }.map { canonico(it.valor) }.toSet()
        val nomeados = itens.filter { it.rotulo != null }.map { canonico(it.valor) }.toSet()
        return totais.isNotEmpty() && TOTAL.findAll(normalizar(frase)).map { canonico(it.groupValues[1]) }
            .any { it !in totais && it in nomeados }
    }

    private fun sobraOuFalta(texto: String): List<Pair<String, String>> {
        val t = normalizar(texto)
        return SOBRA_OU_FALTA.findAll(t).map { canonico(it.groupValues[2]) to it.groupValues[1] }.toList() +
            VALOR_SOBRANDO.findAll(t).map { canonico(it.groupValues[1]) to it.groupValues[2] }.toList()
    }

    /** A frase diz "acima de B" sem nenhum valor maior que B antes (ou "abaixo de B" sem nenhum menor). */
    private fun comparacaoErrada(frase: String): Boolean {
        val texto = normalizar(frase)
        return COMPARA.findAll(texto).any { m ->
            val antes = texto.substring(0, m.range.first)
            val valores = REAIS.findAll(antes).map { quanto(it.groupValues[1]) }.toList()
            // "R$ 210 acima da média": o valor colado é a diferença, não o comparado
            if (valores.isEmpty() || TERMINA_EM_VALOR.containsMatchIn(antes)) return@any false
            val cifrao = texto.lastIndexOf("r$", m.groups[3]!!.range.first)
            if (E_DIFERENCA.containsMatchIn(texto.substring(m.range.first, cifrao))) return@any false
            val acima = m.groups[1] != null
            val outros = listOfNotNull(m.groupValues[3], CADEIA.matchAt(texto, m.range.last + 1)?.groupValues?.get(1))
            outros.map(::quanto).any { outro -> valores.none { if (acima) it > outro else it < outro } }
        }
    }

    private fun quanto(valor: String) = canonico(valor).replace(',', '.').toBigDecimal()

    private fun tempoInventado(frase: String, fatos: List<Fato>): Boolean {
        val texto = normalizar(frase)
        return TEMPOS.any { t -> posicao(t, texto) >= 0 && fatos.none { posicao(t, normalizar(it.frase)) >= 0 } }
    }

    /** A frase diz que sobrou um valor que o fato diz que faltou, ou o contrário. */
    private fun invertida(frase: String, fatos: List<Fato>): Boolean {
        val ditos = fatos.flatMap { sobraOuFalta(it.frase) }.groupBy({ it.first }, { it.second })
        return sobraOuFalta(frase).any { (valor, verbo) -> ditos[valor]?.let { verbo !in it } == true }
    }

    /** Índices (base 0) dos fatos com algum item citado nas frases, seguindo o período vigente. */
    fun fatosCitados(
        frasesAprovadas: List<String>, fatos: List<Fato>, mesAtual: YearMonth? = null, anoAtual: Int? = mesAtual?.year,
    ): Set<Int> {
        var periodo: String? = null
        val citados = mutableSetOf<Int>()
        for (frase in frasesAprovadas) {
            val (novo, casamentos) = casamentos(frase, fatos, periodo, mesAtual, anoAtual)
            periodo = novo
            casamentos.forEach { citados += it }
        }
        return citados
    }

    /** Como [casar], na frase escrita; se sobrar número sem fato, vale a leitura com as datas como o app escreve. */
    private fun casamentos(
        frase: String, fatos: List<Fato>, periodoVigente: String?, mesAtual: YearMonth?, anoAtual: Int?,
    ): Pair<String?, List<Set<Int>>> {
        val texto = normalizar(frase)
        val lido = casar(texto, fatos, periodoVigente)
        if (mesAtual != null && lido.second.any { it.isEmpty() }) {
            val datado = casar(datar(texto, mesAtual, anoAtual ?: mesAtual.year), fatos, periodoVigente)
            if (datado.second.all { it.isNotEmpty() }) return datado
        }
        return lido
    }

    /**
     * "mês passado" vira o mês anterior e "este mês" o mês aberto; "ano passado" o ano anterior e "este ano" o de hoje;
     * o ano de hoje depois do mês some.
     */
    private fun datar(texto: String, mesAtual: YearMonth, anoAtual: Int): String {
        val passado = mesAtual.minusMonths(1)
        val anterior = MESES[passado.monthValue - 1] + if (passado.year == anoAtual) "" else " de ${passado.year}"
        val aberto = MESES[mesAtual.monthValue - 1] + if (mesAtual.year == anoAtual) "" else " de ${mesAtual.year}"
        return texto
            .replace(Regex("""\b(${MESES.joinToString("|")}) de $anoAtual\b"""), "$1")
            .replace(MES_PASSADO, anterior)
            .replace(ANO_PASSADO, (mesAtual.year - 1).toString())
            .replace(ESTE_MES, aberto)
            .replace(ESTE_ANO, anoAtual.toString())
    }

    /** Novo período vigente e, para cada número do texto, os índices dos fatos com item que casa. */
    private fun casar(texto: String, fatos: List<Fato>, periodoVigente: String?): Pair<String?, List<Set<Int>>> {
        val periodo = periodo(texto, fatos, periodoVigente)
        val casamentos = NUMERO.findAll(mascarar(texto, fatos)).map { m ->
            val tipo = when {
                m.groups[1] != null -> TipoValor.REAIS
                m.groups[3] != null -> TipoValor.PORCENTO
                else -> TipoValor.NUMERO
            }
            val valor = canonico(m.groupValues[2])
            fatos.indices.filter { n ->
                val f = fatos[n]
                (f.periodo == null || f.periodo == periodo) && f.itens.any { i ->
                    i.tipo == tipo && canonico(i.valor) == valor &&
                        (i.rotulo == null || posicao(normalizar(i.rotulo), texto) >= 0)
                }
            }.toSet()
        }.toList()
        return periodo to casamentos
    }

    /** Regra 1: o primeiro período dos fatos citado na frase; empate na posição fica com o mais longo. */
    private fun periodo(texto: String, fatos: List<Fato>, anterior: String?): String? {
        var melhor = anterior
        var posicao = -1
        for (p in fatos.mapNotNull { it.periodo }.distinct()) {
            val i = formas(normalizar(p)).map { posicao(it, texto) }.filter { it >= 0 }.minOrNull() ?: continue
            if (posicao < 0 || i < posicao || (i == posicao && normalizar(p).length > normalizar(melhor!!).length)) {
                melhor = p
                posicao = i
            }
        }
        return melhor
    }

    /** Um intervalo "A a B" também vale dito "A até B" ou "entre A e B"; "últimos 3 meses", por extenso. */
    private fun formas(periodo: String): List<String> {
        ULTIMOS.matchEntire(periodo)?.let { m ->
            val digitos = m.groupValues[1]
            val n = POR_EXTENSO.getValue(digitos)
            return listOf(periodo, "ultimos $n meses", "$n ultimos meses", "$digitos ultimos meses")
        }
        if (" a " !in periodo) return listOf(periodo)
        fun com(meio: String) = periodo.replaceFirst(" a ", meio)
        return listOf(periodo, com(" ate "), com(" ate o dia "), com(" ao dia "), "entre " + com(" e "), "entre " + com(" e o dia "))
    }

    /**
     * Regra 2: apaga da frase os períodos ("outubro de 2025") e os rótulos com letra ("Carro 2") que têm dígito.
     * Rótulo só de dígitos ("99") não é apagado: os números dele são conferidos como qualquer outro.
     */
    private fun mascarar(texto: String, fatos: List<Fato>): String {
        val rotulos = fatos.mapNotNull { it.periodo }.flatMap { formas(normalizar(it)) }.toSet() +
            fatos.flatMap { f -> f.itens.mapNotNull { it.rotulo } }.map { normalizar(it) }.filter { r -> r.any { it.isLetter() } }
        var saida = texto
        for (r in rotulos.filter { r -> r.any { it.isDigit() } }.sortedWith(compareBy({ -it.length }, { it }))) {
            var i = posicao(r, saida)
            while (i >= 0) {
                saida = saida.substring(0, i) + " ".repeat(r.length) + saida.substring(i + r.length)
                i = posicao(r, saida)
            }
        }
        return saida
    }

    /** Primeira ocorrência de [rotulo] em [texto] como palavra inteira, ou -1. */
    private fun posicao(rotulo: String, texto: String): Int {
        if (rotulo.isEmpty()) return -1
        var i = texto.indexOf(rotulo)
        while (i >= 0) {
            val fim = i + rotulo.length
            if ((i == 0 || !texto[i - 1].isLetterOrDigit()) && (fim == texto.length || !texto[fim].isLetterOrDigit())) return i
            i = texto.indexOf(rotulo, i + 1)
        }
        return -1
    }

    /** Minúsculas, só ASCII (sem acento e sem emoji), espaços simples; aspas simples valem como duplas. */
    private fun normalizar(s: String): String =
        Normalizer.normalize(s.lowercase().replace('\'', '"'), Normalizer.Form.NFKD).filter { it.code < 128 }.replace(ESPACOS, " ").trim(' ')

    /** "1.200,00" e "1200" viram "1200"; centavos que não são zero ficam ("1200,50"). */
    private fun canonico(valor: String): String {
        val semPonto = valor.replace(".", "")
        val inteiro = semPonto.substringBefore(',')
        val fracao = semPonto.substringAfter(',', "")
        return if (fracao.trim('0').isEmpty()) inteiro else "$inteiro,$fracao"
    }
}
