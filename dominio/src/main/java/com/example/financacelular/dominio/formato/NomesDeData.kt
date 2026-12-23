package com.example.financacelular.dominio.formato

import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

/** Locale único do app para moeda, datas e nomes de mês. */
val LocalePtBr: Locale = Locale.Builder().setLanguage("pt").setRegion("BR").build()

/** "Novembro": o mês por extenso, com a inicial maiúscula. */
fun YearMonth.nomeDoMes(): String =
    month.getDisplayName(TextStyle.FULL, LocalePtBr)
        .replaceFirstChar { it.uppercase() }
