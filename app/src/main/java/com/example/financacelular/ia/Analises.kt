package com.example.financacelular.ia

import com.example.financacelular.data.TipoTransacao
import com.example.financacelular.data.Transacao
import com.example.financacelular.ia.llm.DadosDaConversa
import com.example.financacelular.ia.llm.Fato
import com.example.financacelular.ia.llm.ItemDoFato
import com.example.financacelular.ia.llm.TipoValor
import java.time.YearMonth
import kotlin.math.abs

/** Análises prontas do contrato 2: toda conta é feita aqui; o modelo só redige. */
object Analises {
    private const val DIA_MINIMO_DA_PROJECAO = 7
    private const val MAX_CAUSAS = 3
    private const val MAX_NOME = 40

    private class Contas(val dados: DadosDaConversa) {
        val base = RespondedorDePerguntas.Base(dados.transacoes, dados.categorias, dados.hoje)
        val mes = dados.mesAtual

        fun rotulo(m: YearMonth) = resolverPeriodo(m.toString(), mes, dados.hoje)!!.rotulo
        private fun soma(l: List<Transacao>) = l.sumOf { it.valorCentavos }

        /** Recorrentes do [tipo] ainda sem nenhum lançamento no mês. */
        fun faltam(tipo: TipoTransacao): Long {
            val lancadas = base.previstas(tipo, mes).mapNotNull { it.recorrenteId }.toSet()
            return dados.recorrentes.filter { it.tipo == tipo && it.id !in lancadas && it.categoriaId != base.faturaId }
                .sumOf { it.valorCentavos }
        }

        /** Realizado + pendente do mês + recorrentes que faltam. */
        fun previsto(tipo: TipoTransacao) = soma(base.previstas(tipo, mes)) + faltam(tipo)

        /** Gastos realizados do mês [m]; [ateDia] corta pelos dias da compra. */
        fun gastos(m: YearMonth, ateDia: Int?) =
            base.despesas(m).filter { ateDia == null || (it.dataCompra ?: it.data).dayOfMonth <= ateDia }

        /** O dia até onde comparar quando [m] é o mês corrente. */
        fun corte(m: YearMonth): Int? = dados.hoje.dayOfMonth.takeIf { m == YearMonth.from(dados.hoje) }
    }

    private fun reais(centavos: Long, rotulo: String? = null) =
        ItemDoFato(rotulo, TipoValor.REAIS, formatarReaisInteiros(centavos).removePrefix("R$ "))

    private fun numero(n: Int) = ItemDoFato(null, TipoValor.NUMERO, n.toString())
    private fun fmt(centavos: Long) = formatarReaisInteiros(abs(centavos))
    private fun semGastos(i: Intencao, periodo: String) = Fato(i, periodo, "Não encontrei gastos em $periodo.", emptyList())

    fun possoGastar(valorCentavos: Long, categoriaId: Long?, dados: DadosDaConversa): Fato {
        val c = Contas(dados)
        val periodo = c.rotulo(c.mes)
        val itens = arrayListOf(reais(valorCentavos))
        val categoria = categoriaId?.takeIf { it in c.base.nomes && it != c.base.faturaId }
        var doOrcamento = ""
        val limite = categoria?.let { limiteDoMes(dados.orcamentos, it, c.mes) }
        if (categoria != null && limite != null) {
            val nome = c.base.nome(categoria)
            val antes = limite - (c.base.gastoDoOrcamento(c.mes)[categoria] ?: 0L)
            val depois = antes - valorCentavos
            fun situacao(v: Long) = if (v >= 0) "restam ${fmt(v)}" else "passa ${fmt(v)}"
            itens += reais(abs(antes), nome)
            itens += reais(abs(depois), nome)
            doOrcamento = " No orçamento de $nome ${situacao(antes)} antes e ${situacao(depois)} depois."
        }
        val renda = c.previsto(TipoTransacao.RECEITA)
        if (renda <= 0) {
            val frase = "Sem receita registrada em $periodo, não dá para saber se ${fmt(valorCentavos)} cabe.$doOrcamento"
            return Fato(Intencao.POSSO_GASTAR, periodo, frase, itens)
        }
        val sobra = renda - c.previsto(TipoTransacao.DESPESA) - valorCentavos
        itens += reais(abs(sobra))
        itens += reais(renda)
        val parecer = when {
            sobra < 0 -> "não cabe: faltariam ${fmt(sobra)}"
            sobra * 10 < renda -> "aperta: sobrariam só ${fmt(sobra)}"
            else -> "cabe: sobrariam ${fmt(sobra)}"
        }
        val frase = "Pela estimativa de $periodo, um gasto de ${fmt(valorCentavos)} $parecer de uma renda de ${fmt(renda)}.$doOrcamento"
        return Fato(Intencao.POSSO_GASTAR, periodo, frase, itens)
    }

