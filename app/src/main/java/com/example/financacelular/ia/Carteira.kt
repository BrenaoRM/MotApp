package com.example.financacelular.ia

import com.example.financacelular.data.FaturaChave
import com.example.financacelular.data.FormaPagamento
import com.example.financacelular.data.TipoTransacao
import com.example.financacelular.data.Transacao
import com.example.financacelular.data.calcularVencimentoFatura
import com.example.financacelular.data.chaveFatura
import com.example.financacelular.data.conjuntoFaturasPagas
import com.example.financacelular.data.estaComFaturaPaga
import com.example.financacelular.data.mesDaFaturaDaCompra
import com.example.financacelular.ia.llm.DadosDaConversa
import com.example.financacelular.ia.llm.Fato
import com.example.financacelular.ia.llm.ItemDoFato
import com.example.financacelular.ia.llm.TipoValor
import java.time.YearMonth
import kotlin.math.abs

/** As ferramentas `fatura`, `parcelas` e `divergencias`: o app calcula, o modelo só conta. */
object Carteira {
    private const val MAX_LINHAS = 5
    private const val MAX_DIVERGENCIAS = 4
    private const val MAX_NOME = 40
    private const val MESES_DA_MEDIA = 3L
    private const val DIFERENCA_MINIMA = 50L // reais
    private const val DIFERENCA_PERCENTUAL = 20L
    private val SUFIXO_DE_PARCELA = Regex("\\s*\\(\\d+/\\d+\\)$")

    /** "Soma das faturas de novembro e dezembro": o app soma, o modelo só cita. Null = sem cartão ou sem fatura nos meses. */
    fun somaDasFaturas(meses: List<YearMonth>, dados: DadosDaConversa): Fato? {
        if (dados.cartoes.isEmpty() || meses.size < 2) return null
        val totais = dados.transacoes.filter { it.formaPagamento == FormaPagamento.CARTAO_CREDITO }
            .groupBy { it.chaveFatura() }.mapValues { (_, l) -> l.sumOf { it.valorCentavos } }
        val soma = meses.sumOf { m -> dados.cartoes.sumOf { totais[FaturaChave(it.id, m.toString())] ?: 0L } }
        if (soma == 0L) return null
        val quais = meses.joinToString(" e ") { nomeDoMes(it, dados) }
        return Fato(
            Intencao.FATURA, null, "Soma das faturas de $quais: ${formatarReaisInteiros(soma)}.", listOf(reais(null, soma)),
        )
    }

    fun fatura(mes: YearMonth, cartaoId: Long?, dados: DadosDaConversa): Fato {
        val rotulo = nomeDoMes(mes, dados)
        fun fato(frase: String, itens: List<ItemDoFato>, periodo: String? = rotulo) = Fato(Intencao.FATURA, periodo, frase, itens)
        val cartoes = dados.cartoes.filter { cartaoId == null || it.id == cartaoId }
        if (cartoes.isEmpty()) return fato("Você não tem cartão cadastrado.", emptyList(), null)
        val pagas = conjuntoFaturasPagas(dados.transacoes)
        val totais = dados.transacoes.filter { it.formaPagamento == FormaPagamento.CARTAO_CREDITO }
            .groupBy { it.chaveFatura() }.mapValues { (_, l) -> l.sumOf { it.valorCentavos } }
        if (cartoes.all { (totais[FaturaChave(it.id, mes.toString())] ?: 0L) == 0L }) {
            val de = cartoes.singleOrNull()?.let { " do cartão ${it.nome.take(MAX_NOME)}" } ?: ""
            return fato("Não há compras na fatura de $rotulo$de.", emptyList())
        }
        val itens = ArrayList<ItemDoFato>()
        val partes = cartoes.map { cartao ->
            val nome = cartao.nome.take(MAX_NOME)
            val chave = FaturaChave(cartao.id, mes.toString())
            val total = totais[chave] ?: 0L
            if (total == 0L) return@map "$nome sem compras"
            val vence = calcularVencimentoFatura(mes, cartao.diaVencimento, cartao.diaFechamento)
            val fecha = minOf(cartao.diaFechamento, mes.lengthOfMonth())
            itens += reais(nome, total)
            itens += numero(nome, fecha.toLong())
            itens += numero(nome, vence.dayOfMonth.toLong())
            if (vence.year != dados.hoje.year) itens += numero(nome, vence.year.toLong())
            val quando = "${vence.dayOfMonth} de " + nomeDoMes(YearMonth.from(vence), dados)
            val situacao = if (chave in pagas) "paga" else "em aberto"
            "$nome ${formatarReaisInteiros(total)}, fecha dia $fecha, vence $quando, $situacao"
        }
        var soma = ""
        if (cartoes.size > 1) {
            val total = cartoes.sumOf { totais[FaturaChave(it.id, mes.toString())] ?: 0L }
            itens += reais(null, total)
            soma = "; no total, ${formatarReaisInteiros(total)}"
        }
        return fato("Fatura de $rotulo: ${partes.joinToString("; ")}$soma.", itens)
    }

