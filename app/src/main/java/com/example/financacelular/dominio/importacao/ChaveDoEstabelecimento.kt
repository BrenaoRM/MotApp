package com.example.financacelular.dominio.importacao

import java.text.Normalizer

/** Nome do estabelecimento sem acento, caixa e espaços repetidos, para "MERCADO  Zé" casar com "mercado ze". */
fun chaveDoEstabelecimento(nome: String): String =
    Normalizer.normalize(nome, Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "")
        .lowercase()
        .replace(Regex("\\s+"), " ")
        .trim()
