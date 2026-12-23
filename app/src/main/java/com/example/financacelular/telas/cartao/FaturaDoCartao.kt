package com.example.financacelular.telas.cartao

import com.example.financacelular.dominio.formato.LocalePtBr
import com.example.financacelular.dominio.formato.somaEmReais
import com.example.financacelular.dominio.modelo.Transacao
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

/** Uma fatura inteira: lançamentos, total e situação são sempre do mesmo [cartaoId] e do mesmo [mes]. */
data class FaturaDoCartao(
    /** null enquanto nenhum cartão foi escolhido. */
    val cartaoId: Long?,
    val mes: YearMonth,
    val lancamentos: List<Transacao>,
    val paga: Boolean
) {
    val total: Double get() = lancamentos.somaEmReais { it.valorCentavos }
}

internal data class LancamentosDoDia(val dia: LocalDate, val lancamentos: List<Transacao>) {
    val total: Double get() = lancamentos.somaEmReais { it.valorCentavos }
}

/** Agrupa por dia sem reordenar: os dias aparecem na ordem do primeiro lançamento de cada um. */
internal fun lancamentosPorDia(lancamentos: List<Transacao>): List<LancamentosDoDia> =
    lancamentos.groupBy { it.data }.map { (dia, doDia) -> LancamentosDoDia(dia, doDia) }

private val FORMATO_DO_DIA = DateTimeFormatter.ofPattern("EEE, dd 'de' MMM", LocalePtBr)

/** "Sáb, 04 de out". */
internal fun tituloDoDia(dia: LocalDate): String =
    dia.format(FORMATO_DO_DIA).replace(".", "").replaceFirstChar { it.uppercase() }
