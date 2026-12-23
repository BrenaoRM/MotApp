package com.example.financacelular.conteiner

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.YearMonth

/** Mês escolhido no cabeçalho, igual em todas as telas (Início, Análise, Agenda, Cartão, Orçamento). */
class MesSelecionado {
    private val _mes = MutableStateFlow(YearMonth.now())
    val mes: StateFlow<YearMonth> = _mes

    /** O mês corrente na última vez em que o app apareceu. */
    private var mesCorrente = _mes.value

    fun definir(mes: YearMonth) {
        _mes.value = mes
    }

    /**
     * Chamado quando o app volta ao primeiro plano: o processo sobrevive à virada do mês. Quem estava no mês
     * corrente segue nele; o mês que a pessoa escolheu fica.
     */
    fun aoVoltar(hoje: YearMonth) {
        if (_mes.value == mesCorrente) _mes.value = hoje
        mesCorrente = hoje
    }

    fun anterior() {
        _mes.value = _mes.value.minusMonths(1)
    }

    fun seguinte() {
        _mes.value = _mes.value.plusMonths(1)
    }
}
