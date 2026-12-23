package com.example.financacelular.telas.inicio

import com.example.financacelular.dominio.formato.somaEmReais
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao

/** Uma categoria do mês com os lançamentos dela. */
data class ResumoMovimentacao(
    val titulo: String,
    val categoriaId: Long,
    val tipo: TipoTransacao,
    val total: Double,
    val transacoes: List<Transacao>,
    val icone: String? = null
) {
    /** Identifica a linha tocada (guardada ao girar a tela). */
    val chave: String get() = "$categoriaId-$tipo"
}

/** Os lançamentos do mês por categoria e tipo, da maior soma para a menor. */
internal fun resumirPorCategoria(transacoes: List<Transacao>, categorias: List<Categoria>): List<ResumoMovimentacao> =
    transacoes.groupBy { t ->
        t.categoriaId to t.tipo
    }.map { (chave, lista) ->
        val categoriaId = chave.first
        val tipo = chave.second
        val categoriaDoResumo = categorias.find { c -> c.id == categoriaId }
        val nomeCategoria = categoriaDoResumo?.nome ?: "Sem categoria"
        ResumoMovimentacao(
            titulo = nomeCategoria,
            categoriaId = categoriaId,
            tipo = tipo,
            total = lista.somaEmReais { it.valorCentavos },
            transacoes = lista,
            icone = categoriaDoResumo?.icone
        )
    }.sortedByDescending { it.total }

/** Só os gastos ou só os ganhos, da maior soma para a menor. */
internal fun List<ResumoMovimentacao>.doTipo(tipo: TipoTransacao): List<ResumoMovimentacao> =
    filter { it.tipo == tipo }.sortedByDescending { it.total }
