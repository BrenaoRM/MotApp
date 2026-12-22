package com.example.financacelular.ui

import java.time.YearMonth
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class MesGlobalTest {
    private val mesOriginal = MesGlobal.mes.value
    private val dezembro = YearMonth.of(2026, 12)
    private val janeiro = YearMonth.of(2027, 1)

    /** App aberto em dezembro, no mês corrente. */
    @Before fun abrirEmDezembro() {
        MesGlobal.aoVoltar(dezembro)
        MesGlobal.definir(dezembro)
    }

    @After fun desfazer() {
        MesGlobal.aoVoltar(YearMonth.now())
        MesGlobal.definir(mesOriginal)
    }

    @Test fun mesCorrenteAvancaQuandoOMesVira() {
        MesGlobal.aoVoltar(janeiro)
        assertEquals(janeiro, MesGlobal.mes.value)
        MesGlobal.aoVoltar(janeiro.plusMonths(1))
        assertEquals(janeiro.plusMonths(1), MesGlobal.mes.value)
    }

    @Test fun mesEscolhidoPelaPessoaFica() {
        MesGlobal.anterior()
        MesGlobal.aoVoltar(janeiro)
        assertEquals(YearMonth.of(2026, 11), MesGlobal.mes.value)
    }

    @Test fun mesmoMesNaoMudaNada() {
        MesGlobal.aoVoltar(dezembro)
        assertEquals(dezembro, MesGlobal.mes.value)
        MesGlobal.seguinte()
        MesGlobal.aoVoltar(dezembro)
        assertEquals(janeiro, MesGlobal.mes.value)
    }
}
