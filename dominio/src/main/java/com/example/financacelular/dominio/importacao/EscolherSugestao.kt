package com.example.financacelular.dominio.importacao

import com.example.financacelular.dominio.modelo.Categoria

/**
 * Categoria a pré-selecionar: a escolha da pessoa nunca muda; depois a memória exata do estabelecimento;
 * por último a sugestão pela descrição, e só se a categoria sugerida ainda existe em [categorias].
 */
fun escolherSugestao(memoria: Categoria?, ia: Long?, categorias: List<Categoria>, jaEscolhida: Categoria?): Categoria? =
    jaEscolhida ?: memoria ?: ia?.let { sugerida -> categorias.firstOrNull { it.id == sugerida } }
