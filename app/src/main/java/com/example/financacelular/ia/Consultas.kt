package com.example.financacelular.ia

import com.example.financacelular.data.FormaPagamento
import com.example.financacelular.data.TipoTransacao
import com.example.financacelular.data.Transacao
import com.example.financacelular.ia.llm.DadosDaConversa
import com.example.financacelular.ia.llm.Fato
import com.example.financacelular.ia.llm.ItemDoFato
import com.example.financacelular.ia.llm.TipoValor
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import kotlin.math.abs

enum class Agrupamento { CATEGORIA, NOME, DIA, MES, PAGAMENTO, DIA_SEMANA, LANCAMENTO }

enum class Medida { TOTAL, QUANTIDADE, MEDIA, MAIOR, MENOR }

data class Consulta(
    val tipo: TipoTransacao = TipoTransacao.DESPESA,
    val periodo: String = "atual",
    val categoriaId: Long? = null,
    val texto: String? = null,
    val agrupar: Agrupamento? = null,
    val medida: Medida = Medida.TOTAL,
    val compararCom: String? = null,
    /** Dia (ou primeiro dia) e último dia, no mês do [periodo]; com [ateMes], o último dia é o desse mês. */
    val dia: Int? = null,
    val ateDia: Int? = null,
    val ateMes: YearMonth? = null,
    val diaSemana: DayOfWeek? = null,
    val pagamento: FormaPagamento? = null,
    val cartaoId: Long? = null,
    /** Só valores estritamente acima/abaixo, em centavos. */
    val acimaDe: Long? = null,
    val abaixoDe: Long? = null,
)

/** A ferramenta `consultar`: filtra os lançamentos realizados, agrupa, mede e compara. */
object Consultas {
    private const val MAX_GRUPOS = 5
    private const val MAX_NOME = 40
    private const val MESES_DA_MEDIA = 3L
    private val NOS_DIAS = mapOf(
        DayOfWeek.MONDAY to "às segundas", DayOfWeek.TUESDAY to "às terças", DayOfWeek.WEDNESDAY to "às quartas",
        DayOfWeek.THURSDAY to "às quintas", DayOfWeek.FRIDAY to "às sextas", DayOfWeek.SATURDAY to "aos sábados",
        DayOfWeek.SUNDAY to "aos domingos",
    )
    private val NOMES_DOS_DIAS = mapOf(
        DayOfWeek.MONDAY to "segunda", DayOfWeek.TUESDAY to "terça", DayOfWeek.WEDNESDAY to "quarta",
        DayOfWeek.THURSDAY to "quinta", DayOfWeek.FRIDAY to "sexta", DayOfWeek.SATURDAY to "sábado",
        DayOfWeek.SUNDAY to "domingo",
    )
    private val NA_FORMA = mapOf(
        FormaPagamento.DEBITO to "no débito", FormaPagamento.CARTAO_CREDITO to "no crédito",
        FormaPagamento.DINHEIRO to "em dinheiro",
    )

