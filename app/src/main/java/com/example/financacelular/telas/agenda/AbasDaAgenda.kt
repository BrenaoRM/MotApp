package com.example.financacelular.telas.agenda

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import com.example.financacelular.data.agenda.CalendarService
import com.example.financacelular.design.componentes.EstadoVazio
import com.example.financacelular.design.componentes.GrupoDeLista
import com.example.financacelular.design.componentes.LinhaDeLista
import com.example.financacelular.design.componentes.iconeParaCategoria
import com.example.financacelular.design.tema.AmareloAgenda
import com.example.financacelular.design.tema.Coral
import com.example.financacelular.design.tema.Verde
import com.example.financacelular.design.tema.cores
import com.example.financacelular.dominio.modelo.AfazerEntity
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.EventoGoogleAgenda
import com.example.financacelular.dominio.modelo.TipoTransacao
import java.text.NumberFormat

/** Aba "Financeiro": os lançamentos do dia ([carregado] = o banco já respondeu). */
internal fun LazyListScope.abaFinanceiro(
    carregado: Boolean,
    transacoesDoDia: List<ItemCalendario>,
    categorias: List<Categoria>,
    formatoMoeda: NumberFormat
) {
    if (carregado && transacoesDoDia.isEmpty()) {
        item {
            EstadoVazio(
                icone = Icons.AutoMirrored.Outlined.TrendingUp,
                mensagem = "Nenhum lançamento financeiro neste dia."
            )
        }
    }
    if (transacoesDoDia.isNotEmpty()) {
        item {
            GrupoDeLista(transacoesDoDia) { item ->
                LinhaDoLancamento(item, categorias.find { it.id == item.transacao.categoriaId }, formatoMoeda)
            }
        }
    }
}

@Composable
private fun LinhaDoLancamento(itemCalendario: ItemCalendario, categoria: Categoria?, formatoMoeda: NumberFormat) {
    val t = itemCalendario.transacao
    val nomeCategoria = itemCalendario.categoriaNome ?: categoria?.nome
    val cor = when {
        itemCalendario.ehFaturaNaoPaga -> AmareloAgenda
        itemCalendario.ehPagamentoFatura -> MaterialTheme.colorScheme.onSurfaceVariant
        t.tipo == TipoTransacao.DESPESA -> Coral
        else -> Verde
    }
    val corValor = when {
        itemCalendario.ehFaturaNaoPaga -> MaterialTheme.cores.alerta
        itemCalendario.ehPagamentoFatura -> MaterialTheme.colorScheme.onSurfaceVariant
        t.tipo == TipoTransacao.DESPESA -> MaterialTheme.cores.textoGasto
        else -> MaterialTheme.cores.textoGanho
    }
    val prefixoValor = when {
        itemCalendario.ehFaturaNaoPaga || itemCalendario.ehPagamentoFatura -> ""
        t.tipo == TipoTransacao.DESPESA -> "- "
        else -> "+ "
    }
    LinhaDeLista(
        icone = iconeParaCategoria(nomeCategoria ?: "", categoria?.icone),
        cor = cor,
        titulo = itemCalendario.titulo,
        subtitulo = itemCalendario.subtitulo ?: nomeCategoria ?: "Sem categoria",
        valor = prefixoValor + formatoMoeda.format(t.valor),
        corValor = corValor
    )
}

/** Aba "Agenda": eventos do Google Agenda e, depois, os afazeres do dia ([carregado] = o banco já respondeu). */
internal fun LazyListScope.abaAgenda(
    carregado: Boolean,
    eventos: List<EventoGoogleAgenda>,
    afazeresDoDia: List<AfazerEntity>,
    aoAbrirEvento: (EventoGoogleAgenda) -> Unit,
    aoAbrirAfazer: (AfazerEntity) -> Unit,
    aoAlternarConcluido: (AfazerEntity) -> Unit
) {
    if (carregado && afazeresDoDia.isEmpty() && eventos.isEmpty()) {
        item {
            EstadoVazio(
                icone = Icons.Outlined.EventAvailable,
                mensagem = "Nenhum afazer ou evento cadastrado para este dia."
            )
        }
    }

    items(eventos) { evento ->
        CartaoAgenda(
            titulo = evento.titulo,
            horario = textoHorarioEvento(evento) + if (evento.editavel) "" else " · Somente leitura",
            descricao = evento.descricao?.takeIf { it != CalendarService.DESCRICAO_EVENTO_APP },
            onClick = { aoAbrirEvento(evento) }
        )
    }

    items(afazeresDoDia) { afazer ->
        CartaoAgenda(
            titulo = afazer.titulo,
            horario = "Afazer",
            descricao = null,
            concluido = afazer.concluido,
            onClick = { aoAbrirAfazer(afazer) },
            onClickIcone = { aoAlternarConcluido(afazer) }
        )
    }
}
