package com.example.financacelular.ia.conversa

import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.ia.calculos.Consulta
import com.example.financacelular.ia.calculos.DadosDaConversa
import com.example.financacelular.ia.calculos.Intervalo
import com.example.financacelular.ia.calculos.RespondedorDePerguntas
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/** Sugestões de continuação tiradas dos dados da pessoa: o que vence logo, o que mais subiu e o assunto em andamento. */
object Sugestoes {
    private const val MAXIMO = 3
    private const val DIAS_ATE_O_VENCIMENTO = 7L

    /** [consulta] = a que acabou de ser respondida, se foi uma consulta; [padrao] completa a lista. */
    fun doContexto(consulta: Consulta?, padrao: List<String>, dados: DadosDaConversa): List<String> {
        val continuacao = consulta?.takeIf { it.categoriaId != null && it.periodo == "atual" }?.let { "E no mês passado?" }
        return (listOfNotNull(continuacao, faturaPerto(dados), categoriaQueSubiu(dados)) + padrao).distinct().take(MAXIMO)
    }

    private fun faturaPerto(dados: DadosDaConversa): String? = dados.cartoes
        .map { it to diasAte(it.diaVencimento, dados) }
        .filter { it.second <= DIAS_ATE_O_VENCIMENTO }
        .minByOrNull { it.second }
        ?.let { "Como está a fatura do ${it.first.nome}?" }

    private fun diasAte(dia: Int, dados: DadosDaConversa): Long {
        fun noMes(m: YearMonth) = m.atDay(dia.coerceIn(1, m.lengthOfMonth()))
        val mes = YearMonth.from(dados.hoje)
        val vencimento = noMes(mes).takeUnless { it.isBefore(dados.hoje) } ?: noMes(mes.plusMonths(1))
        return ChronoUnit.DAYS.between(dados.hoje, vencimento)
    }

    /** A categoria com o maior aumento em relação aos mesmos dias do mês anterior; só vale olhando o mês de hoje. */
    private fun categoriaQueSubiu(dados: DadosDaConversa): String? {
        if (dados.mesAtual != YearMonth.from(dados.hoje)) return null
        val base = RespondedorDePerguntas.Base(dados.transacoes, dados.categorias, dados.hoje)
        fun ate(m: YearMonth): Map<Long, Long> {
            val fim = m.atDay(minOf(dados.hoje.dayOfMonth, m.lengthOfMonth()))
            return base.noIntervalo(TipoTransacao.DESPESA, Intervalo(m.atDay(1), fim, true, ""))
                .groupBy { it.categoriaId }.mapValues { (_, l) -> l.sumOf { it.valorCentavos } }
        }
        val antes = ate(dados.mesAtual.minusMonths(1))
        if (antes.isEmpty()) return null
        val maior = ate(dados.mesAtual).map { (id, valor) -> id to valor - (antes[id] ?: 0L) }
            .filter { it.second > 0 && it.first in base.nomes }
            .maxByOrNull { it.second } ?: return null
        return "Por que gastei mais com ${base.nome(maior.first)}?"
    }
}