    /**
     * Uma linha por fatura de cada cartão: a que fechou e não foi paga, a aberta hoje e, com [comProxima], a seguinte.
     * Cartão sem compra nenhuma nelas ganha uma linha dizendo isso.
     */
    internal fun linhasDasFaturas(dados: DadosDaConversa, comProxima: Boolean, c: Citador): List<String> {
        val pagas = conjuntoFaturasPagas(dados.transacoes)
        val totais = dados.transacoes.filter { it.formaPagamento == FormaPagamento.CARTAO_CREDITO }
            .groupBy { it.chaveFatura() }.mapValues { (_, l) -> l.sumOf { it.valorCentavos } }
        return dados.cartoes.flatMap { cartao ->
            val nome = cartao.nome.take(MAX_NOME)
            fun total(m: YearMonth) = totais[FaturaChave(cartao.id, m.toString())] ?: 0L
            fun paga(m: YearMonth) = FaturaChave(cartao.id, m.toString()) in pagas
            val aberta = mesDaFaturaDaCompra(dados.hoje, cartao.diaFechamento)
            val meses = listOfNotNull(
                aberta.minusMonths(1).takeUnless(::paga), aberta, aberta.plusMonths(1).takeIf { comProxima },
            ).filter { total(it) > 0 }
            if (meses.isEmpty()) return@flatMap listOf("- $nome: sem compras na fatura de ${c.mes(aberta)}")
            meses.map { m ->
                val fecha = m.atDay(minOf(cartao.diaFechamento, m.lengthOfMonth()))
                val vence = calcularVencimentoFatura(m, cartao.diaVencimento, cartao.diaFechamento)
                "- $nome: fatura de ${c.mes(m)} ${c.reais(nome, total(m))} ${if (paga(m)) "paga" else "em aberto"}, " +
                    "fecha ${c.dia(nome, fecha)}, vence ${c.dia(nome, vence)}"
            }
        }
    }

    fun cartoes(dados: DadosDaConversa): Fato {
        if (dados.cartoes.isEmpty()) return Fato(Intencao.FATURA, null, "Você não tem cartão cadastrado.", emptyList())
        val c = Citador(dados.hoje)
        val linhas = linhasDasFaturas(dados, comProxima = true, c)
        return Fato(Intencao.FATURA, null, (listOf("Cartões:") + linhas).joinToString("\n"), c.itens)
    }

    private fun anoMes(t: Transacao) = t.anoMes ?: t.data.toString().take(7)

