package com.example.financacelular.design.componentes

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.AnnotatedString
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CampoValorTest {
    @get:Rule
    val regra = createComposeRule()

    private var valor by mutableStateOf("")

    private fun campo() = regra.onNode(hasSetTextAction())

    @Test
    fun osDigitosEntramDaDireitaParaAEsquerda() {
        regra.setContent { CampoValor(valor, { valor = it }) }
        val vistos = "250000".map {
            campo().performTextInput(it.toString())
            valor
        }
        assertEquals(listOf("0,02", "0,25", "2,50", "25,00", "250,00", "2500,00"), vistos)
        campo().assertTextEquals("2.500,00")
    }

    @Test
    fun apagarTudoEsvaziaOCampoEZeroNaFrenteNaoConta() {
        valor = "0,05"
        regra.setContent { CampoValor(valor, { valor = it }) }
        campo().assertTextEquals("0,05")

        campo().performTextReplacement("")
        assertEquals("", valor)
        campo().performTextInput("0")
        assertEquals("0,00", valor)
        campo().performTextInput("7")
        assertEquals("0,07", valor)
    }

    /**
     * O que volta para o campo depois de cada tecla é o mesmo texto que o teclado escreveu. Se fosse o valor formatado, o
     * Android reiniciaria o teclado a cada dígito e, digitando rápido, o próximo se perderia (250000 virava 25,00).
     */
    @Test
    fun oTextoDoCampoSaoSoOsDigitos() {
        val desenho = DesenhoDeCentavos.filter(AnnotatedString("250000"))
        assertEquals("2.500,00", desenho.text.text)
        assertEquals("0,05", DesenhoDeCentavos.filter(AnnotatedString("5")).text.text)
        assertEquals("", DesenhoDeCentavos.filter(AnnotatedString("")).text.text)
    }

    @Test
    fun aPosicaoDoCursorAcompanhaODesenhoNosDoisSentidos() {
        for (digitos in listOf("", "5", "50", "505", "123456", "123456789")) {
            val desenho = DesenhoDeCentavos.filter(AnnotatedString(digitos))
            val mapa = desenho.offsetMapping
            assertEquals(desenho.text.length, mapa.originalToTransformed(digitos.length))
            assertEquals(digitos.length, mapa.transformedToOriginal(desenho.text.length))
            for (i in 0..digitos.length) assertEquals("$digitos em $i", i, mapa.transformedToOriginal(mapa.originalToTransformed(i)))
            for (i in 0..desenho.text.length) assert(mapa.transformedToOriginal(i) in 0..digitos.length)
        }
    }
}
