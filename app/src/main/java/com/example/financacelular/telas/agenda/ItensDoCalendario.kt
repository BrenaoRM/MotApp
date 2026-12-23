package com.example.financacelular.telas.agenda

import com.example.financacelular.dominio.formato.LocalePtBr
import com.example.financacelular.dominio.modelo.CartaoEntity
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.FormaPagamento
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao
import com.example.financacelular.dominio.regras.FaturaChave
import com.example.financacelular.dominio.regras.calcularVencimentoFatura
import com.example.financacelular.dominio.regras.chaveFatura
import com.example.financacelular.dominio.regras.conjuntoFaturasPagas
import com.example.financacelular.dominio.regras.ehCompraNoCartao
import com.example.financacelular.dominio.regras.faturaQuitadaPorEstePagamento
import com.example.financacelular.dominio.regras.idDaCategoriaFatura
import java.time.YearMonth
import java.time.format.TextStyle

/**
 * Item da lista financeira do calendário.
 *
 * - Lançamento comum: compra, receita, despesa avulsa.
 * - [ehPagamentoFatura]: pagamento de uma fatura de cartão. Aparece na lista, mas NÃO entra nas
 *   somas nem nos pontinhos do dia (o valor já está nas compras do cartão; contar de novo duplicaria).
 * - [ehFaturaNaoPaga]: item virtual (não existe no banco) que mostra, no dia do vencimento,
 *   uma fatura ainda em aberto. Também fica fora das somas.
 */
data class ItemCalendario(
    val transacao: Transacao,
    val ehFaturaNaoPaga: Boolean = false,
    val ehPagamentoFatura: Boolean = false,
    val titulo: String = transacao.descricao ?: "Transação",
    val subtitulo: String? = null,
    val categoriaNome: String? = null
) {
    /** True quando o item deve ser somado como gasto/ganho do dia. */
    val contaNosTotais: Boolean get() = !ehFaturaNaoPaga && !ehPagamentoFatura
}

/** "2026-09" -> "set/2026". */
private fun rotuloMesFatura(anoMes: String): String {
    val ym = runCatching { YearMonth.parse(anoMes) }.getOrNull() ?: return anoMes
    val mes = ym.month.getDisplayName(TextStyle.SHORT, LocalePtBr).removeSuffix(".")
    return "$mes/${ym.year}"
}

/** Os lançamentos do dia a dia mais um item por fatura em aberto, no dia do vencimento. */
internal fun montarItensCalendario(
    transacoes: List<Transacao>,
    cartoes: List<CartaoEntity>,
    categorias: List<Categoria>
): List<ItemCalendario> {
    val cartoesPorId = cartoes.associateBy { it.id }
    val categoriasPorId = categorias.associateBy { it.id }
    val categoriaFaturaId = idDaCategoriaFatura(categorias)
    val pagas = conjuntoFaturasPagas(transacoes)

    val itens = ArrayList<ItemCalendario>(transacoes.size + 8)

    // 1) Lançamentos reais (compras, receitas, pagamentos de fatura)
    for (t in transacoes) {
        val quitada = t.faturaQuitadaPorEstePagamento()
        if (quitada != null) {
            val nomeCartao = cartoesPorId[quitada.cartaoId]?.nome ?: "Cartão"
            val titulo = "Fatura ${rotuloMesFatura(quitada.anoMes)} · $nomeCartao"
            itens += ItemCalendario(
                transacao = t,
                ehPagamentoFatura = true,
                titulo = titulo,
                subtitulo = "Pagamento · não soma nos totais do dia",
                categoriaNome = "Fatura"
            )
        } else {
            val nomeCategoria = categoriasPorId[t.categoriaId]?.nome
            val nomeCartao = t.cartaoId?.let { cartoesPorId[it]?.nome }
            itens += ItemCalendario(
                transacao = t,
                titulo = t.descricao ?: nomeCategoria ?: "Transação",
                subtitulo = listOfNotNull(nomeCategoria ?: "Sem categoria", nomeCartao).joinToString(" · "),
                categoriaNome = nomeCategoria
            )
        }
    }

    // 2) Faturas em aberto: um item virtual no dia do vencimento de cada fatura não paga
    val totais = HashMap<FaturaChave, Long>()
    for (t in transacoes) {
        if (!t.ehCompraNoCartao()) continue
        val chave = t.chaveFatura() ?: continue
        totais[chave] = (totais[chave] ?: 0L) + t.valorCentavos
    }
    for ((chave, total) in totais) {
        if (total <= 0L || chave in pagas) continue
        val cartao = cartoesPorId[chave.cartaoId] ?: continue
        val mes = runCatching { YearMonth.parse(chave.anoMes) }.getOrNull() ?: continue
        val vencimento = calcularVencimentoFatura(mes, cartao.diaVencimento, cartao.diaFechamento)
        itens += ItemCalendario(
            transacao = Transacao(
                valorCentavos = total,
                data = vencimento,
                categoriaId = categoriaFaturaId ?: 0L, // item virtual: o nome exibido vem de categoriaNome
                tipo = TipoTransacao.DESPESA,
                descricao = "Fatura ${rotuloMesFatura(chave.anoMes)} · ${cartao.nome}",
                formaPagamento = FormaPagamento.DINHEIRO,
                anoMes = chave.anoMes
            ),
            ehFaturaNaoPaga = true,
            titulo = "Fatura ${rotuloMesFatura(chave.anoMes)} · ${cartao.nome}",
            subtitulo = "Vence neste dia · Não paga",
            categoriaNome = "Fatura"
        )
    }

    // Ordem dentro do dia: faturas em aberto, lançamentos comuns, pagamentos de fatura.
    // (sortedBy é estável: a ordem original de cada grupo é mantida.)
    return itens.sortedBy {
        when {
            it.ehFaturaNaoPaga -> 0
            it.ehPagamentoFatura -> 2
            else -> 1
        }
    }
}
