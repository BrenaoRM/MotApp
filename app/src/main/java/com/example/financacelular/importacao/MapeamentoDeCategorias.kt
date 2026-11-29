package com.example.financacelular.importacao

import com.example.financacelular.data.Categoria
import com.example.financacelular.data.TipoTransacao
import com.example.financacelular.data.chaveDoEstabelecimento

private val SINONIMOS = mapOf(chaveDoEstabelecimento("Contas e serviços") to chaveDoEstabelecimento("Contas"))

internal class CategoriaMapeada(val id: Long?, val porFallback: Boolean)

/** Mapeia uma classe do modelo para uma categoria DESPESA do usuário, dizendo se caiu no "Outros"/primeira. */
internal fun mapearCategoriaComFallback(classe: String, categorias: List<Categoria>): CategoriaMapeada {
    val despesas = categorias.filter { it.tipo == TipoTransacao.DESPESA }
    val chave = chaveDoEstabelecimento(classe).let { SINONIMOS[it] ?: it }
    despesas.firstOrNull { chaveDoEstabelecimento(it.nome) == chave }?.let { return CategoriaMapeada(it.id, false) }
    val fallback = despesas.firstOrNull { chaveDoEstabelecimento(it.nome) == "outros" } ?: despesas.firstOrNull()
    return CategoriaMapeada(fallback?.id, true)
}

/** Classe do modelo -> categoria DESPESA do usuário (nome, sinônimo, senão "Outros", senão a primeira; null sem despesas). */
fun mapearCategoria(classe: String, categorias: List<Categoria>): Long? =
    mapearCategoriaComFallback(classe, categorias).id
