package com.example.financacelular.ia.conversa

import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.regras.limiteDoMes
import com.example.financacelular.ia.calculos.Analises
import com.example.financacelular.ia.calculos.Carteira
import com.example.financacelular.ia.calculos.Citador
import com.example.financacelular.ia.calculos.DadosDaConversa
import com.example.financacelular.ia.calculos.Fato
import com.example.financacelular.ia.calculos.Intencao
import com.example.financacelular.ia.calculos.ItemDoFato
import com.example.financacelular.ia.calculos.RespondedorDePerguntas
import com.example.financacelular.ia.calculos.TipoValor
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs

/**
 * O resumo da situação que abre a conversa do contrato 5: linhas curtas, períodos pelo nome, sem frase de conclusão;
 * seção sem dado não aparece. A [Fato.frase] é o texto inteiro e os itens são os números que a resposta pode citar.
 */
object ResumoParaIa {
    private const val MAX_CATEGORIAS = 6
    private const val MAX_ORCAMENTOS = 6
    private const val MAX_FIXOS = 8
    private const val MAX_METAS = 8
    private const val MAX_TIPOS = 5
    private const val MAX_CURTO = 3
    private const val MAX_NOME = 40
    private const val MESES_DA_MEDIA = 3L
    private const val MESES_DOS_ATIPICOS = 3L
    private const val DIAS_DOS_FIXOS = 10L
    private const val ORCAMENTO_PERTO = 80L

    fun montar(dados: DadosDaConversa): Fato = Montagem(dados).montar()

    private class Montagem(private val dados: DadosDaConversa) {
        private val base = RespondedorDePerguntas.Base(dados.transacoes, dados.categorias, dados.hoje)
        private val mes = dados.mesAtual
        private val linhas = ArrayList<String>()
        private val c = Citador(dados.hoje)

        fun montar(): Fato {
            linhas += "RESUMO (valores em reais)"
            cabecalho()
            nomesDasCategorias()
            doMes()
            categorias()
            orcamentos()
            cartoes()
            parcelas()
            fixos()
            metas()
            investimentos()
            atipicos()
            afazeres()
            recomendacoes()
            return Fato(Intencao.RESUMO_DO_MES, null, linhas.joinToString("\n"), c.itens)
        }

        private fun cabecalho() {
            val hoje = dados.hoje
            c.numero(null, hoje.year.toLong())
            val escrito = c.dia(null, hoje)
            val nome = dados.nome.trim().take(MAX_NOME)
            val dono = if (nome.isEmpty()) "" else " Nome: $nome."
            linhas += "Hoje: $escrito/${hoje.year}. Mês aberto: ${c.mes(mes)}.$dono"
        }

        /** Os nomes que o modelo pode pedir nas consultas. */
        private fun nomesDasCategorias() {
            fun nomes(tipo: TipoTransacao) = dados.categorias.filter { it.tipo == tipo && it.id != base.faturaId }
                .map { it.nome.take(MAX_NOME) }
            val partes = listOf("de gasto" to nomes(TipoTransacao.DESPESA), "de ganho" to nomes(TipoTransacao.RECEITA))
                .filter { it.second.isNotEmpty() }
            if (partes.isEmpty()) return
            // nome com número ("Carro 2") entra como rótulo: o verificador não trata o número como valor solto
            for (nome in partes.flatMap { it.second }.filter { n -> n.any { it.isDigit() } }) {
                for (n in Regex("[0-9]+").findAll(nome)) c.itens += ItemDoFato(nome, TipoValor.NUMERO, n.value)
            }
            linhas += "Categorias: " + partes.joinToString("; ") { (tipo, l) -> "$tipo ${l.joinToString(", ")}" }
        }

