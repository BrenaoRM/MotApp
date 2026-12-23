package com.example.financacelular.ia.conversa

import com.example.financacelular.ia.calculos.Fato

/** Linha da conversa do Assistente. A conversa fica só em memória: só é gravado o que a pessoa marca com "Não era isso". */
data class Mensagem(
    val deUsuario: Boolean,
    val texto: String,
    val gasto: GastoPedido? = null,
    val registrado: Boolean = false,
    /** Resultados de onde saíram os números da resposta ("De onde veio"). */
    val fontes: List<Fato> = emptyList(),
    /** As funções que a IA chamou para responder. */
    val tentou: List<String> = emptyList(),
    /** A pessoa tocou em "Não era isso". */
    val marcada: Boolean = false,
)
