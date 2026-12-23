package com.example.financacelular.telas.lancamento

import org.junit.Assert.assertEquals
import org.junit.Test

class BotaoSalvarLancamentoTest {
    @Test
    fun oBotaoDizOValorQueVaiGravar() {
        assertEquals("Salvar R$ 1.234,56", textoDoBotaoSalvar("1234,56", recorrente = false))
        assertEquals("Salvar R$ 1.234,56", textoDoBotaoSalvar("1.234,56", recorrente = false))
        assertEquals("Salvar recorrência de R$ 39,90", textoDoBotaoSalvar("39,90", recorrente = true))
    }

    @Test
    fun semValorOBotaoNaoMostraZero() {
        assertEquals("Salvar", textoDoBotaoSalvar("", recorrente = false))
        assertEquals("Salvar", textoDoBotaoSalvar("0,00", recorrente = false))
        assertEquals("Salvar recorrência", textoDoBotaoSalvar("", recorrente = true))
    }
}
