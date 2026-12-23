package com.example.financacelular.dominio.regras

import com.example.financacelular.dominio.modelo.InvestimentoEntity

internal sealed class AcaoResgate {
    data class Apagar(val aporte: InvestimentoEntity) : AcaoResgate()
    data class Atualizar(val aporte: InvestimentoEntity, val novoValor: Double) : AcaoResgate()
}

/** Valor em centavos inteiros, para evitar erro de ponto flutuante (0,1 + 0,7 != 0,8). */
internal fun emCentavos(valor: Double): Long = Math.round(valor * 100)

/** Consome o resgate dos aportes do mais recente para o mais antigo, trabalhando em centavos. */
internal fun planejarResgate(aportes: List<InvestimentoEntity>, valorResgate: Double): List<AcaoResgate> {
    var restante = emCentavos(valorResgate)
    val acoes = mutableListOf<AcaoResgate>()
    for (aporte in aportes.sortedByDescending { it.data }) {
        if (restante <= 0L) break
        val centavosAporte = emCentavos(aporte.valorInvestido)
        if (restante >= centavosAporte) {
            restante -= centavosAporte
            acoes += AcaoResgate.Apagar(aporte)
        } else {
            acoes += AcaoResgate.Atualizar(aporte, (centavosAporte - restante) / 100.0)
            restante = 0L
        }
    }
    return acoes
}
