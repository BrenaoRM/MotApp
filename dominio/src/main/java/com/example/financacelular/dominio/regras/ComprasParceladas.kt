package com.example.financacelular.dominio.regras

import com.example.financacelular.dominio.formato.somaEmReais
import com.example.financacelular.dominio.modelo.Transacao
import java.time.LocalDate

data class CompraParceladaAgrupada(
    val chave: String,
    val descricaoBase: String,
    val totalParcelas: Int,
    val valorParcela: Double,
    val parcelasPagas: Int,
    val parcelasRestantes: Int,
    val valorTotal: Double,
    val valorPago: Double,
    val valorRestante: Double,
    val transacoesPendentes: List<Transacao>,
    /** Dia da compra; null nas compras gravadas antes da 1.0.141, que só têm a data das parcelas. */
    val dataCompra: LocalDate?,
    val dataPrimeiraParcela: LocalDate,
    val cartaoNome: String?
) {
    /** Todas as parcelas foram pagas. */
    val quitada: Boolean get() = parcelasPagas == totalParcelas

    /** Sem parcelas a pagar, mas nem todas foram pagas: as pendentes foram canceladas. */
    val encerrada: Boolean get() = transacoesPendentes.isEmpty() && !quitada
}

data class ResumoDasParceladas(val valorRestante: Double, val parcelasPagas: Int, val totalParcelas: Int) {
    /** Parte das parcelas já paga, de 0 a 1. */
    val progresso: Float get() = if (totalParcelas > 0) parcelasPagas.toFloat() / totalParcelas else 0f
}

/** Soma de todas as compras; as parcelas canceladas continuam contando no total. */
fun resumoDasParceladas(compras: List<CompraParceladaAgrupada>) = ResumoDasParceladas(
    valorRestante = compras.sumOf { it.valorRestante },
    parcelasPagas = compras.sumOf { it.parcelasPagas },
    totalParcelas = compras.sumOf { it.totalParcelas }
)

private val REGEX_SUFIXO_PARCELA = Regex(" \\(\\d+/\\d+\\)$")

/** Nome da compra sem o " (3/10)" do final. */
private fun nomeBaseDaCompra(transacao: Transacao): String =
    transacao.descricao?.replace(REGEX_SUFIXO_PARCELA, "") ?: "Compra Parcelada"

/** Agrupa as parcelas por compra e calcula pago/restante pela soma real dos valores (a 1ª parcela pode ter centavos a mais). */
fun agruparComprasParceladas(
    transacoes: List<Transacao>,
    nomeDoCartao: (Long?) -> String? = { null }
): List<CompraParceladaAgrupada> {
    // Filtra apenas as transações parceladas (totalParcelas > 1)
    val transacoesParceladas = transacoes.filter { it.totalParcelas > 1 }

    // Descobre quais faturas (cartão + mês) já foram pagas
    val faturasPagas = conjuntoFaturasPagas(transacoes)

    // Compras novas agrupam pelo ID do grupo; as antigas (sem ID) pelo nome + total de parcelas
    val agrupado = transacoesParceladas.groupBy { t ->
        t.grupoParcelamentoId ?: "legado|${nomeBaseDaCompra(t)}|${t.totalParcelas}"
    }

    return agrupado.map { (chave, lista) ->
        val transacoesOrdenadas = lista.sortedBy { it.numeroParcela }
        val primeiraTransacao = transacoesOrdenadas.first()

        val pagas = lista.filter { it.estaComFaturaPaga(faturasPagas) }
        val transacoesPendentes = lista.filter { !it.estaComFaturaPaga(faturasPagas) }

        CompraParceladaAgrupada(
            chave = chave,
            descricaoBase = nomeBaseDaCompra(primeiraTransacao),
            totalParcelas = primeiraTransacao.totalParcelas,
            valorParcela = primeiraTransacao.valor,
            parcelasPagas = pagas.size,
            parcelasRestantes = transacoesPendentes.size,
            valorTotal = lista.somaEmReais { it.valorCentavos },
            valorPago = pagas.somaEmReais { it.valorCentavos },
            valorRestante = transacoesPendentes.somaEmReais { it.valorCentavos },
            transacoesPendentes = transacoesPendentes,
            dataCompra = primeiraTransacao.dataCompra,
            dataPrimeiraParcela = primeiraTransacao.data,
            cartaoNome = nomeDoCartao(primeiraTransacao.cartaoId)
        )
    }.sortedByDescending { it.dataCompra ?: it.dataPrimeiraParcela } // Das mais recentes para as mais antigas
}
