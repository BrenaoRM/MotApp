package com.example.financacelular.telas.agenda

import com.example.financacelular.dominio.modelo.EventoGoogleAgenda
import com.example.financacelular.dominio.modelo.ResultadoCalendario

/** Texto do aviso após salvar um afazer; `second` = erro. */
internal fun avisoAfazerSalvo(resultado: ResultadoCalendario?): Pair<String, Boolean> = when (resultado) {
    null -> "Afazer salvo" to false
    ResultadoCalendario.SUCESSO -> "Salvo no Google Agenda" to false
    ResultadoCalendario.SEM_PERMISSAO -> "Salvo só no app: sem acesso à Agenda" to true
    ResultadoCalendario.SEM_CALENDARIO -> "Salvo só no app: conecte sua conta Google" to true
    ResultadoCalendario.ERRO -> "Salvo só no app: falha na Agenda" to true
}

/** Texto do aviso após editar/excluir um evento; `second` = erro. */
internal fun mensagemEdicao(resultado: ResultadoCalendario, sucesso: String): Pair<String, Boolean> = when (resultado) {
    ResultadoCalendario.SUCESSO -> sucesso to false
    ResultadoCalendario.SEM_PERMISSAO -> "Sem acesso à Agenda" to true
    ResultadoCalendario.SEM_CALENDARIO -> "Nenhum calendário conectado" to true
    ResultadoCalendario.ERRO -> "Falha ao alterar na Agenda" to true
}

/** Por que o evento não abre para edição. */
internal fun avisoSoLeitura(evento: EventoGoogleAgenda): String =
    if (evento.recorrente) "Edite pelo app Google Agenda" else "Calendário só de leitura"