    /** [maxLinhas] = quantos grupos ou lançamentos uma lista mostra (o contrato 5 pede mais). */
    fun consultar(c: Consulta, dados: DadosDaConversa, maxLinhas: Int = MAX_GRUPOS): Fato {
        fun intervaloDe(codigo: String, ateMes: YearMonth?) =
            resolverPeriodo(codigo, dados.mesAtual, dados.hoje)?.recortar(c.dia, ateMes, c.ateDia, dados.hoje)
        val base = RespondedorDePerguntas.Base(dados.transacoes, dados.categorias, dados.hoje)
        val tudo = c.periodo == TODO_O_HISTORICO
        // do mês do primeiro lançamento até o mês aberto
        fun historicoInteiro(): Intervalo? {
            val de = base.primeiroMes(c.tipo)?.takeIf { it < dados.mesAtual } ?: dados.mesAtual
            return resolverPeriodo(de.toString(), dados.mesAtual, dados.hoje)?.recortar(null, dados.mesAtual, null, dados.hoje)
        }
        val intervalo = (if (tudo) historicoInteiro() else intervaloDe(c.periodo, c.ateMes))
            ?: return Fato(Intencao.CONSULTAR, null, "Não entendi o período pedido.", emptyList())
        val categoria = c.categoriaId?.takeIf { it in base.nomes }?.let { base.nome(it) }
        val texto = c.texto?.trim()?.take(30)?.takeIf { it.isNotEmpty() }
        fun nomeDe(t: Transacao) = (t.descricao?.trim()?.takeIf { it.isNotEmpty() } ?: base.nome(t.categoriaId))
            .take(MAX_NOME).trim()
        val cartao = dados.cartoes.firstOrNull { it.id == c.cartaoId }?.nome?.take(MAX_NOME)
        // quem pergunta por crédito ou cartão quer as compras mesmo com a fatura em aberto
        val noCredito = c.pagamento == FormaPagamento.CARTAO_CREDITO || c.cartaoId != null
        fun filtrar(i: Intervalo) = base.noIntervalo(c.tipo, i, noCredito)
            .filter { c.pagamento == null || it.formaPagamento == c.pagamento }
            .filter { c.cartaoId == null || it.cartaoId == c.cartaoId }
            .filter { c.acimaDe == null || it.valorCentavos > c.acimaDe }
            .filter { c.abaixoDe == null || it.valorCentavos < c.abaixoDe }
            .filter { categoria == null || it.categoriaId == c.categoriaId }
            .filter { texto == null || chave(texto) in chave(it.descricao ?: base.nome(it.categoriaId)) }
            .filter { c.diaSemana == null || dia(it).dayOfWeek == c.diaSemana }

        val receita = c.tipo == TipoTransacao.RECEITA
        val oQue = if (receita) "ganhos" else "gastos"
        val filtro = (categoria?.let { " em $it" } ?: "") + (texto?.let { " com \"$it\"" } ?: "") +
            (c.diaSemana?.let { " " + NOS_DIAS.getValue(it) } ?: "") +
            (c.pagamento?.let { " " + NA_FORMA.getValue(it) } ?: "") + (cartao?.let { " no cartão $it" } ?: "") +
            (c.acimaDe?.let { " acima de ${formatarReaisInteiros(it)}" } ?: "") +
            (c.abaixoDe?.let { " abaixo de ${formatarReaisInteiros(it)}" } ?: "")
        val rotulo = categoria ?: texto ?: cartao
        val lista = filtrar(intervalo)
        // os limites citados no filtro também são números da frase, e precisam estar nos itens
        val limites = listOfNotNull(c.acimaDe, c.abaixoDe).map { reais(null, it) }
        val aberta = if (noCredito && lista.any(base::estaEmAberto)) " (inclui fatura em aberto)" else ""

        // um intervalo entre meses já tem duas pontas, e o histórico inteiro não tem outro período: não se comparam
        val outro = c.compararCom?.takeIf { c.ateMes == null && !tudo }?.let { intervaloDe(it, null) }
        if (outro != null) {
            val fato = comparar(c.medida, oQue, filtro, intervalo, lista, outro, filtrar(outro))
            return fato.copy(itens = fato.itens + limites)
        }
        if (lista.isEmpty()) {
            return Fato(Intencao.CONSULTAR, intervalo.rotulo, "${intervalo.abertura} não encontrei $oQue$filtro.", limites)
        }
        val itens = ArrayList<ItemDoFato>()
        // os itens do resultado vêm primeiro; os limites do filtro, no fim
        fun fato(frase: String) =
            Fato(Intencao.CONSULTAR, intervalo.rotulo, frase.removeSuffix(".") + "$aberta.", itens + limites)

        if (c.agrupar == Agrupamento.LANCAMENTO) {
            val ordem = when (c.medida) {
                Medida.MAIOR -> compareByDescending<Transacao> { it.valorCentavos }
                Medida.MENOR -> compareBy<Transacao> { it.valorCentavos }
                else -> compareByDescending<Transacao> { dia(it) }
            }.thenBy { it.id }
            val partes = lista.sortedWith(ordem).take(maxLinhas).map { t ->
                val nome = nomeDe(t)
                val d = dia(t)
                val quando = "dia ${d.dayOfMonth}" + if (intervalo.meses.size > 1) " de ${nomeDoMes(d.monthValue)}" else ""
                itens += reais(nome, t.valorCentavos)
                itens += numero(nome, d.dayOfMonth.toLong())
                "$nome ${formatarReaisInteiros(t.valorCentavos)} ($quando, ${nomeDaForma(t.formaPagamento).lowercase(Locale.ROOT)})"
            }
            val total = lista.sumOf { it.valorCentavos }
            itens += reais(null, total)
            itens += numero(null, lista.size.toLong())
            val quantos = if (lista.size == 1) "1 lançamento" else "${lista.size} lançamentos"
            return fato(
                "${intervalo.abertura}, seus $oQue$filtro: ${partes.joinToString("; ")}; " +
                    "ao todo $quantos, ${formatarReaisInteiros(total)}.",
            )
        }

        if (c.agrupar != null) {
            val variosMeses = intervalo.meses.size > 1
            val grupos = lista.groupBy { t ->
                when (c.agrupar) {
                    Agrupamento.CATEGORIA -> t.categoriaId.toString()
                    Agrupamento.NOME -> chave(nomeDe(t))
                    Agrupamento.DIA -> dia(t).toString()
                    Agrupamento.MES -> mesDe(t)
                    Agrupamento.PAGAMENTO -> t.formaPagamento.name
                    Agrupamento.DIA_SEMANA -> dia(t).dayOfWeek.name
                    Agrupamento.LANCAMENTO -> t.id.toString()
                }
            }.values.map { g ->
                val t = g.first()
                val nome = when (c.agrupar) {
                    Agrupamento.CATEGORIA -> base.nome(t.categoriaId).take(MAX_NOME)
                    Agrupamento.NOME -> nomeDe(t)
                    Agrupamento.DIA -> dia(t).let {
                        if (variosMeses) "${it.dayOfMonth} de ${nomeDoMes(it.monthValue)}" else "dia ${it.dayOfMonth}"
                    }
                    Agrupamento.MES -> mesDe(t).split('-').let { (a, m) ->
                        nomeDoMes(m.toInt()) + if (a.toInt() == dados.hoje.year) "" else " de $a"
                    }
                    Agrupamento.PAGAMENTO -> nomeDaForma(t.formaPagamento)
                    Agrupamento.DIA_SEMANA -> NOMES_DOS_DIAS.getValue(dia(t).dayOfWeek)
                    Agrupamento.LANCAMENTO -> nomeDe(t)
                }
                nome to medir(c.medida, g)
            }
            val ordenados = if (c.medida == Medida.MENOR) grupos.sortedBy { it.second } else grupos.sortedByDescending { it.second }
            val total = lista.sumOf { it.valorCentavos }
            val contar = c.medida == Medida.QUANTIDADE
            val comPorcento = c.agrupar == Agrupamento.CATEGORIA && c.medida == Medida.TOTAL && total > 0
            fun parte(nome: String, valor: Long): String {
                if (contar) {
                    itens += numero(nome, valor)
                    return "$nome $valor ${if (valor == 1L) "vez" else "vezes"}"
                }
                itens += reais(nome, valor)
                return "$nome ${formatarReaisInteiros(valor)}"
            }
            val partes = ordenados.take(maxLinhas).map { (nome, valor) ->
                val texto1 = parte(nome, valor)
                if (!comPorcento) texto1 else {
                    val p = Math.round(valor * 100.0 / total)
                    itens += ItemDoFato(nome, TipoValor.PORCENTO, p.toString())
                    "$texto1 ($p%)"
                }
            }.toMutableList()
            val resto = ordenados.drop(maxLinhas)
            if (resto.isNotEmpty() && (c.medida == Medida.TOTAL || contar)) partes += parte("outros", resto.sumOf { it.second })
            val por = when (c.agrupar) {
                Agrupamento.CATEGORIA -> "categoria"
                Agrupamento.NOME -> "nome"
                Agrupamento.DIA -> "dia"
                Agrupamento.MES -> "mês"
                Agrupamento.PAGAMENTO -> "forma de pagamento"
                Agrupamento.DIA_SEMANA -> "dia da semana"
                Agrupamento.LANCAMENTO -> "lançamento"
            }
            val medida = when (c.medida) {
                Medida.TOTAL -> ""
                Medida.QUANTIDADE -> ", em quantidade"
                Medida.MEDIA -> ", média por lançamento"
                Medida.MAIOR -> ", maior lançamento"
                Medida.MENOR -> ", menores primeiro"
            }
            return fato("${intervalo.abertura}, seus $oQue$filtro por $por$medida: ${partes.joinToString("; ")}.")
        }

        val total = lista.sumOf { it.valorCentavos }
        return when (c.medida) {
            Medida.TOTAL -> {
                itens += reais(rotulo, total)
                fato("${intervalo.abertura} você ${if (receita) "recebeu" else "gastou"} ${formatarReaisInteiros(total)}$filtro.")
            }
            Medida.QUANTIDADE -> {
                itens += numero(rotulo, lista.size.toLong())
                itens += reais(rotulo, total)
                val quantos = if (lista.size == 1) "foi 1 ${oQue.dropLast(1)}" else "foram ${lista.size} $oQue"
                fato("${intervalo.abertura} $quantos$filtro, somando ${formatarReaisInteiros(total)}.")
            }
            Medida.MEDIA -> {
                val meses = lista.map(::mesDe).distinct().size
                val media = total / meses
                itens += reais(rotulo, media)
                itens += numero(rotulo, meses.toLong())
                val palavra = if (meses == 1) "mês" else "meses"
                fato(
                    "${intervalo.abertura} a média por mês$filtro foi de ${formatarReaisInteiros(media)}, " +
                        "em $meses $palavra com lançamento.",
                )
            }
            Medida.MAIOR, Medida.MENOR -> {
                val ordem = compareBy<Transacao>({ it.valorCentavos }, { -it.id })
                val t = if (c.medida == Medida.MAIOR) lista.maxWith(ordem) else lista.minWith(ordem)
                val nome = nomeDe(t)
                val d = dia(t)
                val quando = "dia ${d.dayOfMonth}" + if (intervalo.meses.size > 1) " de ${nomeDoMes(d.monthValue)}" else ""
                itens += reais(nome, t.valorCentavos)
                itens += numero(nome, d.dayOfMonth.toLong())
                val qual = (if (c.medida == Medida.MAIOR) "maior " else "menor ") + if (receita) "ganho" else "gasto"
                fato("${intervalo.abertura} seu $qual$filtro foi ${formatarReaisInteiros(t.valorCentavos)}: $nome, no $quando.")
            }
        }
    }

