package com.example.financacelular.ia

import com.example.financacelular.data.AfazerEntity
import com.example.financacelular.data.DespesaRecorrente
import com.example.financacelular.data.TipoTransacao
import com.example.financacelular.ia.llm.DadosDaConversa
import com.example.financacelular.ia.llm.Fato
import com.example.financacelular.ia.llm.ItemDoFato
import com.example.financacelular.ia.llm.TipoValor
import java.time.LocalDate
import java.time.YearMonth

/** As ferramentas `metas`, `investimentos` e `agenda`. */
object Planejamento {
    private const val MAX_LINHAS = 5
    private const val MAX_NOME = 40
    private const val MESES_DA_SOBRA = 3L
    private const val MAX_LINHAS_DO_CONTRATO_CINCO = 15
    private const val MESES_DE_APORTES = 12

    fun metas(dados: DadosDaConversa, maxLinhas: Int = MAX_LINHAS): Fato {
        if (dados.metas.isEmpty()) return semDados(Intencao.METAS, "Você não tem metas cadastradas.")
        val itens = ArrayList<ItemDoFato>()
        val ordenadas = dados.metas.sortedByDescending { it.valorAtualCentavos.toDouble() / maxOf(it.valorAlvoCentavos, 1L) }
        val partes = ordenadas.take(maxLinhas).map { m ->
            val nome = m.nome.take(MAX_NOME)
            if (m.valorAtualCentavos >= m.valorAlvoCentavos) {
                itens += reais(nome, m.valorAlvoCentavos)
                return@map "$nome alcançada (${formatarReaisInteiros(m.valorAlvoCentavos)})"
            }
            val falta = m.valorAlvoCentavos - m.valorAtualCentavos
            val porcento = m.valorAtualCentavos * 100 / m.valorAlvoCentavos
            itens += reais(nome, m.valorAtualCentavos)
            itens += reais(nome, m.valorAlvoCentavos)
            itens += ItemDoFato(nome, TipoValor.PORCENTO, porcento.toString())
            itens += reais(nome, falta)
            "$nome ${formatarReaisInteiros(m.valorAtualCentavos)} de ${formatarReaisInteiros(m.valorAlvoCentavos)} " +
                "($porcento%), faltam ${formatarReaisInteiros(falta)}"
        }
        var frase = "Suas metas: ${partes.joinToString("; ")}."
        // recomendação calculada: em quantos meses a meta mais adiantada sairia com a sobra recente
        val proxima = ordenadas.firstOrNull { it.valorAtualCentavos < it.valorAlvoCentavos }
        val sobra = sobraMedia(dados)
        if (proxima != null && sobra > 0) {
            val nome = proxima.nome.take(MAX_NOME)
            val falta = proxima.valorAlvoCentavos - proxima.valorAtualCentavos
            val meses = (falta + sobra - 1) / sobra
            itens += reais(null, sobra)
            itens += ItemDoFato(nome, TipoValor.NUMERO, meses.toString())
            val palavra = if (meses == 1L) "mês" else "meses"
            frase += " Com a sobra média de ${formatarReaisInteiros(sobra)} por mês, $nome levaria $meses $palavra."
        }
        return Fato(Intencao.METAS, null, frase, itens)
    }

    fun investimentos(dados: DadosDaConversa): Fato {
        val lista = dados.investimentos
        if (lista.isEmpty()) return semDados(Intencao.INVESTIMENTOS, "Você não tem investimentos registrados.")
        val total = lista.sumOf { it.valorInvestidoCentavos }
        val itens = ArrayList<ItemDoFato>()
        itens += reais(null, total)
        val partes = lista.groupBy { it.categoria }.map { (tipo, l) -> tipo.take(MAX_NOME) to l.sumOf { it.valorInvestidoCentavos } }
            .sortedByDescending { it.second }.take(MAX_LINHAS).map { (tipo, valor) ->
                val porcento = if (total > 0) Math.round(valor * 100.0 / total) else 0L
                itens += reais(tipo, valor)
                itens += ItemDoFato(tipo, TipoValor.PORCENTO, porcento.toString())
                "$tipo ${formatarReaisInteiros(valor)} ($porcento%)"
            }
        var frase = "Você tem ${formatarReaisInteiros(total)} investidos: ${partes.joinToString("; ")}."
        val noMes = lista.filter { YearMonth.from(it.data) == dados.mesAtual }.sumOf { it.valorInvestidoCentavos }
        if (noMes > 0) {
            itens += reais(null, noMes)
            frase += " Os aportes foram, em ${nomeDoMes(dados.mesAtual.monthValue)}, ${formatarReaisInteiros(noMes)}."
        }
        return Fato(Intencao.INVESTIMENTOS, null, frase, itens)
    }

