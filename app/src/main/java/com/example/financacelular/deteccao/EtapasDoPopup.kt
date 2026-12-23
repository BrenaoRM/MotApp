package com.example.financacelular.deteccao

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Etapas do popup, na ordem. [CARTAO] só existe no crédito com mais de um cartão. */
internal enum class EtapaDoPopup { VALOR, DESCRICAO, CATEGORIA, CARTAO, CONFIRMAR, SALVO }

/** Em que etapa o popup está e para onde ele vai ao confirmar, voltar ou editar pelo resumo. */
internal class EtapasDoPopup {
    var atual by mutableStateOf(EtapaDoPopup.VALOR)
        private set
    var corrigindoValor by mutableStateOf(false)
        private set
    var verTodas by mutableStateOf(false)
        private set
    var erro by mutableStateOf<String?>(null)

    /** Quem chega a uma etapa pelo resumo (Editar) volta direto ao resumo ao confirmar. */
    private var voltarAoResumo = false

    val podeVoltar: Boolean get() = atual in EtapaDoPopup.DESCRICAO..EtapaDoPopup.CONFIRMAR

    /** Só com um campo de texto na tela a janela pede o foco e o teclado. */
    val precisaDoTeclado: Boolean get() = corrigindoValor || atual == EtapaDoPopup.DESCRICAO

    fun total(temEtapaCartao: Boolean): Int = if (temEtapaCartao) 5 else 4

    fun posicao(temEtapaCartao: Boolean): Int =
        (if (!temEtapaCartao && atual >= EtapaDoPopup.CONFIRMAR) atual.ordinal - 1 else atual.ordinal)
            .coerceAtMost(total(temEtapaCartao) - 1)

    fun corrigirValor() {
        corrigindoValor = true
    }

    fun pararDeCorrigir() {
        corrigindoValor = false
    }

    fun confirmarValor(valor: String, temEtapaCartao: Boolean) {
        if (valor.isBlank()) {
            erro = "Informe o valor."
            return
        }
        erro = null
        corrigindoValor = false
        avancar(EtapaDoPopup.VALOR, temEtapaCartao)
    }

    fun mostrarTodas() {
        verTodas = true
    }

    /**
     * Confirma a etapa [de]. A etapa que sai ainda recebe toques enquanto some: o segundo toque de um toque duplo não
     * pode pular a próxima (nem ir do resumo ao "Salvo" sem ter salvado).
     */
    fun avancar(de: EtapaDoPopup, temEtapaCartao: Boolean) {
        if (de != atual) return
        atual = when {
            voltarAoResumo -> EtapaDoPopup.CONFIRMAR
            atual == EtapaDoPopup.CATEGORIA && !temEtapaCartao -> EtapaDoPopup.CONFIRMAR
            else -> EtapaDoPopup.entries[atual.ordinal + 1]
        }
        voltarAoResumo = false
    }

    /** Ignora o segundo toque de um toque duplo que já chegou à primeira etapa. */
    fun voltar(temEtapaCartao: Boolean) {
        if (!podeVoltar) return
        erro = null
        verTodas = false
        voltarAoResumo = false
        atual = if (atual == EtapaDoPopup.CONFIRMAR && !temEtapaCartao) EtapaDoPopup.CATEGORIA
        else EtapaDoPopup.entries[atual.ordinal - 1]
    }

    fun editar(etapa: EtapaDoPopup) {
        voltarAoResumo = true
        atual = etapa
    }

    fun salvo() {
        atual = EtapaDoPopup.SALVO
    }
}
