package com.example.financacelular.telas.recorrentes

import com.example.financacelular.dominio.formato.centavosEmReais
import com.example.financacelular.dominio.formato.somaEmReais
import com.example.financacelular.dominio.modelo.CartaoEntity
import com.example.financacelular.dominio.modelo.DespesaRecorrente
import com.example.financacelular.dominio.modelo.FormaPagamento
import com.example.financacelular.dominio.modelo.TipoTransacao
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Como a recorrente é paga: "Débito" ou o nome do cartão; null para ganho. Assinatura antiga, sem cartão gravado, mostra
 * o primeiro cartão.
 */
internal fun ondeECobrada(recorrente: DespesaRecorrente, cartoes: List<CartaoEntity>): String? = when {
    recorrente.tipo == TipoTransacao.RECEITA -> null
    recorrente.formaPagamento == FormaPagamento.DEBITO -> "Débito"
    else -> (cartoes.find { it.id == recorrente.cartaoId } ?: cartoes.firstOrNull())?.nome
}

/** "2 anos", "1 mês", "5 dias" ou "hoje": só a maior unidade inteira. */
internal fun tempoAtivo(inicio: LocalDate, hoje: LocalDate): String {
    val dias = ChronoUnit.DAYS.between(inicio, hoje)
    val meses = ChronoUnit.MONTHS.between(inicio, hoje)
    val anos = ChronoUnit.YEARS.between(inicio, hoje)
    return when {
        anos > 0 -> if (anos == 1L) "1 ano" else "$anos anos"
        meses > 0 -> if (meses == 1L) "1 mês" else "$meses meses"
        dias > 0 -> if (dias == 1L) "1 dia" else "$dias dias"
        else -> "hoje"
    }
}

/** Uma cobrança por mês desde o início, contando a primeira. */
internal fun totalEstimado(recorrente: DespesaRecorrente, hoje: LocalDate): Double {
    val mesesCobrados = maxOf(1, ChronoUnit.MONTHS.between(recorrente.dataCriacao, hoje) + 1)
    return centavosEmReais(recorrente.valorCentavos * mesesCobrados)
}

internal fun totalPorMes(recorrentes: List<DespesaRecorrente>, tipo: TipoTransacao): Double =
    recorrentes.filter { it.tipo == tipo }.somaEmReais { it.valorCentavos }
