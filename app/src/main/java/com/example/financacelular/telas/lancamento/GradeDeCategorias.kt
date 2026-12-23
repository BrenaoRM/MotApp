package com.example.financacelular.telas.lancamento

import com.example.financacelular.dominio.modelo.Categoria

/** Quantas categorias aparecem na grade; o resto fica em "Todas". */
private const val CATEGORIAS_NA_GRADE = 7

/**
 * As categorias da grade, a partir das do tipo do lançamento: primeiro as que a IA sugeriu ([rankingIa], da mais
 * provável para a menos), depois as mais usadas, depois por nome. A "Fatura" fica de fora, por ser do sistema.
 * A [escolhida] sempre aparece: fora das primeiras, entra no último lugar.
 */
internal fun categoriasDaGrade(
    doTipo: List<Categoria>,
    usoPorCategoria: Map<Long, Int>,
    escolhida: Categoria?,
    rankingIa: List<Long> = emptyList()
): List<Categoria> {
    val posicaoNaIa = rankingIa.withIndex().associate { it.value to it.index }
    val ranking = doTipo
        .filterNot { it.nome.equals("Fatura", ignoreCase = true) }
        .sortedWith(
            compareBy<Categoria> { posicaoNaIa[it.id] ?: Int.MAX_VALUE }
                .thenByDescending { usoPorCategoria[it.id] ?: 0 }
                .thenBy { it.nome.lowercase() }
        )
        .take(CATEGORIAS_NA_GRADE)
    return if (escolhida == null || ranking.any { it.id == escolhida.id } || doTipo.none { it.id == escolhida.id }) {
        ranking
    } else {
        ranking.take(CATEGORIAS_NA_GRADE - 1) + escolhida
    }
}
