package com.example.financacelular.conteiner

import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.time.YearMonth

class MesSelecionadoTest {
    private val mes = MesSelecionado()
    private val dezembro = YearMonth.of(2026, 12)
    private val janeiro = YearMonth.of(2027, 1)

    /** App aberto em dezembro, no mês corrente. */
    @Before fun abrirEmDezembro() {
        mes.aoVoltar(dezembro)
        mes.definir(dezembro)
    }

    @Test fun mesCorrenteAvancaQuandoOMesVira() {
        mes.aoVoltar(janeiro)
        assertEquals(janeiro, mes.mes.value)
        mes.aoVoltar(janeiro.plusMonths(1))
        assertEquals(janeiro.plusMonths(1), mes.mes.value)
    }

    @Test fun mesEscolhidoPelaPessoaFica() {
        mes.anterior()
        mes.aoVoltar(janeiro)
        assertEquals(YearMonth.of(2026, 11), mes.mes.value)
    }

    @Test fun mesmoMesNaoMudaNada() {
        mes.aoVoltar(dezembro)
        assertEquals(dezembro, mes.mes.value)
        mes.seguinte()
        mes.aoVoltar(dezembro)
        assertEquals(janeiro, mes.mes.value)
    }
}
