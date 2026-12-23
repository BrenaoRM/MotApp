package com.example.financacelular.telas.analise

import com.example.financacelular.dominio.formato.somaEmReais
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao
import com.example.financacelular.dominio.regras.Periodo

data class ItemGastoCategoria(val nomeCategoria: String, val total: Double, val icone: String? = null)
data class TopDespesaItem(val descricao: String, val nomeCategoria: String, val valor: Double, val data: String, val icone: String? = null)

/** As categorias do [tipo] no período, da maior soma para a menor. */
internal fun totaisPorCategoria(transacoes: List<Transacao>, categorias: List<Categoria>, tipo: TipoTransacao): List<ItemGastoCategoria> =
    transacoes.filter { it.tipo == tipo }
        .groupBy { it.categoriaId }
        .map { (catId, lista) ->
            val cat = categorias.find { it.id == catId }
            ItemGastoCategoria(cat?.nome ?: "Sem categoria", lista.somaEmReais { it.valorCentavos }, cat?.icone)
        }.sortedByDescending { it.total }

/** As 5 maiores despesas do período. */
internal fun maioresDespesas(transacoes: List<Transacao>, categorias: List<Categoria>): List<TopDespesaItem> =
    transacoes.filter { it.tipo == TipoTransacao.DESPESA }
        .sortedByDescending { it.valor }
        .take(5)
        .map { t ->
            val categoriaDaDespesa = categorias.find { it.id == t.categoriaId }
            val cat = categoriaDaDespesa?.nome ?: "Geral"
            TopDespesaItem(t.descricao ?: cat, cat, t.valor, t.data.toString(), categoriaDaDespesa?.icone)
        }

/** Gasto médio por dia do período inteiro, inclusive os dias que ainda não chegaram. */
internal fun mediaPorDia(totalDespesas: Double, periodo: Periodo): Double =
    if (totalDespesas > 0) totalDespesas / periodo.dias else 0.0
