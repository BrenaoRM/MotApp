package com.example.financacelular.dominio.formato

import java.time.LocalDate

fun rotuloDaData(data: LocalDate, hoje: LocalDate): String = when {
    data == hoje -> "hoje"
    data == hoje.minusDays(1) -> "ontem"
    else -> "%02d/%02d".format(data.dayOfMonth, data.monthValue) + if (data.year == hoje.year) "" else "/${data.year}"
}
