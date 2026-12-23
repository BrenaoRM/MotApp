package com.example.financacelular.dominio.formato

import java.text.Normalizer

object NormalizacaoTexto {
    /** NFKD e descarta o que não é ASCII. */
    fun semAcento(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFKD).filter { it.code < 128 }
}

/** Para comparar nomes sem ligar para maiúsculas e acentos ("Saúde" = "saude"). */
fun semAcentoMinusculo(texto: String): String =
    Normalizer.normalize(texto, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase()
