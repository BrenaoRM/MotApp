package com.example.financacelular.dominio.formato

/** O número do campo de dinheiro ("1234,56"; o campo também aceita ponto); vazio ou inválido vale 0. */
fun valorDoTexto(texto: String): Double = texto.replace(",", ".").toDoubleOrNull() ?: 0.0
