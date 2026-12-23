package com.example.financacelular.telas.cartao

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Quanto a pessoa precisa se preocupar com a fatura; a tela dá uma cor e um ícone a cada caso. */
internal enum class UrgenciaDaFatura { PAGA, VENCIDA, PERTO, LONGE }

internal data class SituacaoDaFatura(val urgencia: UrgenciaDaFatura, val texto: String)

/** O vencimento é o estado da fatura: vencida desde o próprio dia, perto com 3 dias ou menos. */
internal fun situacaoDaFatura(paga: Boolean, vencimento: LocalDate, hoje: LocalDate): SituacaoDaFatura {
    val dias = ChronoUnit.DAYS.between(hoje, vencimento).toInt()
    val dia = vencimento.dayOfMonth
    return when {
        paga -> SituacaoDaFatura(UrgenciaDaFatura.PAGA, "Fatura paga")
        dias == -1 -> SituacaoDaFatura(UrgenciaDaFatura.VENCIDA, "Venceu ontem, dia $dia")
        dias < 0 -> SituacaoDaFatura(UrgenciaDaFatura.VENCIDA, "Venceu dia $dia, há ${-dias} dias")
        dias == 0 -> SituacaoDaFatura(UrgenciaDaFatura.VENCIDA, "Vence hoje, dia $dia")
        dias == 1 -> SituacaoDaFatura(UrgenciaDaFatura.PERTO, "Vence amanhã, dia $dia")
        dias <= 3 -> SituacaoDaFatura(UrgenciaDaFatura.PERTO, "Vence dia $dia, em $dias dias")
        else -> SituacaoDaFatura(UrgenciaDaFatura.LONGE, "Vence dia $dia, em $dias dias")
    }
}
