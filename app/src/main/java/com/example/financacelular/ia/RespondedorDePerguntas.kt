package com.example.financacelular.ia

import com.example.financacelular.ia.llm.DadosDaConversa
import com.example.financacelular.data.Categoria
import com.example.financacelular.data.DespesaRecorrente
import com.example.financacelular.data.Orcamento
import com.example.financacelular.data.TipoTransacao
import com.example.financacelular.data.Transacao
import com.example.financacelular.data.conjuntoFaturasPagas
import com.example.financacelular.data.SituacaoLancamento
import com.example.financacelular.data.estaRealizada
import com.example.financacelular.data.situacao
import com.example.financacelular.data.idDaCategoriaFatura
import com.example.financacelular.ia.llm.Fato
import com.example.financacelular.ia.llm.ItemDoFato
import com.example.financacelular.ia.llm.TipoValor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs
import kotlin.math.roundToInt

/** Texto da resposta mais os chips (perguntas de exemplo) que a tela pode mostrar embaixo dela. */
data class RespostaDePergunta(val texto: String, val sugestoes: List<String>)

/**
 * Responde às perguntas com um texto montado a partir de números calculados dos lançamentos (sem LLM). Mesma regra
 * da aba Análise: só o que já está realizado, sem pagamento de fatura nem a categoria "Fatura", no mês de
 * competência (`anoMes`, ou a data). Valores em centavos, mostrados com [formatarReaisInteiros].
 */
object RespondedorDePerguntas {
    private const val TEXTO_DESCONHECIDA = "Ainda não sei responder isso. Tente: \"Onde estou gastando mais?\""
    private const val MESES_DA_MEDIA = 6

    internal val SUGESTOES_DEPOIS: Map<Intencao, List<String>> = mapOf(
        Intencao.RANKING_CATEGORIAS to listOf("Gastei mais que no mês passado?", "Qual foi meu maior gasto?"),
        Intencao.GASTO_EM_CATEGORIA to listOf("Onde estou gastando mais?", "Quanto ainda posso gastar?"),
        Intencao.TOTAL_DO_MES to listOf("Onde estou gastando mais?", "Quanto sobrou esse mês?"),
        Intencao.COMPARAR_MES_ANTERIOR to listOf("Onde estou gastando mais?", "Como posso economizar?"),
        Intencao.MAIOR_GASTO to listOf("Tem algum gasto fora do padrão?", "Onde estou gastando mais?"),
        Intencao.ORCAMENTO_RESTANTE to listOf("Onde estou gastando mais?", "Como posso economizar?"),
        Intencao.ASSINATURAS to listOf("Como posso economizar?", "Quanto gastei esse mês?"),
        Intencao.POUPANCA to listOf("Como posso economizar?", "Quanto recebi esse mês?"),
        Intencao.RECEITAS to listOf("Quanto sobrou esse mês?", "Quanto gastei esse mês?"),
        Intencao.MEDIA_MENSAL to listOf("Gastei mais que no mês passado?", "Quanto gastei esse mês?"),
        Intencao.ATIPICOS to listOf("Como posso economizar?", "Qual foi meu maior gasto?"),
        Intencao.COMO_ECONOMIZAR to listOf("Tem algum gasto fora do padrão?", "Quais são minhas assinaturas?"),
        Intencao.CONSULTAR to listOf("Onde estou gastando mais?", "Por que gastei mais este mês?"),
        Intencao.EXPLICAR_MUDANCA to listOf("Como posso economizar?", "Como vou terminar o mês?"),
        Intencao.POSSO_GASTAR to listOf("Como vou terminar o mês?", "Quanto ainda posso gastar?"),
        Intencao.PROJECAO_MES to listOf("Como posso economizar?", "Onde estou gastando mais?"),
        Intencao.RESUMO_DO_MES to listOf("Por que gastei mais este mês?", "Como posso economizar?"),
        Intencao.FATURA to listOf("Quais parcelas faltam pagar?", "Quanto gastei no crédito?"),
        Intencao.PARCELAS to listOf("Quanto está a fatura deste mês?", "Como posso economizar?"),
        Intencao.DIVERGENCIAS to listOf("Como posso economizar?", "Onde estou gastando mais?"),
        Intencao.METAS to listOf("Quanto sobrou esse mês?", "Quanto tenho investido?"),
        Intencao.INVESTIMENTOS to listOf("Como estão minhas metas?", "Quanto sobrou esse mês?"),
        Intencao.AGENDA to listOf("Quanto está a fatura deste mês?", "Quais são minhas assinaturas?"),
    )