    /**
     * Números que enriquecem a resposta de um total do mês: a média dos meses anteriores e, acima dela, quanto um corte
     * economizaria. Vazio para qualquer outro recorte.
     */
    fun contexto(c: Consulta, dados: DadosDaConversa): List<Fato> {
        val simples = Consulta(periodo = c.periodo, categoriaId = c.categoriaId)
        if (c != simples) return emptyList()
        val intervalo = resolverPeriodo(c.periodo, dados.mesAtual, dados.hoje) ?: return emptyList()
        val mes = intervalo.meses.singleOrNull()?.takeUnless { intervalo.porDia } ?: return emptyList()
        val base = RespondedorDePerguntas.Base(dados.transacoes, dados.categorias, dados.hoje)
        fun gastos(m: YearMonth) = base.noIntervalo(TipoTransacao.DESPESA, Intervalo(m.atDay(1), m.atEndOfMonth(), false, ""))
        val anteriores = (1..MESES_DA_MEDIA).map { gastos(mes.minusMonths(it)) }.filter { it.isNotEmpty() }
        if (anteriores.isEmpty()) return emptyList()
        fun daCategoria(l: List<Transacao>) = l.filter { c.categoriaId == null || it.categoriaId == c.categoriaId }
        val media = daCategoria(anteriores.flatten()).sumOf { it.valorCentavos } / anteriores.size
        val atual = daCategoria(gastos(mes)).sumOf { it.valorCentavos }
        if (media <= 0 || atual <= 0) return emptyList()
        val nome = c.categoriaId?.takeIf { it in base.nomes }?.let { base.nome(it) }
        val em = nome?.let { " em $it" }.orEmpty()
        val meses = anteriores.size
        val nosMeses = if (meses == 1) "no mês anterior" else "nos $meses meses anteriores"
        val comparacao = Fato(
            Intencao.CONSULTAR, null, "Para comparar, a média$em $nosMeses foi de ${formatarReaisInteiros(media)}.",
            listOfNotNull(reais(nome, media), numero(null, meses.toLong()).takeIf { meses > 1 }),
        )
        if (nome == null || atual * 10 <= media * 11) return listOf(comparacao)
        val corte = atual / 10
        val conselho = Fato(
            Intencao.CONSULTAR, null, "Cortar 10% do que foi gasto em $nome economizaria ${formatarReaisInteiros(corte)}.",
            listOf(ItemDoFato(nome, TipoValor.PORCENTO, "10"), reais(nome, corte)),
        )
        return listOf(comparacao, conselho)
    }

