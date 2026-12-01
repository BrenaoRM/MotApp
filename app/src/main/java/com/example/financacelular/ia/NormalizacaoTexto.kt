package com.example.financacelular.ia

import java.text.Normalizer

object NormalizacaoTexto {
    /** NFKD e descarta o que não é ASCII. */
    internal fun semAcento(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFKD).filter { it.code < 128 }
}