    /** A resposta como texto. Pura: roda em qualquer thread. */
    fun responder(
        p: Pergunta,
        transacoes: List<Transacao>,
        categorias: List<Categoria>,
        recorrentes: List<DespesaRecorrente>,
        orcamentos: List<Orcamento>,
        recomendacoes: List<Recomendacao>,
        atipicos: List<Atipico>,
        hoje: LocalDate,
    ): String = fato(p, transacoes, categorias, recorrentes, orcamentos, recomendacoes, atipicos, hoje).frase

    /** A resposta com os números que ela cita em [Fato.itens]; o texto ([Fato.frase]) é o mesmo de [responder]. */
    fun fato(
        p: Pergunta,
        transacoes: List<Transacao>,
        categorias: List<Categoria>,
        recorrentes: List<DespesaRecorrente>,
        orcamentos: List<Orcamento>,
        recomendacoes: List<Recomendacao>,
        atipicos: List<Atipico>,
        hoje: LocalDate,
    ): Fato {
        val base = Base(transacoes, categorias, hoje)
        return when (p.intencao) {
            Intencao.DESCONHECIDA, Intencao.CONSULTAR, Intencao.EXPLICAR_MUDANCA, Intencao.POSSO_GASTAR,
            Intencao.PROJECAO_MES, Intencao.RESUMO_DO_MES, Intencao.PERGUNTAR, Intencao.FATURA, Intencao.PARCELAS,
            Intencao.DIVERGENCIAS, Intencao.METAS, Intencao.INVESTIMENTOS, Intencao.AGENDA -> Fato(p.intencao, null, TEXTO_DESCONHECIDA, emptyList())
            Intencao.TOTAL_DO_MES -> totalDoMes(p, base)
            Intencao.RANKING_CATEGORIAS -> ranking(p, base)
            Intencao.GASTO_EM_CATEGORIA -> gastoEmCategoria(p, base)
            Intencao.COMPARAR_MES_ANTERIOR -> comparar(p, base)
            Intencao.MAIOR_GASTO -> maiorGasto(p, base)
            Intencao.ORCAMENTO_RESTANTE -> orcamentoRestante(p, base, orcamentos)
            Intencao.ASSINATURAS -> assinaturas(p, recorrentes)
            Intencao.POUPANCA -> poupanca(p, base)
            Intencao.RECEITAS -> receitas(p, base)
            Intencao.MEDIA_MENSAL -> mediaMensal(p, base)
            Intencao.ATIPICOS -> atipicosDoMes(p, base, atipicos)
            Intencao.COMO_ECONOMIZAR -> comoEconomizar(p, recomendacoes)
        }
    }

    /**
     * A resposta pronta para a tela, calculada em `Dispatchers.Default`. Qualquer erro (menos cancelamento) vira a
     * resposta "não entendi": a conversa nunca derruba o app.
     */
    suspend fun responderEmSegundoPlano(
        p: Pergunta,
        transacoes: List<Transacao>,
        categorias: List<Categoria>,
        recorrentes: List<DespesaRecorrente>,
        orcamentos: List<Orcamento>,
        recomendacoes: List<Recomendacao>,
        atipicos: List<Atipico>,
        hoje: LocalDate,
    ): RespostaDePergunta = withContext(Dispatchers.Default) {
        try {
            val texto = responder(p, transacoes, categorias, recorrentes, orcamentos, recomendacoes, atipicos, hoje)
            RespostaDePergunta(texto, SUGESTOES_DEPOIS[p.intencao] ?: Perguntas.SUGESTOES_INICIAIS)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            RespostaDePergunta(TEXTO_DESCONHECIDA, Perguntas.SUGESTOES_INICIAIS)
        }
    }

    /** Receitas e despesas realizadas do mês, em centavos, pela mesma regra das respostas. */
    fun rendaEGasto(transacoes: List<Transacao>, categorias: List<Categoria>, mes: YearMonth, hoje: LocalDate): Pair<Long, Long> {
        val base = Base(transacoes, categorias, hoje)
        return base.receitas(mes).sumOf { it.valorCentavos } to base.despesas(mes).sumOf { it.valorCentavos }
    }