    fun agenda(dados: DadosDaConversa): Fato {
        val pendentes = dados.afazeres.filter { !it.concluido }.sortedBy { it.data }
        if (pendentes.isEmpty()) return semDados(Intencao.AGENDA, "Não há afazeres pendentes na agenda.")
        val itens = ArrayList<ItemDoFato>()
        fun linha(a: AfazerEntity): String {
            val titulo = a.titulo.take(MAX_NOME)
            val quando = quando(a.data, dados.hoje)
            if (a.data != dados.hoje) {
                itens += ItemDoFato(titulo, TipoValor.NUMERO, a.data.dayOfMonth.toString())
                if (a.data.year != dados.hoje.year) itens += ItemDoFato(titulo, TipoValor.NUMERO, a.data.year.toString())
            }
            return "$titulo ($quando)"
        }
        val (atrasados, proximos) = pendentes.partition { it.data < dados.hoje }
        val partes = ArrayList<String>()
        if (atrasados.isNotEmpty()) partes += "atrasados: " + atrasados.takeLast(MAX_LINHAS).joinToString("; ", transform = ::linha)
        if (proximos.isNotEmpty()) partes += "próximos: " + proximos.take(MAX_LINHAS).joinToString("; ", transform = ::linha)
        return Fato(Intencao.AGENDA, null, "Na agenda, ${partes.joinToString("; ")}.", itens)
    }

    /** Todos os orçamentos do mês, pela regra da tela de Orçamento, do mais usado ao menos. */
    fun orcamentos(mes: YearMonth, dados: DadosDaConversa): Fato {
        val base = RespondedorDePerguntas.Base(dados.transacoes, dados.categorias, dados.hoje)
        val c = Citador(dados.hoje)
        val quando = c.mes(mes)
        val gasto = base.gastoDoOrcamento(mes)
        val todos = dados.orcamentos.map { it.categoriaId }.distinct().filter { it != base.faturaId }
            .mapNotNull { id -> limiteDoMes(dados.orcamentos, id, mes)?.let { Triple(id, gasto[id] ?: 0L, it) } }
            .sortedByDescending { (_, g, limite) -> g.toDouble() / limite }
        if (todos.isEmpty()) return semDados(Intencao.ORCAMENTO_RESTANTE, "Não há orçamento definido para $quando.")
        val linhas = todos.take(MAX_LINHAS_DO_CONTRATO_CINCO).map { (id, g, limite) ->
            val nome = base.nome(id).take(MAX_NOME)
            val valores = "${c.reais(nome, g)} de ${c.reais(nome, limite)}"
            val usado = c.porcento(nome, g * 100 / limite)
            val resto = if (g > limite) "passou" else "restam"
            "- $nome $valores ($usado, $resto ${c.reais(nome, limite - g)})"
        }
        val total = "Total: ${c.reais(null, todos.sumOf { it.second })} de ${c.reais(null, todos.sumOf { it.third })}"
        val frase = (listOf("Orçamentos de $quando:") + linhas + total).joinToString("\n")
        return Fato(Intencao.ORCAMENTO_RESTANTE, null, frase, c.itens)
    }

    /** Gastos e ganhos fixos cadastrados, do maior para o menor. */
    fun recorrentes(dados: DadosDaConversa): Fato {
        if (dados.recorrentes.isEmpty()) return semDados(Intencao.ASSINATURAS, "Não há gastos nem ganhos fixos cadastrados.")
        val c = Citador(dados.hoje)
        val (ganhos, gastos) = dados.recorrentes.partition { it.tipo == TipoTransacao.RECEITA }
        fun linhas(lista: List<DespesaRecorrente>, tipo: String) =
            lista.sortedByDescending { it.valorCentavos }.take(MAX_LINHAS_DO_CONTRATO_CINCO).map { r ->
                val nome = r.nome.take(MAX_NOME)
                val como = if (r.tipo == TipoTransacao.RECEITA) "" else {
                    val cartao = dados.cartoes.firstOrNull { it.id == r.cartaoId }?.nome?.take(MAX_NOME)
                    when {
                        r.semCartao -> ", débito"
                        cartao != null -> ", cartão $cartao"
                        else -> ", crédito"
                    }
                }
                "- $tipo: $nome ${c.reais(nome, r.valorCentavos)}, dia ${c.numero(nome, r.diaDoMes.toLong())}$como"
            }
        val corpo = linhas(gastos, "Gasto") + linhas(ganhos, "Ganho")
        val total = "Total por mês: gastos ${c.reais(null, gastos.sumOf { it.valorCentavos })}; " +
            "ganhos ${c.reais(null, ganhos.sumOf { it.valorCentavos })}"
        return Fato(Intencao.ASSINATURAS, null, (listOf("Fixos por mês:") + corpo + total).joinToString("\n"), c.itens)
    }

