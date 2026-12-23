package com.example.financacelular.dominio.regras

import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

private const val MINUTOS_DIA = 1440L

/**
 * Horário de um evento, sem a data. Com [diasAteFim] zero (evento novo ou de até 24 h), um [fim] que não vem depois
 * do [inicio] cai no dia seguinte. Evento mais longo guarda em [diasAteFim] quantos dias depois do início ele termina.
 */
internal data class HorarioDoEvento(val inicio: LocalTime, val fim: LocalTime, val diasAteFim: Long = 0) {

    /** Zero só quando [fim] é igual ao [inicio] num evento de até 24 h (a tela não deixa salvar assim). */
    val duracaoMin: Long
        get() {
            val minutos = Duration.between(inicio, fim).toMinutes()
            return if (diasAteFim > 0) diasAteFim * MINUTOS_DIA + minutos else Math.floorMod(minutos, MINUTOS_DIA)
        }

    /** Novo início: o fim acompanha, com a mesma duração (1 h se ela era zero). */
    fun comInicio(novo: LocalTime): HorarioDoEvento {
        val duracao = if (duracaoMin == 0L) 60L else duracaoMin
        val dias = if (diasAteFim > 0) (novo.hour * 60 + novo.minute + duracao) / MINUTOS_DIA else 0L
        return HorarioDoEvento(novo, novo.plusMinutes(duracao), dias)
    }

    /** Novo término, no mesmo dia em que o evento já terminava. */
    fun comFim(novo: LocalTime): HorarioDoEvento = copy(fim = novo)

    /** Duração escolhida num atalho (menos de um dia). */
    fun comDuracao(minutos: Long): HorarioDoEvento = HorarioDoEvento(inicio, inicio.plusMinutes(minutos))

    /** Quando termina o evento que começa em [data]. */
    fun fimEm(data: LocalDate): LocalDateTime {
        if (diasAteFim > 0) return data.plusDays(diasAteFim).atTime(fim)
        val fimNoDia = data.atTime(fim)
        return if (fimNoDia.isAfter(data.atTime(inicio))) fimNoDia else fimNoDia.plusDays(1)
    }

    companion object {
        fun entre(inicio: LocalDateTime, fim: LocalDateTime): HorarioDoEvento {
            val maisDeUmDia = Duration.between(inicio, fim).toMinutes() > MINUTOS_DIA
            val dias = if (maisDeUmDia) ChronoUnit.DAYS.between(inicio.toLocalDate(), fim.toLocalDate()) else 0L
            return HorarioDoEvento(inicio.toLocalTime(), fim.toLocalTime(), dias)
        }
    }
}