    // ---------------------------------------------------------------- base de cálculo

    internal class Base(private val transacoes: List<Transacao>, categorias: List<Categoria>, val hoje: LocalDate) {
        val nomes: Map<Long, String> = categorias.associate { it.id to it.nome }
        private val porId = transacoes.associateBy { it.id }
        val faturaId = idDaCategoriaFatura(categorias)
        private val pagas = conjuntoFaturasPagas(transacoes)

        /** Realizadas (a regra de [estaRealizada] já deixa de fora pagamento de fatura) e fora da categoria Fatura. */
        private val validas = transacoes.filter { it.categoriaId != faturaId && it.estaRealizada(pagas, hoje) }

        /** Compras no cartão de faturas ainda não pagas; só entram quando se pergunta por crédito ou cartão. */
        private val faturaAberta by lazy {
            transacoes.filter {
                it.categoriaId != faturaId && it.situacao(pagas, hoje) == SituacaoLancamento.NA_FATURA_EM_ABERTO
            }
        }

        fun estaEmAberto(t: Transacao): Boolean = t.situacao(pagas, hoje) == SituacaoLancamento.NA_FATURA_EM_ABERTO

        fun despesas(mes: YearMonth): List<Transacao> = deTipo(TipoTransacao.DESPESA, mes)
        fun receitas(mes: YearMonth): List<Transacao> = deTipo(TipoTransacao.RECEITA, mes)

        private fun deTipo(tipo: TipoTransacao, mes: YearMonth) =
            validas.filter { it.tipo == tipo && mesDe(it) == mes.toString() }

        /** Mês de competência, como a Análise: o da fatura (`anoMes`) ou, sem ele, o da data. */
        private fun mesDe(t: Transacao): String = t.anoMes ?: t.data.toString().take(7)

        fun transacao(id: Long): Transacao? = porId[id]

        fun nome(id: Long): String = nomes[id] ?: "Sem categoria"

        /** Total por categoria do mês, da maior para a menor. */
        fun porCategoria(mes: YearMonth): List<Pair<Long, Long>> =
            despesas(mes).groupBy { it.categoriaId }.map { (id, lista) -> id to lista.sumOf { it.valorCentavos } }
                .sortedByDescending { it.second }

        /**
         * Gasto por categoria como a tela de Orçamento (`gastoPorCategoriaNoMes`): toda despesa com `anoMes` igual ao
         * mês, sem filtro de realização (compra em fatura aberta já conta).
         */
        fun gastoDoOrcamento(mes: YearMonth): Map<Long, Long> =
            transacoes.filter { it.tipo == TipoTransacao.DESPESA && mesDe(it) == mes.toString() }
                .groupBy { it.categoriaId }.mapValues { (_, l) -> l.sumOf { it.valorCentavos } }

        /** Realizados do [tipo] no intervalo: por data da compra (dias) ou por mês de competência. */
        fun noIntervalo(tipo: TipoTransacao, i: Intervalo, comFaturaAberta: Boolean = false): List<Transacao> {
            val meses = i.meses.map { it.toString() }.toSet()
            val fonte = if (comFaturaAberta) validas + faturaAberta else validas
            return fonte.filter {
                it.tipo == tipo && if (i.porDia) (it.dataCompra ?: it.data) in i.inicio..i.fim else mesDe(it) in meses
            }
        }

        /** Realizados e pendentes (fatura em aberto, data futura) do mês, sem pagamento de fatura nem "Fatura". */
        fun previstas(tipo: TipoTransacao, mes: YearMonth): List<Transacao> = transacoes.filter {
            it.tipo == tipo && it.categoriaId != faturaId && it.pagaFaturaDoCartaoId == null && mesDe(it) == mes.toString()
        }

        /** O mês do primeiro lançamento realizado do [tipo]. */
        fun primeiroMes(tipo: TipoTransacao): YearMonth? =
            validas.filter { it.tipo == tipo }.minOfOrNull { mesDe(it) }?.let(YearMonth::parse)

        fun meses(): List<YearMonth> = validas.filter { it.tipo == TipoTransacao.DESPESA }
            .map { YearMonth.parse(mesDe(it)) }.distinct()
    }

    // ---------------------------------------------------------------- respostas

