package com.example.financacelular.telas.orcamento

import com.example.financacelular.dominio.formato.LocalePtBr
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.GastoCategoria
import com.example.financacelular.dominio.modelo.Orcamento
import java.time.YearMonth
import java.time.format.TextStyle

data class ItemOrcamento(
    val categoria: Categoria,
    val limite: Double?,
    val limiteHerdado: Boolean,
    val gasto: Double
) {
    internal val temLimite: Boolean get() = valorDoLimite > 0.0
    internal val valorDoLimite: Double get() = limite ?: 0.0
    internal val ultrapassou: Boolean get() = temLimite && gasto > valorDoLimite

    /** Quanto do limite já foi usado, de 0 a 1. */
    internal val progresso: Float get() = if (temLimite) (gasto / valorDoLimite).toFloat().coerceIn(0f, 1f) else 0f
    internal val percentualUsado: Int get() = if (temLimite) ((gasto / valorDoLimite) * 100).toInt() else 0
}

/**
 * As categorias de gasto com o limite que vale em [anoMes] e o gasto do mês. [historico] traz os limites até [anoMes], do
 * mais novo para o mais antigo: vale o primeiro de cada categoria, e um limite zero quer dizer "sem limite".
 */
internal fun limitesDoMes(
    categorias: List<Categoria>,
    historico: List<Orcamento>,
    gastos: List<GastoCategoria>,
    anoMes: String
): List<ItemOrcamento> =
    // "Fatura" é categoria do sistema: o pagamento duplicaria as compras do cartão já contadas
    categorias.filterNot { it.nome.equals("Fatura", ignoreCase = true) }.map { categoria ->
        val vigente = historico.firstOrNull { it.categoriaId == categoria.id }
        val limite = vigente?.valorLimite?.takeIf { it > 0 }
        ItemOrcamento(
            categoria = categoria,
            limite = limite,
            limiteHerdado = limite != null && vigente.anoMes != anoMes,
            gasto = gastos.find { it.categoriaId == categoria.id }?.total ?: 0.0
        )
    }

internal data class ResumoDoOrcamento(val gasto: Double, val limite: Double) {
    val temLimite: Boolean get() = limite > 0.0
    val ultrapassou: Boolean get() = temLimite && gasto > limite
    val progresso: Float get() = if (temLimite) (gasto / limite).toFloat() else 0f
}

/** O gasto é de todas as categorias, com ou sem limite. */
internal fun resumoDoOrcamento(itens: List<ItemOrcamento>) =
    ResumoDoOrcamento(gasto = itens.sumOf { it.gasto }, limite = itens.sumOf { it.valorDoLimite })

/** A categoria que "Definir Limite" já traz escolhida: a primeira sem limite ou, se todas têm, a primeira. */
internal fun categoriaSugerida(itens: List<ItemOrcamento>): ItemOrcamento? = itens.firstOrNull { !it.temLimite } ?: itens.firstOrNull()

/** O limite como o campo de dinheiro espera: "300", "40,5" ou vazio. */
internal fun limiteParaTexto(limite: Double?): String =
    limite?.takeIf { it > 0.0 }?.let { lim ->
        if (lim % 1.0 == 0.0) lim.toLong().toString() else lim.toString().replace(".", ",")
    } ?: ""

/** "Outubro 2026". */
internal fun nomeDoMes(mes: YearMonth): String =
    mes.month.getDisplayName(TextStyle.FULL, LocalePtBr).replaceFirstChar { it.uppercase() } + " " + mes.year
