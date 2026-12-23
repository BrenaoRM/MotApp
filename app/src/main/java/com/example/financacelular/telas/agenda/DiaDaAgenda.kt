package com.example.financacelular.telas.agenda

import com.example.financacelular.data.agenda.CalendarService
import com.example.financacelular.dominio.formato.somaEmReais
import com.example.financacelular.dominio.modelo.AfazerEntity
import com.example.financacelular.dominio.modelo.EventoGoogleAgenda
import com.example.financacelular.dominio.modelo.TipoTransacao
import java.time.LocalDate
import java.time.YearMonth

/** Ao trocar o mês, o dia escolhido acompanha: hoje, se estiver nele; senão o dia 1. */
internal fun diaAoTrocarDeMes(selecionado: LocalDate, mes: YearMonth, hoje: LocalDate): LocalDate = when (mes) {
    YearMonth.from(selecionado) -> selecionado
    YearMonth.from(hoje) -> hoje
    else -> mes.atDay(1)
}

/** Evento criado pelo app já aparece como afazer: esconde a cópia vinda do Google Agenda. */
internal fun eventosSemCopiaDeAfazer(eventos: List<EventoGoogleAgenda>, afazeresDoDia: List<AfazerEntity>): List<EventoGoogleAgenda> =
    eventos.filterNot { evento ->
        evento.descricao == CalendarService.DESCRICAO_EVENTO_APP && afazeresDoDia.any { it.titulo == evento.titulo }
    }

/** Soma do dia para o [tipo]. Pagamento de fatura e fatura em aberto ficam fora: o valor já está nas compras do cartão. */
internal fun List<ItemCalendario>.totalDoDia(tipo: TipoTransacao): Double =
    filter { it.contaNosTotais && it.transacao.tipo == tipo }.somaEmReais { it.transacao.valorCentavos }

/** Os pontinhos de um dia da grade e o que o leitor de tela diz dele. */
internal data class MarcasDoDia(
    val temDespesa: Boolean,
    val temGanho: Boolean,
    val temFaturaAberta: Boolean,
    val temAgenda: Boolean,
    private val lancamentos: Int,
    private val afazeres: Int
) {
    /** "2 lançamentos", "1 afazer", "com eventos"; nulo se o dia não tem nada na aba. */
    fun quantidade(abaFinanceiro: Boolean): String? = when {
        abaFinanceiro -> if (lancamentos == 0) null else if (lancamentos == 1) "1 lançamento" else "$lancamentos lançamentos"
        afazeres > 0 -> if (afazeres == 1) "1 afazer" else "$afazeres afazeres"
        temAgenda -> "com eventos"
        else -> null
    }
}

/** [afazeresPendentes] = quantos afazeres não concluídos o dia tem; [temEvento] = há evento no Google Agenda. */
internal fun marcasDoDia(itens: List<ItemCalendario>, afazeresPendentes: Int, temEvento: Boolean) = MarcasDoDia(
    temDespesa = itens.any { it.contaNosTotais && it.transacao.tipo == TipoTransacao.DESPESA },
    temGanho = itens.any { it.contaNosTotais && it.transacao.tipo == TipoTransacao.RECEITA },
    temFaturaAberta = itens.any { it.ehFaturaNaoPaga },
    temAgenda = afazeresPendentes > 0 || temEvento,
    lancamentos = itens.size,
    afazeres = afazeresPendentes
)