    private fun fato(p: Pergunta, periodo: String?, frase: String, vararg itens: ItemDoFato) =
        Fato(p.intencao, periodo, frase, itens.toList())

    private fun reais(rotulo: String?, centavos: Long) = ItemDoFato(rotulo, TipoValor.REAIS, formatarReaisInteiros(centavos).removePrefix("R$ "))
    private fun pct(rotulo: String?, n: Int) = ItemDoFato(rotulo, TipoValor.PORCENTO, n.toString())
    private fun num(rotulo: String?, n: Int) = ItemDoFato(rotulo, TipoValor.NUMERO, n.toString())

    private fun semGastos(p: Pergunta, mes: YearMonth, hoje: LocalDate) =
        fato(p, rotulo(mes, hoje), "Não encontrei gastos em ${rotulo(mes, hoje)}.")

    private fun rotulo(mes: YearMonth, hoje: LocalDate): String {
        val nome = Perguntas.NOMES_DOS_MESES[mes.monthValue - 1]
        return if (mes.year == hoje.year) nome else "$nome de ${mes.year}"
    }

    private fun porcento(parte: Long, total: Long): Int = if (total <= 0) 0 else (parte * 100.0 / total).roundToInt()

    private fun totalDoMes(p: Pergunta, b: Base): Fato {
        val total = b.despesas(p.mes).sumOf { it.valorCentavos }
        if (total == 0L) return semGastos(p, p.mes, b.hoje)
        val mes = rotulo(p.mes, b.hoje)
        return fato(p, mes, "Em $mes você gastou ${formatarReaisInteiros(total)}.", reais(null, total))
    }

    private fun ranking(p: Pergunta, b: Base): Fato {
        val categorias = b.porCategoria(p.mes)
        val total = categorias.sumOf { it.second }
        if (total == 0L) return semGastos(p, p.mes, b.hoje)
        val (id, valor) = categorias.first()
        val mes = rotulo(p.mes, b.hoje)
        val inicio = "Em $mes você gastou mais com ${b.nome(id)}: " +
            "${formatarReaisInteiros(valor)} (${porcento(valor, total)}%)."
        val seguintes = categorias.drop(1).take(2)
        val nomes = seguintes.map { "${b.nome(it.first)} (${formatarReaisInteiros(it.second)})" }
        val frase = when (nomes.size) {
            0 -> inicio
            1 -> "$inicio Depois vem ${nomes[0]}."
            else -> "$inicio Depois vêm ${nomes[0]} e ${nomes[1]}."
        }
        val itens = listOf(reais(b.nome(id), valor), pct(b.nome(id), porcento(valor, total))) +
            seguintes.map { reais(b.nome(it.first), it.second) }
        return Fato(p.intencao, mes, frase, itens)
    }

    private fun gastoEmCategoria(p: Pergunta, b: Base): Fato {
        val id = p.categoriaId?.takeIf { it in b.nomes }
            ?: return fato(p, null, "De qual categoria? Tente: \"quanto gastei com Mercado\".")
        val categorias = b.porCategoria(p.mes)
        val total = categorias.sumOf { it.second }
        if (total == 0L) return semGastos(p, p.mes, b.hoje)
        val valor = categorias.firstOrNull { it.first == id }?.second ?: 0L
        val mes = rotulo(p.mes, b.hoje)
        if (valor == 0L) return fato(p, mes, "Em $mes você não gastou com ${b.nome(id)}.")
        return fato(
            p, mes,
            "Em $mes você gastou ${formatarReaisInteiros(valor)} com ${b.nome(id)} (${porcento(valor, total)}% do total).",
            reais(b.nome(id), valor), pct(b.nome(id), porcento(valor, total)),
        )
    }

