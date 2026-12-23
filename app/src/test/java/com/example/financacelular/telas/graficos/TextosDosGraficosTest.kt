package com.example.financacelular.telas.graficos

import com.example.financacelular.dominio.formato.LocalePtBr
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.text.NumberFormat

class TextosDosGraficosTest {
    private val formato = NumberFormat.getCurrencyInstance(LocalePtBr)

    /** O formato de moeda usa espaço que não quebra depois do "R$". */
    private fun variacao(saldo: Double, antes: Double, referencia: String) =
        textoDaVariacao(saldo, antes, referencia, formato).replace('\u00A0', ' ')

    @Test
    fun variacaoEmPercentualSobreOSaldoDeAntes() {
        assertEquals("50% a mais que set", variacao(150.0, 100.0, "set"))
        assertEquals("25% a menos que o período anterior", variacao(75.0, 100.0, "anterior"))
    }

    @Test
    fun saldoAnteriorNegativoNaoInverteOSentido() {
        assertEquals("150% a mais que set", variacao(50.0, -100.0, "set"))
        assertEquals("100% a menos que set", variacao(-200.0, -100.0, "set"))
    }

    @Test
    fun semBaseMostraOValorEIgualNaoMostraPercentual() {
        assertEquals("R$ 30,00 a menos que S1", variacao(-30.0, 0.0, "S1"))
        assertEquals("Igual a o período anterior", variacao(0.0, 0.0, "anterior"))
    }

    @Test
    fun aporteNovoDepoisDeUmMesVazioNaoTemPercentual() {
        assertNull(variacaoDoInvestido(100.0, 0.0))
        assertEquals(-100, variacaoDoInvestido(0.0, 100.0))
        assertEquals(33, variacaoDoInvestido(133.3, 100.0))
    }
}
