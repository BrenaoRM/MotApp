package com.example.financacelular.dominio.formato

import java.text.FieldPosition
import java.text.NumberFormat
import java.text.ParsePosition

/** Arredonda para centavos: somas em Double que dão -0,0000001 viram 0,0 e não aparecem como "-R$ 0,00" em vermelho. */
fun Double.arredondadoACentavos(): Double = (Math.round(this * 100) / 100.0) + 0.0

/** Formata qualquer valor como "R$ ••••••", para esconder dinheiro sem mexer em cada tela. */
object FormatoOculto : NumberFormat() {
    private const val TEXTO = "R$ ••••••"

    override fun format(number: Double, toAppendTo: StringBuffer, pos: FieldPosition): StringBuffer =
        toAppendTo.append(TEXTO)

    override fun format(number: Long, toAppendTo: StringBuffer, pos: FieldPosition): StringBuffer =
        toAppendTo.append(TEXTO)

    override fun parse(source: String, parsePosition: ParsePosition): Number? = null
}
