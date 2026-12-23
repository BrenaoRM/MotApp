package com.example.financacelular.dominio.deteccao

import java.text.Normalizer

/** Id do cartão cujo nome bate com o do banco que avisou ("Inter Black" ↔ "Inter"), sem ligar para maiúsculas e acentos. */
fun cartaoDoBanco(cartoes: List<Pair<Long, String>>, nomeBanco: String): Long? {
    val banco = semAcentoMinusculo(nomeBanco.trim())
    if (banco.isEmpty()) return null
    return cartoes.firstOrNull { (_, nome) ->
        val cartao = semAcentoMinusculo(nome.trim())
        cartao.isNotEmpty() && (cartao.contains(banco) || banco.contains(cartao))
    }?.first
}

private fun semAcentoMinusculo(texto: String): String =
    Normalizer.normalize(texto, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase()
