package com.example.financacelular.telas.agenda

import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

internal fun dataHoraDeMillis(millis: Long): LocalDateTime =
    Instant.ofEpochMilli(millis)
        .atZone(ZoneId.systemDefault())
        .toLocalDateTime()
        .withSecond(0)
        .withNano(0)

internal fun horaDeMillis(millis: Long): LocalTime = dataHoraDeMillis(millis).toLocalTime()