    /** Cada investimento pelo nome, o total por tipo e os aportes dos últimos meses com aporte. */
    fun investimentosDetalhados(dados: DadosDaConversa): Fato {
        val lista = dados.investimentos
        if (lista.isEmpty()) return semDados(Intencao.INVESTIMENTOS, "Você não tem investimentos registrados.")
        val c = Citador(dados.hoje)
        val total = lista.sumOf { it.valorInvestidoCentavos }
        val linhas = arrayListOf("Investimentos: ${c.reais(null, total)} no total")
        for (i in lista.sortedByDescending { it.valorInvestidoCentavos }.take(MAX_LINHAS_DO_CONTRATO_CINCO)) {
            val nome = i.nome.take(MAX_NOME)
            val valor = c.reais(nome, i.valorInvestidoCentavos)
            linhas += "- $nome (${i.categoria.take(MAX_NOME)}) $valor, aplicado em ${c.dia(nome, i.data)}"
        }
        linhas += "Por tipo: " + lista.groupBy { it.categoria.take(MAX_NOME) }
            .map { (tipo, l) -> tipo to l.sumOf { it.valorInvestidoCentavos } }
            .sortedByDescending { it.second }.take(MAX_LINHAS_DO_CONTRATO_CINCO).joinToString("; ") { (tipo, valor) ->
                val porcento = if (total > 0) Math.round(valor * 100.0 / total) else 0L
                "$tipo ${c.reais(tipo, valor)} (${c.porcento(tipo, porcento)})"
            }
        linhas += "Aportes por mês: " + lista.groupBy { YearMonth.from(it.data) }.toSortedMap().entries.toList()
            .takeLast(MESES_DE_APORTES).joinToString("; ") { (mes, l) ->
                "${c.mes(mes)} ${c.reais(null, l.sumOf { it.valorInvestidoCentavos })}"
            }
        return Fato(Intencao.INVESTIMENTOS, null, linhas.joinToString("\n"), c.itens)
    }

    /**
     * Os afazeres de um período do contrato (null = todos), com os concluídos se pedido. A semana vai até domingo:
     * na agenda, o que ainda vem também é desta semana.
     */
    fun agendaNoPeriodo(codigo: String?, concluidos: Boolean, dados: DadosDaConversa): Fato {
        val periodo = codigo?.takeIf { it != TODO_O_HISTORICO }?.let {
            resolverPeriodo(it, dados.mesAtual, dados.hoje)
                ?: return semDados(Intencao.AGENDA, "Não entendi o período pedido.")
        }
        val fim = periodo?.let { if (codigo == "semana") it.inicio.plusDays(6) else it.fim }
        val lista = dados.afazeres
            .filter { concluidos || !it.concluido }
            .filter { periodo == null || it.data in periodo.inicio..fim!! }
            .sortedBy { it.data }
        if (lista.isEmpty()) {
            val onde = if (periodo == null) "Não há afazeres pendentes na agenda." else "Não há afazeres neste período."
            return semDados(Intencao.AGENDA, onde)
        }
        val c = Citador(dados.hoje)
        val cabecalho = if (periodo == null) "Afazeres pendentes:" else {
            c.itens += RespondedorDePerguntas.numerosDoTexto(periodo.rotulo)
            "Afazeres (${periodo.rotulo}):"
        }
        val linhas = lista.take(MAX_LINHAS_DO_CONTRATO_CINCO).map { a ->
            val titulo = a.titulo.take(MAX_NOME)
            val situacao = if (a.concluido) " (feito)" else if (a.data < dados.hoje) " (atrasado)" else ""
            "- ${c.dia(titulo, a.data)} $titulo$situacao"
        }
        return Fato(Intencao.AGENDA, null, (listOf(cabecalho) + linhas).joinToString("\n"), c.itens)
    }

    /** Renda menos gasto, na média dos meses anteriores com algum lançamento; 0 sem histórico. */
    private fun sobraMedia(dados: DadosDaConversa): Long {
        val meses = (1..MESES_DA_SOBRA).map {
            RespondedorDePerguntas.rendaEGasto(dados.transacoes, dados.categorias, dados.mesAtual.minusMonths(it), dados.hoje)
        }.filter { it.first != 0L || it.second != 0L }
        return if (meses.isEmpty()) 0L else meses.sumOf { it.first - it.second } / meses.size
    }

    private fun quando(data: LocalDate, hoje: LocalDate) = if (data == hoje) "hoje" else
        "${data.dayOfMonth} de ${nomeDoMes(data.monthValue)}" + if (data.year == hoje.year) "" else " de ${data.year}"

    private fun nomeDoMes(m: Int) = Perguntas.NOMES_DOS_MESES[m - 1]
    private fun semDados(i: Intencao, frase: String) = Fato(i, null, frase, emptyList())
    private fun reais(rotulo: String?, centavos: Long) =
        ItemDoFato(rotulo, TipoValor.REAIS, formatarReaisInteiros(centavos).removePrefix("R$ "))
}