    private fun comparar(p: Pergunta, b: Base): Fato {
        val anterior = p.mes.minusMonths(1)
        val atuais = b.porCategoria(p.mes)
        val total = atuais.sumOf { it.second }
        if (total == 0L) return semGastos(p, p.mes, b.hoje)
        val anteriores = b.porCategoria(anterior)
        val totalAnterior = anteriores.sumOf { it.second }
        val mes = rotulo(p.mes, b.hoje)
        val mesAnterior = rotulo(anterior, b.hoje)
        // O ano do mês anterior só aparece na frase quando difere do atual: vira item para a frase não ter número solto
        val anoAnterior = if (anterior.year == b.hoje.year) emptyList() else listOf(num(mesAnterior, anterior.year))
        if (totalAnterior == 0L) {
            return Fato(p.intencao, mes, "Não encontrei gastos em $mesAnterior para comparar.", anoAnterior)
        }
        val diferenca = total - totalAnterior
        if (diferenca == 0L) return Fato(p.intencao, mes, "Em $mes você gastou o mesmo que em $mesAnterior.", anoAnterior)
        val valor = formatarReaisInteiros(abs(diferenca))
        val inicio = "Em $mes você gastou $valor ${if (diferenca > 0) "a mais" else "a menos"} que em $mesAnterior."
        val antes = anteriores.toMap()
        val subiu = atuais.map { (id, v) -> id to v - (antes[id] ?: 0L) }.filter { it.second > 0 }.maxByOrNull { it.second }
        val itens = listOf(reais(null, abs(diferenca))) + anoAnterior
        if (subiu == null) return Fato(p.intencao, mes, inicio, itens)
        return Fato(
            p.intencao, mes,
            "$inicio Quem mais subiu foi ${b.nome(subiu.first)} (+${formatarReaisInteiros(subiu.second)}).",
            itens + reais(b.nome(subiu.first), subiu.second),
        )
    }

    private fun maiorGasto(p: Pergunta, b: Base): Fato {
        val categoria = p.categoriaId?.takeIf { it in b.nomes }
        val gastos = b.despesas(p.mes)
        if (gastos.isEmpty()) return semGastos(p, p.mes, b.hoje)
        val candidatos = if (categoria == null) gastos else gastos.filter { it.categoriaId == categoria }
        val maior = candidatos.maxWithOrNull(compareBy({ it.valorCentavos }, { -it.id }))
        val mes = rotulo(p.mes, b.hoje)
        if (maior == null) return fato(p, mes, "Em $mes você não gastou com ${b.nome(categoria!!)}.")
        val onde = maior.descricao?.takeIf { it.isNotBlank() } ?: b.nome(maior.categoriaId)
        val dia = (maior.dataCompra ?: maior.data).dayOfMonth
        val em = if (categoria == null) "" else " em ${b.nome(categoria)}"
        return fato(
            p, mes, "Seu maior gasto de $mes$em foi ${formatarReaisInteiros(maior.valorCentavos)}: $onde, no dia $dia.",
            reais(onde, maior.valorCentavos), num(onde, dia),
        )
    }

    private fun orcamentoRestante(p: Pergunta, b: Base, orcamentos: List<Orcamento>): Fato {
        val categoria = p.categoriaId?.takeIf { it in b.nomes }
        val mes = rotulo(p.mes, b.hoje)
        // Mesma regra da tela de Orçamento: limite herdado do mais recente até o mês, 0 = sem orçamento, sem "Fatura"
        val limites = orcamentos.map { it.categoriaId }.distinct()
            .filter { it != b.faturaId && (categoria == null || it == categoria) }
            .mapNotNull { id -> limiteDoMes(orcamentos, id, p.mes)?.let { id to it } }
        if (limites.isEmpty()) {
            return if (categoria == null) fato(p, mes, "Você não definiu orçamento para $mes.")
            else fato(p, mes, "Você não definiu orçamento de ${b.nome(categoria)} para $mes.")
        }
        val gastoPorCategoria = b.gastoDoOrcamento(p.mes)
        val limite = limites.sumOf { it.second }
        val gasto = limites.sumOf { gastoPorCategoria[it.first] ?: 0L }
        val orcamento = if (categoria == null) "orçamento de $mes" else "orçamento de ${b.nome(categoria)} em $mes"
        val rot = categoria?.let { b.nome(it) }
        val restante = limite - gasto
        if (restante < 0) {
            return fato(
                p, mes, "Você passou ${formatarReaisInteiros(-restante)} do $orcamento (${formatarReaisInteiros(limite)}).",
                reais(rot, -restante), reais(rot, limite),
            )
        }
        val inicio = "Do $orcamento ainda restam ${formatarReaisInteiros(restante)} de " +
            "${formatarReaisInteiros(limite)} (${porcento(gasto, limite)}% usado)."
        val itens = listOf(reais(rot, restante), reais(rot, limite), pct(rot, porcento(gasto, limite)))
        if (categoria != null || limites.size < 2) return Fato(p.intencao, mes, inicio, itens)
        val maisPerto = limites.maxByOrNull { (gastoPorCategoria[it.first] ?: 0L).toDouble() / it.second }
            ?: return Fato(p.intencao, mes, inicio, itens)
        val porcentoPerto = porcento(gastoPorCategoria[maisPerto.first] ?: 0L, maisPerto.second)
        return Fato(
            p.intencao, mes, "$inicio Mais perto do limite: ${b.nome(maisPerto.first)} ($porcentoPerto%).",
            itens + pct(b.nome(maisPerto.first), porcentoPerto),
        )
    }