        private fun doMes() {
            val gastos = base.despesas(mes).sumOf { it.valorCentavos }
            val ganhos = base.receitas(mes).sumOf { it.valorCentavos }
            if (gastos == 0L && ganhos == 0L) return
            val emCurso = mes == YearMonth.from(dados.hoje)
            val saldo = ganhos - gastos
            val sobra = if (saldo >= 0) "sobra " + c.reais(null, saldo)
            else "gastou " + c.reais(null, abs(saldo)) + " a mais do que ganhou"
            var linha = c.mes(mes).replaceFirstChar { it.uppercase(Locale.ROOT) } + (if (emCurso) " até hoje" else "") +
                ": gastos ${c.reais(null, gastos)}; ganhos ${c.reais(null, ganhos)}; $sobra."
            val fim = Analises.estimativaDoFim(dados)
            if (fim != null) linha += " Previsão no fim do mês: gastos ${c.reais(null, fim)}."
            linhas += linha
        }

        private fun categorias() {
            val doMes = base.porCategoria(mes).take(MAX_CATEGORIAS)
            if (doMes.isEmpty()) return
            val anteriores = (MESES_DA_MEDIA downTo 1).map { mes.minusMonths(it) }.filter { base.despesas(it).isNotEmpty() }
            val media = anteriores.flatMap { base.despesas(it) }.groupBy { it.categoriaId }
                .mapValues { (_, l) -> l.sumOf { it.valorCentavos } / anteriores.size }
            val quais = if (anteriores.isEmpty()) "" else " (média de ${meses(anteriores)})"
            linhas += "Categorias em ${c.mes(mes)}$quais:"
            for ((id, valor) in doMes) {
                val nome = base.nome(id).take(MAX_NOME)
                val antes = media[id]?.let { " (média ${c.reais(nome, it)})" }.orEmpty()
                linhas += "- $nome ${c.reais(nome, valor)}$antes"
            }
        }

        /** Só os estourados ou perto do limite, pela regra da tela de Orçamento. */
        private fun orcamentos() {
            val gasto = base.gastoDoOrcamento(mes)
            val perto = dados.orcamentos.map { it.categoriaId }.distinct().filter { it != base.faturaId }
                .mapNotNull { id -> limiteDoMes(dados.orcamentos, id, mes)?.let { Triple(id, gasto[id] ?: 0L, it) } }
                .filter { (_, g, limite) -> g * 100 >= limite * ORCAMENTO_PERTO }
                .sortedByDescending { (_, g, limite) -> g.toDouble() / limite }
                .take(MAX_ORCAMENTOS)
            if (perto.isEmpty()) return
            linhas += "Orçamentos: " + perto.joinToString("; ") { (id, g, limite) ->
                val nome = base.nome(id).take(MAX_NOME)
                val usado = if (g > limite) "estourado" else c.porcento(nome, g * 100 / limite)
                "$nome ${c.reais(nome, g)} de ${c.reais(nome, limite)} ($usado)"
            }
        }

        private fun cartoes() {
            if (dados.cartoes.isEmpty()) return
            linhas += "Cartões:"
            linhas += Carteira.linhasDasFaturas(dados, comProxima = false, c)
        }

        private fun parcelas() {
            val abertas = Carteira.comprasEmAndamento(dados)
            if (abertas.isEmpty()) return
            c.numero(null, abertas.size.toLong())
            val compras = if (abertas.size == 1) "1 compra" else "${abertas.size} compras"
            linhas += "Parcelas: $compras em andamento, ${c.reais(null, abertas.sumOf { it.first().valorCentavos })} por mês"
        }

        private fun fixos() {
            val hoje = dados.hoje
            fun proximo(diaDoMes: Int): LocalDate {
                fun em(m: YearMonth) = m.atDay(diaDoMes.coerceIn(1, m.lengthOfMonth()))
                val atual = YearMonth.from(hoje)
                return em(atual).takeUnless { it.isBefore(hoje) } ?: em(atual.plusMonths(1))
            }
            val perto = dados.recorrentes.map { it to proximo(it.diaDoMes) }
                .filter { ChronoUnit.DAYS.between(hoje, it.second) <= DIAS_DOS_FIXOS }
                .sortedBy { it.second }.take(MAX_FIXOS)
            if (perto.isEmpty()) return
            c.numero(null, DIAS_DOS_FIXOS)
            linhas += "Fixos nos próximos $DIAS_DOS_FIXOS dias: " + perto.joinToString("; ") { (r, quando) ->
                val nome = r.nome.take(MAX_NOME)
                val sinal = if (r.tipo == TipoTransacao.RECEITA) "+" else ""
                "${c.dia(nome, quando)} $nome $sinal${c.reais(nome, r.valorCentavos)}"
            }
        }

