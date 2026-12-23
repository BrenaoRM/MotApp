package com.example.financacelular.telas.categorias

import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.TipoTransacao

/** Uma categoria com quantos lançamentos e recorrências a usam. */
data class ItemCategoria(
    val categoria: Categoria,
    val lancamentos: Int,
    val recorrencias: Int
) {
    /** "Fatura" é do sistema: o pagamento de cartão a encontra pelo nome, então não pode ser renomeada nem excluída. */
    val sistema: Boolean get() = categoria.nome.equals("Fatura", ignoreCase = true)
    val emUso: Boolean get() = lancamentos > 0 || recorrencias > 0
}

private fun contar(quantos: Int, um: String, varios: String): String? = when (quantos) {
    0 -> null
    1 -> "1 $um"
    else -> "$quantos $varios"
}

/** "1 lançamento e 2 recorrências": o que se perde ao excluir a categoria. Vazio se nada a usa. */
internal fun ItemCategoria.usoEmTexto(): String = listOfNotNull(
    contar(lancamentos, "lançamento", "lançamentos"),
    contar(recorrencias, "recorrência", "recorrências")
).joinToString(" e ")

/** Para onde os lançamentos de [categoria] podem ir quando ela é excluída: as outras do mesmo tipo, sem a "Fatura". */
internal fun List<ItemCategoria>.destinosDe(categoria: Categoria): List<Categoria> =
    filter { it.categoria.tipo == categoria.tipo && it.categoria.id != categoria.id && !it.sistema }.map { it.categoria }

internal fun List<ItemCategoria>.nomesDoTipo(tipo: TipoTransacao): List<String> =
    filter { it.categoria.tipo == tipo }.map { it.categoria.nome }

/** Se [nome] já é de outra categoria do tipo. [atual] é o nome da que está sendo editada, que pode ficar igual. */
internal fun nomeJaUsado(nome: String, nomesDoTipo: List<String>, atual: String?): Boolean =
    nome.isNotEmpty() && nomesDoTipo.any { it.equals(nome, ignoreCase = true) && !it.equals(atual, ignoreCase = true) }