    private fun assinaturas(p: Pergunta, recorrentes: List<DespesaRecorrente>): Fato {
        val lista = recorrentes.filter { it.tipo == TipoTransacao.DESPESA }.sortedByDescending { it.valorCentavos }
        if (lista.isEmpty()) return fato(p, null, "Não encontrei assinaturas.")
        val totalCentavos = lista.sumOf { it.valorCentavos }
        val total = formatarReaisInteiros(totalCentavos)
        val quantas = if (lista.size == 1) "1 assinatura" else "${lista.size} assinaturas"
        val maiores = lista.take(3)
        val itens = maiores.map { "${it.nome} (${formatarReaisInteiros(it.valorCentavos)})" }
        val enumerado = if (itens.size == 1) itens[0] else itens.dropLast(1).joinToString(", ") + " e " + itens.last()
        val frase = if (lista.size <= 3) "Você tem $quantas, $total por mês: $enumerado."
        else "Você tem $quantas, $total por mês. As maiores: $enumerado."
        return Fato(
            p.intencao, null, frase,
            listOf(num(null, lista.size), reais(null, totalCentavos)) + maiores.map { reais(it.nome, it.valorCentavos) },
        )
    }

    private fun poupanca(p: Pergunta, b: Base): Fato {
        val mes = rotulo(p.mes, b.hoje)
        val renda = b.receitas(p.mes).sumOf { it.valorCentavos }
        if (renda == 0L) return fato(p, mes, "Não encontrei receitas em $mes, então não dá para calcular quanto sobrou.")
        val gasto = b.despesas(p.mes).sumOf { it.valorCentavos }
        val inicio = "Em $mes você recebeu ${formatarReaisInteiros(renda)} e gastou ${formatarReaisInteiros(gasto)}:"
        val saldo = renda - gasto
        val itens = listOf(reais(null, renda), reais(null, gasto))
        return if (saldo >= 0) {
            Fato(
                p.intencao, mes, "$inicio sobraram ${formatarReaisInteiros(saldo)} (${porcento(saldo, renda)}% da renda).",
                itens + reais(null, saldo) + pct(null, porcento(saldo, renda)),
            )
        } else {
            Fato(p.intencao, mes, "$inicio faltaram ${formatarReaisInteiros(-saldo)}.", itens + reais(null, -saldo))
        }
    }

    private fun receitas(p: Pergunta, b: Base): Fato {
        val mes = rotulo(p.mes, b.hoje)
        val entradas = b.receitas(p.mes)
        if (entradas.isEmpty()) return fato(p, mes, "Não encontrei receitas em $mes.")
        val total = entradas.sumOf { it.valorCentavos }
        val inicio = "Em $mes você recebeu ${formatarReaisInteiros(total)}."
        if (entradas.size < 2) return fato(p, mes, inicio, reais(null, total))
        val maior = entradas.maxWith(compareBy({ it.valorCentavos }, { -it.id }))
        val de = maior.descricao?.takeIf { it.isNotBlank() } ?: b.nome(maior.categoriaId)
        return fato(
            p, mes, "$inicio A maior entrada foi ${formatarReaisInteiros(maior.valorCentavos)} ($de).",
            reais(null, total), reais(de, maior.valorCentavos),
        )
    }