    /** Só total, quantidade e média comparam; "maior" e "menor" comparam o total. */
    private fun comparar(
        medida: Medida, oQue: String, filtro: String,
        a: Intervalo, deA: List<Transacao>, b: Intervalo, deB: List<Transacao>,
    ): Fato {
        if (deA.isEmpty() && deB.isEmpty()) {
            return Fato(Intencao.CONSULTAR, null, "Não encontrei $oQue$filtro em ${a.rotulo} nem em ${b.rotulo}.", emptyList())
        }
        val usada = if (medida == Medida.MEDIA || medida == Medida.QUANTIDADE) medida else Medida.TOTAL
        // Um mês contra vários: o total de um não se compara com a soma dos outros, então compara a média por mês
        val porMes = usada == Medida.TOTAL && !a.porDia && !b.porDia && a.meses.size != b.meses.size
        val x = if (deA.isEmpty()) 0L else if (porMes) medir(usada, deA) / a.meses.size else medir(usada, deA)
        val y = if (deB.isEmpty()) 0L else if (porMes) medir(usada, deB) / b.meses.size else medir(usada, deB)
        val contar = usada == Medida.QUANTIDADE
        fun item(v: Long) = if (contar) numero(null, v) else reais(null, v)
        fun mostrar(v: Long) = if (contar) v.toString() else formatarReaisInteiros(v)
        val diferenca = abs(x - y)
        val sentido = if (x > y) "a mais" else if (x < y) "a menos" else "de diferença"
        val que = when (usada) {
            Medida.QUANTIDADE -> "a quantidade de $oQue"
            Medida.MEDIA -> "a média por lançamento de $oQue"
            else -> if (porMes) "a média por mês de $oQue" else "o total de $oQue"
        }
        val frase = "${a.abertura}, $que$filtro foi ${mostrar(x)}; ${b.abertura.lowercase(Locale.ROOT)}, ${mostrar(y)}: " +
            "${mostrar(diferenca)} $sentido."
        // O outro período vira rótulo do valor dele; um ano ("2025") é só dígitos e entra como número conferido
        val soDigitos = b.rotulo.all { it.isDigit() }
        val doOutro = item(y).let { if (soDigitos) it else it.copy(rotulo = b.rotulo) }
        val itens = listOfNotNull(item(x), doOutro, item(diferenca), if (soDigitos) numero(null, b.rotulo.toLong()) else null)
        return Fato(Intencao.CONSULTAR, a.rotulo, frase, itens)
    }

