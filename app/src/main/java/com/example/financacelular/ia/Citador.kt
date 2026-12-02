package com.example.financacelular.ia

import com.example.financacelular.ia.llm.ItemDoFato
import com.example.financacelular.ia.llm.TipoValor
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import kotlin.math.abs

/**
 * Escreve valores, datas e meses nos textos do contrato 5 e guarda cada número escrito em [itens], para o
 * [com.example.financacelular.ia.llm.Verificador] aceitar a resposta que o citar.
 */
internal class Citador(private val hoje: LocalDate) {
    val itens = ArrayList<ItemDoFato>()

    /** "R$ 1.200", sempre sem sinal: o texto em volta diz se sobrou ou faltou. */
    fun reais(rotulo: String?, centavos: Long): String {
        val texto = formatarReaisInteiros(abs(centavos))
        itens += ItemDoFato(rotulo, TipoValor.REAIS, texto.removePrefix("R$ "))
        return texto
    }

    fun numero(rotulo: String?, n: Long): String {
        itens += ItemDoFato(rotulo, TipoValor.NUMERO, n.toString())
        return n.toString()
    }

    fun porcento(rotulo: String?, n: Long): String {
        itens += ItemDoFato(rotulo, TipoValor.PORCENTO, n.toString())
        return "$n%"
    }

    /** "05/12" (com o ano, se não for o de hoje), registrando dia e mês com e sem o zero ("dia 5"). */
    fun dia(rotulo: String?, d: LocalDate): String {
        val partes = listOf(d.dayOfMonth, d.monthValue).map { "%02d".format(Locale.ROOT, it) }
        for (p in partes) {
            itens += ItemDoFato(rotulo, TipoValor.NUMERO, p)
            if (p.startsWith("0")) itens += ItemDoFato(rotulo, TipoValor.NUMERO, p.drop(1))
        }
        val ano = if (d.year == hoje.year) "" else "/" + numero(rotulo, d.year.toLong())
        return partes.joinToString("/") + ano
    }

    /** "outubro", ou "outubro de 2025". */
    fun mes(m: YearMonth): String = Perguntas.NOMES_DOS_MESES[m.monthValue - 1] +
        if (m.year == hoje.year) "" else " de " + numero(null, m.year.toLong())
}
