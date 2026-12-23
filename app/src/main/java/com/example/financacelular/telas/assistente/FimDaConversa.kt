package com.example.financacelular.telas.assistente

import com.example.financacelular.ia.conversa.Andamento
import com.example.financacelular.ia.conversa.Mensagem

/** O que vem depois das mensagens: o sinal de que a resposta está a caminho ou, terminada, as opções para tocar. */
internal class FimDaConversa(conversa: List<Mensagem>, pensando: Boolean, andamento: Andamento?, opcoes: List<String>) {
    private val esperando = pensando && conversa.lastOrNull()?.deUsuario == true

    /** A consulta que o app está fazendo; nulo = nenhuma. */
    val consultando: String? = andamento?.consultando

    /** A frase que está sendo escrita. */
    val parcial: String = andamento?.parcial.orEmpty()

    /** Entre a pergunta e o primeiro sinal da resposta aparece o "pensando…". */
    val aPensar = esperando && consultando == null && parcial.isEmpty()

    /** A frase em andamento entra no balão da resposta; antes da primeira frase, num balão próprio. */
    val parcialSolta = parcial.isNotEmpty() && esperando

    val opcoes: List<String> = if (pensando) emptyList() else opcoes

    /** Quantos itens a lista da conversa tem, contando as mensagens. */
    val itensDaLista = conversa.size +
        listOf(aPensar, consultando != null, parcialSolta, this.opcoes.isNotEmpty()).count { it }
}
