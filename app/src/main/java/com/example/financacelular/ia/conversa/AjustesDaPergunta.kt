package com.example.financacelular.ia.conversa

import com.example.financacelular.dominio.formato.NormalizacaoTexto
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.ia.calculos.Agrupamento
import com.example.financacelular.ia.calculos.TODO_O_HISTORICO
import com.example.financacelular.ia.calculos.pedeTodoOHistorico
import java.util.Locale

private val NAO_PALAVRA = Regex("[^a-z0-9]+")

/** Só as palavras, sem acento, emoji nem pontuação: para comparar nomes e procurar expressões. */
internal fun soPalavras(texto: String): String =
    NormalizacaoTexto.semAcento(texto.lowercase(Locale.ROOT)).replace(NAO_PALAVRA, " ").trim()

private val NUMEROS = listOf("dois", "tres", "quatro", "cinco", "seis", "sete", "oito", "nove", "dez", "onze", "doze")
    .withIndex().associate { (i, nome) -> nome to i + 2 }
private val N = "([0-9]{1,2}|" + NUMEROS.keys.joinToString("|") + ")"
private val ULTIMOS_MESES = Regex("\\b(?:ultimos $N meses|$N ultimos meses)\\b")
private val PEDE_GANHOS = Regex("\\b(ganhei|recebi|ganhos?|receitas?)\\b")
private val CITA_GASTOS = Regex("\\b(gast\\w*|paguei|despesas?|sobr\\w*|compr\\w*)\\b")
private val POR_CATEGORIA = Regex("\\b(por categoria|categorias)\\b")

/**
 * O que a pergunta diz e o plano do modelo costuma errar ou não sabe dizer. Cada ajuste só vale quando a pergunta é
 * clara; na dúvida, o plano fica como veio.
 */
internal fun ajustarAoPedido(pergunta: String, chamadas: List<Chamada>, categorias: Map<Long, String>): List<Chamada> {
    val t = soPalavras(pergunta)
    val ajustadas = separadasPorCategoria(t, comoReceita(t, comMesesPedidos(t, chamadas)), categorias)
    return if (pedeTodoOHistorico(pergunta)) ajustadas.map(::comTodoOHistorico) else ajustadas
}

/** "Últimos 4 meses": o plano só sabe 3, 6 e 12. */
private fun comMesesPedidos(t: String, chamadas: List<Chamada>): List<Chamada> {
    val n = ULTIMOS_MESES.findAll(t).mapNotNull { m ->
        val dito = m.groupValues[1].ifEmpty { m.groupValues[2] }
        dito.toIntOrNull() ?: NUMEROS[dito]
    }.distinct().toList().singleOrNull()?.takeIf { it in 2..60 } ?: return chamadas
    val codigo = "ultimos_$n"
    // com mais de uma consulta, só a que já falava de "últimos" é a do número dito
    fun vale(atual: String) = chamadas.size == 1 || atual.startsWith("ultimos_")
    return chamadas.map { c ->
        val q = c.consulta
        when {
            q != null && vale(q.periodo) -> c.copy(consulta = q.copy(periodo = codigo, dia = null, ateDia = null, ateMes = null))
            (c.ferramenta == "atipicos" || c.ferramenta == "poupanca") && vale(c.periodo ?: "atual") -> c.copy(periodo = codigo)
            else -> c
        }
    }
}

private fun comoReceita(t: String, chamadas: List<Chamada>): List<Chamada> {
    if (!PEDE_GANHOS.containsMatchIn(t) || CITA_GASTOS.containsMatchIn(t)) return chamadas
    return chamadas.map { c ->
        val q = c.consulta
        // com categoria, que é sempre de gasto, o pedido fica como veio
        if (q == null || q.categoriaId != null) c else c.copy(consulta = q.copy(tipo = TipoTransacao.RECEITA))
    }
}

/** "Quanto foi de transporte e de lazer" lido como agrupamento: uma consulta para cada categoria citada. */
private fun separadasPorCategoria(t: String, chamadas: List<Chamada>, categorias: Map<Long, String>): List<Chamada> {
    if (POR_CATEGORIA.containsMatchIn(t)) return chamadas
    val citadas = categorias.filterValues { nome -> soPalavras(nome).let { it.isNotEmpty() && " $it " in " $t " } }.keys
    if (citadas.size < 2) return chamadas
    return chamadas.flatMap { c ->
        val q = c.consulta
        if (q == null || q.agrupar != Agrupamento.CATEGORIA || q.categoriaId != null || q.texto != null) listOf(c)
        else citadas.map { id -> c.copy(categoriaId = id, consulta = q.copy(agrupar = null, categoriaId = id)) }
    }
}

/** O plano não tem "todo o histórico": vale para as consultas. */
private fun comTodoOHistorico(c: Chamada): Chamada {
    val q = c.consulta ?: return c
    return c.copy(consulta = q.copy(periodo = TODO_O_HISTORICO, compararCom = null, dia = null, ateDia = null, ateMes = null))
}