        private fun metas() {
            if (dados.metas.isEmpty()) return
            linhas += "Metas: " + dados.metas.take(MAX_METAS).joinToString("; ") { m ->
                val nome = m.nome.take(MAX_NOME)
                "$nome ${c.reais(nome, m.valorAtualCentavos)} de ${c.reais(nome, m.valorAlvoCentavos)}"
            }
        }

        private fun investimentos() {
            val lista = dados.investimentos
            if (lista.isEmpty()) return
            val total = c.reais(null, lista.sumOf { it.valorInvestidoCentavos })
            val tipos = lista.groupBy { it.categoria.take(MAX_NOME) }
                .map { (tipo, l) -> tipo to l.sumOf { it.valorInvestidoCentavos } }
                .sortedByDescending { it.second }.take(MAX_TIPOS)
                .joinToString("; ") { (tipo, valor) -> "$tipo ${c.reais(tipo, valor)}" }
            linhas += "Investimentos: $total ($tipos)"
        }

        private fun atipicos() {
            val desde = mes.minusMonths(MESES_DOS_ATIPICOS - 1)
            val recentes = dados.atipicos.mapNotNull { a ->
                val t = base.transacao(a.transacaoId) ?: return@mapNotNull null
                Triple(a, t, t.dataCompra ?: t.data)
            }.filter { YearMonth.from(it.third) >= desde }.sortedByDescending { it.third }.take(MAX_CURTO)
            if (recentes.isEmpty()) return
            linhas += "Fora do padrão: " + recentes.joinToString("; ") { (a, t, quando) ->
                val nome = (t.descricao?.trim()?.takeIf { it.isNotEmpty() } ?: base.nome(t.categoriaId)).take(MAX_NOME)
                val costume = a.valorReferenciaCentavos?.let { " (costume ${c.reais(nome, it)})" }.orEmpty()
                "${c.dia(nome, quando)} $nome ${c.reais(nome, a.valorCentavos)}$costume"
            }
        }

        /** Os pendentes mais próximos de hoje, atrasados ou não, em ordem de data. */
        private fun afazeres() {
            val perto = dados.afazeres.filter { !it.concluido }
                .sortedBy { abs(ChronoUnit.DAYS.between(dados.hoje, it.data)) }.take(MAX_CURTO).sortedBy { it.data }
            if (perto.isEmpty()) return
            linhas += "Afazeres: " + perto.joinToString("; ") { a ->
                val titulo = a.titulo.take(MAX_NOME)
                val atrasado = if (a.data < dados.hoje) " (atrasado)" else ""
                "${c.dia(titulo, a.data)} $titulo$atrasado"
            }
        }

        private fun recomendacoes() {
            if (dados.recomendacoes.isEmpty()) return
            linhas += "Para economizar: " + dados.recomendacoes.take(MAX_CURTO).joinToString("; ") { r ->
                c.itens += RespondedorDePerguntas.numerosDoTexto(r.titulo)
                val economia = if (r.economiaMensalCentavos <= 0) "" else " (${c.reais(null, r.economiaMensalCentavos)} por mês)"
                r.titulo.trim().trimEnd('.') + economia
            }
        }

        /** "outubro", "agosto a outubro" ou, com buraco no meio, "agosto e outubro". */
        private fun meses(lista: List<YearMonth>): String = when {
            lista.size == 1 -> c.mes(lista.single())
            lista.first().plusMonths(lista.size - 1L) == lista.last() -> "${c.mes(lista.first())} a ${c.mes(lista.last())}"
            else -> lista.joinToString(" e ") { c.mes(it) }
        }
    }
}
