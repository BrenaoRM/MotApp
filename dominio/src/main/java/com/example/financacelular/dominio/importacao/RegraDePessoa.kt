package com.example.financacelular.dominio.importacao

import java.text.Normalizer
import java.util.Locale

/** Porte de `csv_classifier/person_transfer.py`. */
object RegraDePessoa {
    private const val MASCARA = "[\\d•*]"
    private val CPF = ClassesPython.regex("(?<![\\d•*])$MASCARA{3}\\.$MASCARA{3}\\.$MASCARA{3}-$MASCARA{2}(?![\\d•*])")
    private val CNPJ = ClassesPython.regex("$MASCARA{2}\\.$MASCARA{3}\\.$MASCARA{3}/$MASCARA{4}-$MASCARA{2}")
    private val SUFIXO_ENVIADA = ClassesPython.regex("\\(\\s*transferencia enviada\\s*\\)\\s*$", true)
    private val PREFIXOS_SAIDA = listOf("transferencia enviada", "pix enviado")
    private val EMPRESA = ClassesPython.regex("(?<!\\w)(?:LTDA|ME|EIRELI|MEI|S\\.A|S/A|EPP)(?!\\w)")

    internal val padroes get() = listOf(CPF, CNPJ, SUFIXO_ENVIADA, EMPRESA)

    private val MARCAS = Regex("\\p{Mn}")

    private fun semAcentos(t: String) = Normalizer.normalize(t, Normalizer.Form.NFD).replace(MARCAS, "")

    fun ehPessoa(descricao: String?): Boolean {
        if (descricao.isNullOrEmpty()) return false
        val texto = descricao.trim()
        val prefixo = semAcentos(texto.split(" - ")[0]).lowercase(Locale.ROOT).trim()
        if (PREFIXOS_SAIDA.none { prefixo.startsWith(it) }) return false
        if (CNPJ.containsMatchIn(texto)) return false
        val temCpf = CPF.containsMatchIn(texto)
        val terminaEnviada = SUFIXO_ENVIADA.containsMatchIn(semAcentos(texto))
        if (!(temCpf || terminaEnviada)) return false
        val nome = NormalizadorDeDescricao.estabelecimento(texto)
        if (nome.isNullOrEmpty()) return false
        return !EMPRESA.containsMatchIn(nome.uppercase(Locale.ROOT))
    }
}