    /**
     * As parcelas que faltam de cada compra em andamento (deste mês em diante, em fatura não paga), em ordem de mês;
     * primeiro as compras com mais a pagar.
     */
    internal fun comprasEmAndamento(dados: DadosDaConversa): List<List<Transacao>> {
        val pagas = conjuntoFaturasPagas(dados.transacoes)
        val atual = dados.mesAtual.toString()
        return dados.transacoes
            .filter { it.tipo == TipoTransacao.DESPESA && it.grupoParcelamentoId != null }
            .groupBy { it.grupoParcelamentoId }.values
            .map { grupo -> grupo.filter { anoMes(it) >= atual && !it.estaComFaturaPaga(pagas) }.sortedBy(::anoMes) }
            .filter { it.isNotEmpty() }
            .sortedByDescending { l -> l.sumOf { it.valorCentavos } }
    }

    fun parcelas(dados: DadosDaConversa): Fato {
        val atual = dados.mesAtual.toString()
        val abertas = comprasEmAndamento(dados)
        if (abertas.isEmpty()) {
            return Fato(Intencao.PARCELAS, null, "Você não tem compras parceladas em andamento.", emptyList())
        }
        val itens = ArrayList<ItemDoFato>()
        val partes = abertas.take(MAX_LINHAS).map { l ->
            val proxima = l.first()
            val nome = proxima.descricao?.replace(SUFIXO_DE_PARCELA, "")?.trim()?.takeIf { it.isNotEmpty() }
                ?.take(MAX_NOME) ?: "Compra parcelada"
            val resta = l.sumOf { it.valorCentavos }
            val ultimo = YearMonth.parse(anoMes(l.last()))
            itens += reais(nome, proxima.valorCentavos)
            itens += numero(nome, proxima.numeroParcela.toLong())
            itens += numero(nome, proxima.totalParcelas.toLong())
            itens += reais(nome, resta)
            if (ultimo.year != dados.hoje.year) itens += numero(nome, ultimo.year.toLong())
            "$nome ${formatarReaisInteiros(proxima.valorCentavos)} por mês, parcela ${proxima.numeroParcela} de " +
                "${proxima.totalParcelas}, faltam ${formatarReaisInteiros(resta)}, até ${nomeDoMes(ultimo, dados)}"
        }.toMutableList()
        val outras = abertas.size - MAX_LINHAS
        if (outras > 0) {
            itens += numero(null, outras.toLong())
            partes += "e mais $outras"
        }
        val neste = abertas.sumOf { l -> l.filter { anoMes(it) == atual }.sumOf { it.valorCentavos } }
        val total = abertas.sumOf { l -> l.sumOf { it.valorCentavos } }
        // fatura do mês já paga: "R$ 0 neste mês" soa a erro, então só entra quando há parcela a pagar no mês
        if (neste > 0) itens += reais(null, neste)
        itens += reais(null, total)
        val noMes = if (neste > 0) "${formatarReaisInteiros(neste)} neste mês e " else ""
        return Fato(
            Intencao.PARCELAS, null,
            "Parcelas em andamento: ${partes.joinToString("; ")}; ao todo, $noMes${formatarReaisInteiros(total)} a pagar.",
            itens,
        )
    }

