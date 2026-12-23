package com.example.financacelular.data.agenda

import android.content.Context
import com.example.financacelular.data.preferencias.ContaDrive
import com.example.financacelular.dominio.modelo.EventoGoogleAgenda
import com.example.financacelular.dominio.modelo.ResultadoCalendario
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth

/** Os eventos do Google Agenda guardados no celular. As chamadas bloqueiam: use fora da thread principal. */
interface AgendaGoogle {
    fun eventosDoDia(data: LocalDate): List<EventoGoogleAgenda>
    fun diasComEventos(mes: YearMonth): Set<LocalDate>
    fun adicionar(titulo: String, data: LocalDate, hora: LocalTime, diaInteiro: Boolean, horaFim: LocalTime?): ResultadoCalendario
    fun atualizar(
        evento: EventoGoogleAgenda, titulo: String, descricao: String?, data: LocalDate, hora: LocalTime, diaInteiro: Boolean, fim: LocalDateTime?
    ): ResultadoCalendario
    fun excluir(evento: EventoGoogleAgenda): ResultadoCalendario
}

/** Só lê e grava os calendários da conta conectada no app (a mesma do backup no Drive); sem conta, nada é lido. */
class AgendaDoCelular(private val context: Context) : AgendaGoogle {
    private fun conta(): String? = ContaDrive.email(context).takeIf { it.isNotBlank() }

    override fun eventosDoDia(data: LocalDate) = CalendarService.buscarEventosDoDia(context, data, conta())

    override fun diasComEventos(mes: YearMonth) = CalendarService.buscarDiasComEventos(context, mes, conta())

    override fun adicionar(titulo: String, data: LocalDate, hora: LocalTime, diaInteiro: Boolean, horaFim: LocalTime?) =
        CalendarService.adicionarEvento(
            context = context,
            titulo = titulo,
            descricao = CalendarService.DESCRICAO_EVENTO_APP,
            data = data,
            contaEmail = conta(),
            hora = hora,
            diaInteiro = diaInteiro,
            horaFim = horaFim
        )

    override fun atualizar(
        evento: EventoGoogleAgenda, titulo: String, descricao: String?, data: LocalDate, hora: LocalTime, diaInteiro: Boolean, fim: LocalDateTime?
    ) = CalendarService.atualizarEvento(context, evento, titulo, descricao, data, hora, diaInteiro, fim)

    override fun excluir(evento: EventoGoogleAgenda) = CalendarService.excluirEvento(context, evento)
}
