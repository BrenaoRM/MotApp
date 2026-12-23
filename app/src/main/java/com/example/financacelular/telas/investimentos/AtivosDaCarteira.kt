package com.example.financacelular.telas.investimentos

import com.example.financacelular.dominio.formato.somaEmReais
import com.example.financacelular.dominio.modelo.InvestimentoEntity
import com.example.financacelular.dominio.regras.TipoDeAporte
import java.util.Locale

data class InvestimentoAgrupado(
    val nome: String,
    val categoria: String,
    val valorTotal: Double,
    val percentualDoTotal: Float,
    val aportes: List<InvestimentoEntity>
) {
    /** Identifica o ativo entre uma lista e outra. */
    internal val chave: String get() = chaveDoAtivo(nome)
}

/** O mesmo ativo pode ter sido digitado com outras maiúsculas ou com espaço nas pontas. */
private fun chaveDoAtivo(nome: String) = nome.trim().lowercase()

/** Junta os aportes de cada ativo, do maior para o menor, com a parte dele na carteira; vale o nome e o tipo do primeiro aporte. */
internal fun agruparAtivos(aportes: List<InvestimentoEntity>): List<InvestimentoAgrupado> {
    val patrimonioTotal = aportes.somaEmReais { it.valorInvestidoCentavos }
    return aportes.groupBy { chaveDoAtivo(it.nome) }.map { (_, grupo) ->
        val primeiro = grupo.first()
        val totalAtivo = grupo.somaEmReais { it.valorInvestidoCentavos }
        val percentual = if (patrimonioTotal > 0) (totalAtivo / patrimonioTotal).toFloat() else 0f
        InvestimentoAgrupado(
            nome = primeiro.nome,
            categoria = primeiro.categoria,
            valorTotal = totalAtivo,
            percentualDoTotal = percentual,
            aportes = grupo.sortedByDescending { it.data }
        )
    }.sortedByDescending { it.valorTotal }
}

/** Tipos de ativo (categorias) do maior para o menor, com o total de cada um. */
internal fun somarPorTipo(ativos: List<InvestimentoAgrupado>): List<Pair<String, Double>> =
    ativos.groupBy { it.categoria }
        .map { (categoria, doTipo) -> categoria to doTipo.sumOf { it.valorTotal } }
        .sortedByDescending { it.second }

/** Filtro da lista que não esconde nada. */
internal const val TODOS_OS_TIPOS = "Todas"

internal fun ativosDoTipo(ativos: List<InvestimentoAgrupado>, filtro: String): List<InvestimentoAgrupado> =
    if (filtro == TODOS_OS_TIPOS) ativos
    else ativos.filter { it.categoria.equals(filtro, ignoreCase = true) }

/** Se a faixa da composição tem algum tipo que passa pelo [filtro]. */
internal fun TipoDeAporte.casa(filtro: String): Boolean =
    filtro == TODOS_OS_TIPOS || categorias.any { it.equals(filtro, ignoreCase = true) }

internal fun percentualInteiro(parte: Double, total: Double): Int = if (total > 0.0) (parte / total * 100).toInt() else 0

/** Uma parte do saldo ("25%", "Tudo") como o campo de valor espera. */
internal fun textoDaParte(saldo: Double, fracao: Double): String = String.format(Locale.ROOT, "%.2f", saldo * fracao)
