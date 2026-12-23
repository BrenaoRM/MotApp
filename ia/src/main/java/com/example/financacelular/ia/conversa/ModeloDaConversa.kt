package com.example.financacelular.ia.conversa

import com.example.financacelular.ia.calculos.DadosDaConversa

/** O modelo de linguagem como quem conversa o vê. O de verdade é o [MotorDaConversa]. */
interface ModeloDaConversa {
    /** Há modelo no aparelho em condições de responder? Não abre o motor. */
    suspend fun temModelo(): Boolean

    /**
     * Carrega o modelo ao abrir o chat, para a primeira pergunta não esperar por isso; no contrato 5, também processa o
     * começo da conversa com os [dados] (null = não precisa). Sem modelo pronto não faz nada.
     */
    suspend fun preparar(dados: suspend () -> DadosDaConversa?)

    /** A conversa do contrato 5; null = sem modelo dele pronto. */
    suspend fun assistenteConversa(): AssistenteConversa?

    /** O pipeline do contrato 4; null = sem modelo pronto, o motor não abriu ou o modelo é do contrato 5. */
    suspend fun assistenteLlm(): AssistenteLlm?

    /** Definitivo; não espera, pode ser chamado na thread principal. */
    fun encerrar()
}