    private fun medir(m: Medida, l: List<Transacao>): Long = when (m) {
        Medida.TOTAL -> l.sumOf { it.valorCentavos }
        Medida.QUANTIDADE -> l.size.toLong()
        Medida.MEDIA -> l.sumOf { it.valorCentavos } / l.size
        Medida.MAIOR -> l.maxOf { it.valorCentavos }
        Medida.MENOR -> l.minOf { it.valorCentavos }
    }

    private fun nomeDaForma(f: FormaPagamento) = when (f) {
        FormaPagamento.DINHEIRO -> "Dinheiro"
        FormaPagamento.DEBITO -> "Débito"
        FormaPagamento.CARTAO_CREDITO -> "Crédito"
    }

    /** Para comparar nomes: sem acento, minúsculas, espaços simples. */
    internal fun chave(s: String): String =
        NormalizacaoTexto.semAcento(s.lowercase(Locale.ROOT)).replace(Regex("\\s+"), " ").trim()

    private fun dia(t: Transacao): LocalDate = t.dataCompra ?: t.data
    private fun mesDe(t: Transacao): String = t.anoMes ?: t.data.toString().take(7)
    private fun nomeDoMes(m: Int) = Perguntas.NOMES_DOS_MESES[m - 1]
    private fun reais(rotulo: String?, centavos: Long) =
        ItemDoFato(rotulo, TipoValor.REAIS, formatarReaisInteiros(centavos).removePrefix("R$ "))

    private fun numero(rotulo: String?, n: Long) = ItemDoFato(rotulo, TipoValor.NUMERO, n.toString())
}