    /** Média dos meses fechados (os até 6 antes do mês de [Base.hoje]) que têm gasto, só da categoria se houver. */
    private fun mediaMensal(p: Pergunta, b: Base): Fato {
        val atual = YearMonth.from(b.hoje)
        val meses = b.meses().filter { it < atual && it >= atual.minusMonths(MESES_DA_MEDIA.toLong()) }
        if (meses.isEmpty()) return fato(p, null, "Ainda não há um mês fechado com gastos para calcular a média.")
        val categoria = p.categoriaId?.takeIf { it in b.nomes }
        val total = meses.sumOf { mes ->
            b.despesas(mes).filter { categoria == null || it.categoriaId == categoria }.sumOf { it.valorCentavos }
        }
        val periodo = if (meses.size == 1) "último mês" else "últimos ${meses.size} meses"
        val com = if (categoria == null) "" else " com ${b.nome(categoria)}"
        val media = reais(categoria?.let { b.nome(it) }, total / meses.size)
        return Fato(
            p.intencao, null, "Em média você gasta ${formatarReaisInteiros(total / meses.size)} por mês$com ($periodo).",
            if (meses.size == 1) listOf(media) else listOf(media, num(null, meses.size)),
        )
    }

    /** `poupanca` do contrato 3: um mês responde como sempre; vários somam o período. */
    internal fun sobraNoPeriodo(codigo: String, dados: DadosDaConversa): Fato {
        val b = Base(dados.transacoes, dados.categorias, dados.hoje)
        val i = resolverPeriodo(codigo, dados.mesAtual, dados.hoje)
            ?: return Fato(Intencao.POUPANCA, null, TEXTO_DESCONHECIDA, emptyList())
        if (!i.porDia && i.meses.size == 1) return poupanca(Pergunta(Intencao.POUPANCA, 1f, i.meses.single(), null), b)
        val renda = b.noIntervalo(TipoTransacao.RECEITA, i).sumOf { it.valorCentavos }
        if (renda == 0L) {
            return Fato(
                Intencao.POUPANCA, i.rotulo, "${i.abertura} não encontrei receitas, então não dá para calcular quanto sobrou.", emptyList(),
            )
        }
        val gasto = b.noIntervalo(TipoTransacao.DESPESA, i).sumOf { it.valorCentavos }
        val saldo = renda - gasto
        val inicio = "${i.abertura} você recebeu ${formatarReaisInteiros(renda)} e gastou ${formatarReaisInteiros(gasto)}:"
        val itens = listOf(reais(null, renda), reais(null, gasto), reais(null, abs(saldo)))
        return if (saldo >= 0) {
            Fato(
                Intencao.POUPANCA, i.rotulo, "$inicio sobraram ${formatarReaisInteiros(saldo)} (${porcento(saldo, renda)}% da renda).",
                itens + pct(null, porcento(saldo, renda)),
            )
        } else {
            Fato(Intencao.POUPANCA, i.rotulo, "$inicio faltaram ${formatarReaisInteiros(-saldo)}.", itens)
        }
    }

    /** `atipicos` do contrato 3: um mês responde como sempre; vários listam o que caiu no período. */
    internal fun foraDoPadraoNoPeriodo(codigo: String, dados: DadosDaConversa): Fato {
        val b = Base(dados.transacoes, dados.categorias, dados.hoje)
        val i = resolverPeriodo(codigo, dados.mesAtual, dados.hoje)
            ?: return Fato(Intencao.ATIPICOS, null, TEXTO_DESCONHECIDA, emptyList())
        if (!i.porDia && i.meses.size == 1) {
            return atipicosDoMes(Pergunta(Intencao.ATIPICOS, 1f, i.meses.single(), null), b, dados.atipicos)
        }
        val achados = dados.atipicos.mapNotNull { a ->
            val t = b.transacao(a.transacaoId) ?: return@mapNotNull null
            val dia = t.dataCompra ?: t.data
            val dentro = if (i.porDia) dia in i.inicio..i.fim else YearMonth.from(dia) in i.meses
            if (!dentro) return@mapNotNull null
            Triple(a, t.descricao?.takeIf { it.isNotBlank() } ?: b.nome(t.categoriaId), YearMonth.from(dia))
        }.sortedByDescending { it.third }.take(5)
        if (achados.isEmpty()) {
            return Fato(Intencao.ATIPICOS, i.rotulo, "${i.abertura} não vi nada fora do padrão.", emptyList())
        }
        val trechos = achados.map { (a, onde, m) ->
            "$onde, ${formatarReaisInteiros(a.valorCentavos)} em ${rotulo(m, b.hoje)} (${motivo(a)})"
        }
        val abertura = i.abertura.replaceFirstChar { it.lowercase() }
        return Fato(
            Intencao.ATIPICOS, null, "Fora do padrão $abertura: ${trechos.joinToString("; ")}.",
            // "nos últimos 3 meses": o número do período também precisa estar nos itens
            Regex("[0-9]+").findAll(abertura).map { ItemDoFato(null, TipoValor.NUMERO, it.value) }.toList() +
            achados.flatMap { (a, _, m) ->
                listOfNotNull(reais(rotulo(m, b.hoje), a.valorCentavos), a.valorReferenciaCentavos?.let { reais(rotulo(m, b.hoje), it) })
            },
        )
    }