    /** Categorias do [mes] que fogem da média dos meses anteriores com gasto (até [MESES_DA_MEDIA]). */
    fun divergencias(mes: YearMonth, categoriaId: Long?, dados: DadosDaConversa): Fato {
        val rotulo = nomeDoMes(mes, dados)
        val base = RespondedorDePerguntas.Base(dados.transacoes, dados.categorias, dados.hoje)
        // compras em fatura aberta entram nos dois lados, senão o mês atual parece sempre mais baixo
        fun gastos(m: YearMonth) = base.noIntervalo(
            TipoTransacao.DESPESA, Intervalo(m.atDay(1), m.atEndOfMonth(), false, ""), comFaturaAberta = true,
        )
        fun porCategoria(l: List<Transacao>) = l.groupBy { it.categoriaId }.mapValues { (_, g) -> g.sumOf { it.valorCentavos } }
        val anteriores = (1..MESES_DA_MEDIA).map { gastos(mes.minusMonths(it)) }.filter { it.isNotEmpty() }
        if (anteriores.isEmpty()) {
            return Fato(
                Intencao.DIVERGENCIAS, rotulo,
                "Ainda não há gastos em meses anteriores para comparar com $rotulo.", emptyList(),
            )
        }
        val meses = anteriores.size
        val deAgora = gastos(mes)
        val doMes = porCategoria(deAgora)
        val antes = porCategoria(anteriores.flatten())
        // em reais inteiros, para a diferença bater com os dois valores mostrados
        fun inteiros(centavos: Long) = (centavos + 50) / 100
        data class Linha(val id: Long, val agora: Long, val media: Long) {
            val diferenca: Long get() = agora - media
            val foge: Boolean get() = abs(diferenca) >= DIFERENCA_MINIMA && abs(diferenca) * 100 >= media * DIFERENCA_PERCENTUAL
        }
        val linhas = (doMes.keys + antes.keys)
            .filter { categoriaId == null || it == categoriaId }
            .map { Linha(it, inteiros(doMes[it] ?: 0L), inteiros((antes[it] ?: 0L) / meses)) }
        val fora = linhas.filter { it.foge }.sortedByDescending { abs(it.diferenca) }.take(MAX_DIVERGENCIAS)
        val itens = ArrayList<ItemDoFato>()
        itens += numero(null, meses.toLong())
        val contra = "a média de $meses " + if (meses == 1) "mês" else "meses"
        val andamento = if (mes == YearMonth.from(dados.hoje)) " O mês ainda está em andamento." else ""
        fun fato(frase: String) = Fato(Intencao.DIVERGENCIAS, rotulo, frase + andamento, itens)
        if (fora.isEmpty()) {
            val uma = linhas.singleOrNull()?.takeIf { categoriaId != null }
                ?: return fato("Em $rotulo, nenhuma categoria fugiu d$contra.")
            val nome = base.nome(uma.id).take(MAX_NOME)
            itens += reais(nome, uma.agora * 100)
            itens += reais(nome, uma.media * 100)
            return fato(
                "Em $rotulo, $nome ficou dentro do normal: ${formatarReaisInteiros(uma.agora * 100)}, contra $contra de " +
                    "${formatarReaisInteiros(uma.media * 100)}.",
            )
        }
        val partes = fora.map { l ->
            val nome = base.nome(l.id).take(MAX_NOME)
            val diferenca = abs(l.diferenca)
            itens += reais(nome, l.agora * 100)
            itens += reais(nome, diferenca * 100)
            itens += reais(nome, l.media * 100)
            val lado = if (l.diferenca > 0) "acima" else "abaixo"
            val maior = deAgora.filter { it.categoriaId == l.id }.maxByOrNull { it.valorCentavos }
                ?.takeIf { l.diferenca > 0 }
            val causa = maior?.let { t ->
                val item = t.descricao?.trim()?.takeIf { it.isNotEmpty() }?.take(MAX_NOME) ?: return@let null
                itens += reais(item, t.valorCentavos)
                " (maior item: $item ${formatarReaisInteiros(t.valorCentavos)})"
            }.orEmpty()
            "$nome ${formatarReaisInteiros(l.agora * 100)}, ${formatarReaisInteiros(diferenca * 100)} $lado da média de " +
                "${formatarReaisInteiros(l.media * 100)}$causa"
        }
        return fato("Em $rotulo, contra $contra: ${partes.joinToString("; ")}.")
    }

    private fun nomeDoMes(m: YearMonth, dados: DadosDaConversa) =
        Perguntas.NOMES_DOS_MESES[m.monthValue - 1] + if (m.year == dados.hoje.year) "" else " de ${m.year}"

    private fun reais(rotulo: String?, centavos: Long) =
        ItemDoFato(rotulo, TipoValor.REAIS, formatarReaisInteiros(centavos).removePrefix("R$ "))

    private fun numero(rotulo: String?, n: Long) = ItemDoFato(rotulo, TipoValor.NUMERO, n.toString())
}