    fun projecaoDoMes(dados: DadosDaConversa): Fato {
        val c = Contas(dados)
        val periodo = c.rotulo(c.mes)
        val i = Intencao.PROJECAO_MES
        if (c.mes != YearMonth.from(dados.hoje)) return Fato(i, null, "A estimativa só vale para o mês atual.", emptyList())
        val previstas = c.base.previstas(TipoTransacao.DESPESA, c.mes)
        val faltam = c.faltam(TipoTransacao.DESPESA)
        if (previstas.isEmpty() && faltam == 0L) return semGastos(i, periodo)
        val dia = dados.hoje.dayOfMonth
        if (dia < DIA_MINIMO_DA_PROJECAO) {
            val frase = "É cedo para estimar como $periodo termina: volte depois do dia $DIA_MINIMO_DA_PROJECAO."
            return Fato(i, periodo, frase, listOf(numero(DIA_MINIMO_DA_PROJECAO)))
        }
        val realizados = c.gastos(c.mes, null)
        // A média diária só leva o que não é recorrente nem parcela: esses já estão no previsto
        val avulsos = realizados.filter { it.recorrenteId == null && it.totalParcelas <= 1 }.sumOf { it.valorCentavos }
        val ritmo = avulsos * (c.mes.lengthOfMonth() - dia) / dia
        val fim = previstas.sumOf { it.valorCentavos } + faltam + ritmo
        val ate = realizados.sumOf { it.valorCentavos }
        val porVencer = (fim - ritmo - ate).coerceAtLeast(0)
        val itens = arrayListOf(reais(fim), reais(ate))
        // A conta aberta responde "por que esse valor?"
        val partes = listOfNotNull(
            porVencer.takeIf { it > 0 }?.let { itens += reais(it); "${fmt(it)} ainda por vencer" },
            ritmo.takeIf { it > 0 }?.let { itens += reais(it); "cerca de ${fmt(it)} no ritmo do dia a dia" },
        )
        val conta = if (partes.isEmpty()) "" else " A conta soma o que já foi gasto, ${partes.joinToString(" e ")}."
        val renda = c.previsto(TipoTransacao.RECEITA)
        var daRenda = ""
        if (renda > 0) {
            val saldo = renda - fim
            itens += reais(abs(saldo))
            daRenda = if (saldo >= 0) {
                " Isso deixaria ${fmt(saldo)} da renda."
            } else {
                " Isso fica ${fmt(saldo)} acima da renda: o saldo previsto é negativo."
            }
        }
        val frase = "Pela estimativa, $periodo deve fechar em ${fmt(fim)} de gastos; até agora são ${fmt(ate)}.$conta$daRenda"
        return Fato(i, periodo, frase, itens)
    }