    private fun atipicosDoMes(p: Pergunta, b: Base, atipicos: List<Atipico>): Fato {
        val achados = atipicos.sortedByDescending { it.pontuacao }.mapNotNull { a ->
            val t = b.transacao(a.transacaoId) ?: return@mapNotNull null
            val onde = t.descricao?.takeIf { it.isNotBlank() } ?: b.nome(t.categoriaId)
            Triple(a, onde, YearMonth.from(t.dataCompra ?: t.data))
        }
        val doMes = achados.filter { it.third == p.mes }.take(3)
        val outros = achados.filter { it.third != p.mes }.sortedByDescending { it.third }.take(3)
        val mes = rotulo(p.mes, b.hoje)
        val inicio = if (doMes.isEmpty()) {
            "Não vi nada fora do padrão em $mes."
        } else {
            val trechos = doMes.map { (a, onde) -> "$onde, ${formatarReaisInteiros(a.valorCentavos)} (${motivo(a)})" }
            "Fora do padrão em $mes: ${trechos.joinToString("; ")}."
        }
        fun itens(rotulo: String, a: Atipico) =
            listOfNotNull(reais(rotulo, a.valorCentavos), a.valorReferenciaCentavos?.let { reais(rotulo, it) })
        val itensDoMes = doMes.flatMap { (a, onde) -> itens(onde, a) }
        if (outros.isEmpty()) return Fato(p.intencao, mes, inicio, itensDoMes)
        val trechos = outros.map { (a, onde, m) ->
            "$onde, ${formatarReaisInteiros(a.valorCentavos)} em ${rotulo(m, b.hoje)} (${motivo(a)})"
        }
        // Fato sem período e item de outro mês preso ao nome do mês: a frase não pode trocar o mês de um gasto
        return Fato(
            p.intencao, null, "$inicio Em outros meses: ${trechos.joinToString("; ")}.",
            itensDoMes + outros.flatMap { (a, _, m) -> itens(rotulo(m, b.hoje), a) },
        )
    }

    private fun motivo(a: Atipico): String {
        val tipico = a.valorReferenciaCentavos?.let { ", típico ${formatarReaisInteiros(it)}" }.orEmpty()
        return when (a.motivo) {
            MotivoAtipico.DUPLICADO -> "possível duplicado"
            MotivoAtipico.VALOR_ALTO_NO_LOCAL -> "acima do comum no local$tipico"
            MotivoAtipico.VALOR_ALTO_NA_CATEGORIA -> "acima do comum na categoria$tipico"
            MotivoAtipico.LOCAL_NOVO_CARO -> "local novo e caro$tipico"
        }
    }

    private val NUMERO_NO_TEXTO = Regex("(R\\$[ \u00A0]?)?([0-9]+(?:\\.[0-9]{3})*(?:,[0-9]+)?)( ?%)?")

    private fun comoEconomizar(p: Pergunta, recomendacoes: List<Recomendacao>): Fato {
        if (recomendacoes.isEmpty()) return fato(p, null, "Não vi nada para ajustar agora.")
        val trechos = recomendacoes.take(3).map { r ->
            val detalhe = r.detalhe.trim().trimEnd('.')
            if (detalhe.isEmpty()) r.titulo else "${r.titulo} ($detalhe)"
        }
        // Título e detalhe citam valores e percentuais: viram itens para a frase não ter número solto
        val itens = trechos.flatMap { t ->
            NUMERO_NO_TEXTO.findAll(t).map { m ->
                val tipo = when {
                    m.groups[1] != null -> TipoValor.REAIS
                    m.groups[3] != null -> TipoValor.PORCENTO
                    else -> TipoValor.NUMERO
                }
                ItemDoFato(null, tipo, m.groupValues[2])
            }.toList()
        }
        return Fato(p.intencao, null, "Para economizar: ${trechos.joinToString("; ")}.", itens)
    }
}
