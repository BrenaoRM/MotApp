package com.example.financacelular.dominio.modelo

import java.time.LocalDate

data class EventoGoogleAgenda(
    val id: Long,
    val titulo: String,
    val descricao: String?,
    /** Data real de início do evento (e não apenas o dia que está sendo exibido). */
    val dataInicio: LocalDate,
    val horaInicioMillis: Long,
    val horaFimMillis: Long,
    val diaInteiro: Boolean = false,
    /** Eventos que se repetem: editar/excluir mexeria na série inteira, então ficam só para leitura. */
    val recorrente: Boolean = false,
    /** Calendários em que o app não pode gravar (feriados, aniversários, agendas de terceiros...). */
    val somenteLeitura: Boolean = false
) {
    val editavel: Boolean get() = !recorrente && !somenteLeitura
}

enum class ResultadoCalendario {
    SUCESSO,
    SEM_PERMISSAO,
    SEM_CALENDARIO,
    ERRO
}