    fun explicarMudanca(mes: YearMonth, categoriaId: Long?, dados: DadosDaConversa): Fato {
        val c = Contas(dados)
        val i = Intencao.EXPLICAR_MUDANCA
        val periodo = c.rotulo(mes)
        val anterior = c.rotulo(mes.minusMonths(1))
        val categoria = categoriaId?.takeIf { it in c.base.nomes }
        val corte = c.corte(mes)
        fun lista(m: YearMonth) = c.gastos(m, corte).filter { categoria == null || it.categoriaId == categoria }
        val agora = lista(mes)
        val antes = lista(mes.minusMonths(1))
        val em = categoria?.let { " em ${c.base.nome(it)}" } ?: ""
        if (agora.isEmpty() && antes.isEmpty()) return semGastos(i, periodo)
        val total = agora.sumOf { it.valorCentavos }
        val itens = ArrayList<ItemDoFato>()
        val ateDia = corte?.let { ", até o dia $it," } ?: ""
        if (antes.isEmpty()) {
            itens += reais(total)
            corte?.let { itens += numero(it) }
            val frase = "Em $periodo$ateDia você gastou ${fmt(total)}$em; em $anterior não há gastos para comparar."
            return Fato(i, periodo, frase, itens)
        }
        val totalAntes = antes.sumOf { it.valorCentavos }
        val diferenca = total - totalAntes
        itens += listOf(reais(total), reais(totalAntes), reais(abs(diferenca)))
        corte?.let { itens += numero(it) }
        val sentido = if (diferenca > 0) "a mais" else if (diferenca < 0) "a menos" else "de diferença"
        var frase = "Em $periodo$ateDia você gastou ${fmt(total)}$em contra ${fmt(totalAntes)} em $anterior: " +
            "${fmt(diferenca)} $sentido."
        fun nome(t: Transacao) =
            if (categoria == null) c.base.nome(t.categoriaId).take(MAX_NOME)
            else (t.descricao?.trim()?.takeIf { it.isNotEmpty() } ?: c.base.nome(t.categoriaId)).take(MAX_NOME).trim()
        val variacao = LinkedHashMap<String, Pair<String, Long>>()
        fun somar(l: List<Transacao>, sinal: Int) = l.forEach { t ->
            val n = nome(t)
            val (visto, v) = variacao[Consultas.chave(n)] ?: (n to 0L)
            variacao[Consultas.chave(n)] = visto to v + sinal * t.valorCentavos
        }
        somar(agora, 1)
        somar(antes, -1)
        val causas = variacao.values.filter { it.second != 0L && (it.second > 0) == (diferenca > 0) }
            .sortedByDescending { abs(it.second) }.take(MAX_CAUSAS)
        if (diferenca != 0L && causas.isNotEmpty()) {
            val sinal = if (diferenca > 0) "mais" else "menos"
            frase += " O que mais puxou: " + causas.joinToString("; ") { (n, v) ->
                itens += reais(abs(v), n)
                "$n com ${fmt(v)} a $sinal"
            } + "."
        }
        return Fato(i, periodo, frase, itens)
    }

    fun resumoDoMes(dados: DadosDaConversa): Fato {
        val c = Contas(dados)
        val i = Intencao.RESUMO_DO_MES
        val periodo = c.rotulo(c.mes)
        val gastos = c.gastos(c.mes, null)
        if (gastos.isEmpty()) return semGastos(i, periodo)
        val total = gastos.sumOf { it.valorCentavos }
        val itens = arrayListOf(reais(total))
        var frase = "Em $periodo você gastou ${fmt(total)}"
        val corte = c.corte(c.mes)
        val antes = c.gastos(c.mes.minusMonths(1), corte).sumOf { it.valorCentavos }
        if (antes > 0) {
            val diferenca = c.gastos(c.mes, corte).sumOf { it.valorCentavos } - antes
            itens += reais(abs(diferenca))
            val sentido = if (diferenca >= 0) "a mais" else "a menos"
            frase += ", ${fmt(diferenca)} $sentido que no mesmo período de ${c.rotulo(c.mes.minusMonths(1))}"
        }
        val (principal, valor) = c.base.porCategoria(c.mes).first()
        val nome = c.base.nome(principal)
        itens += reais(valor, nome)
        val gastoDoOrcamento = c.base.gastoDoOrcamento(c.mes)
        val estourados = dados.orcamentos.map { it.categoriaId }.distinct().filter { it != c.base.faturaId }
            .count { id -> limiteDoMes(dados.orcamentos, id, c.mes)?.let { (gastoDoOrcamento[id] ?: 0L) > it } == true }
        val ids = gastos.map { it.id }.toSet()
        val atipicos = dados.atipicos.count { it.transacaoId in ids }
        itens += numero(estourados)
        itens += numero(atipicos)
        frase += ". A maior categoria foi $nome, com ${fmt(valor)}. Orçamentos estourados: $estourados. " +
            "Gastos fora do padrão: $atipicos."
        return Fato(i, periodo, frase, itens)
    }
}
