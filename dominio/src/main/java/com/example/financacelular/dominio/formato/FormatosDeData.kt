package com.example.financacelular.dominio.formato

import java.time.format.DateTimeFormatter

// DateTimeFormatter é imutável e thread-safe, então pode ser compartilhado.
val FORMATO_ANO_MES: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM")
val FORMATO_DATA: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")
val FORMATO_DIA_MES: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM")
val FORMATO_DATA_CURTA: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yy")
