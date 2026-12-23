package com.example.financacelular.telas.metas

import com.example.financacelular.dominio.formato.somaEmReais
import com.example.financacelular.dominio.modelo.Meta
import java.util.Locale

/** Quanto do alvo já foi guardado, de 0 a 1. */
internal val Meta.progresso: Float get() = fracaoDoAlvo(valorAtual, valorAlvo)

internal val Meta.concluida: Boolean get() = valorAlvo > 0 && valorAtual >= valorAlvo

private fun fracaoDoAlvo(guardado: Double, alvo: Double): Float =
    if (alvo > 0) (guardado / alvo).toFloat().coerceIn(0f, 1f) else 0f

internal fun porcentagem(fracao: Float): Int = (fracao * 100).toInt()

internal data class ResumoDasMetas(val totalAcumulado: Double, val totalAlvo: Double, val progresso: Float, val concluidas: Int)

internal fun resumoDasMetas(metas: List<Meta>): ResumoDasMetas {
    // Cada meta contribui no máximo com o próprio alvo: meta acima de 100% não infla o progresso das outras
    val acumuladoLimitado = metas.somaEmReais { minOf(it.valorAtualCentavos, it.valorAlvoCentavos) }
    val totalAlvo = metas.somaEmReais { it.valorAlvoCentavos }
    return ResumoDasMetas(
        totalAcumulado = metas.somaEmReais { it.valorAtualCentavos },
        totalAlvo = totalAlvo,
        progresso = fracaoDoAlvo(acumuladoLimitado, totalAlvo),
        concluidas = metas.count { it.concluida }
    )
}

/** A meta que "Guardar valor" já traz escolhida: a primeira que falta completar ou, com todas completas, a primeira. */
internal fun metaSugerida(metas: List<Meta>): Meta? = metas.firstOrNull { it.valorAtual < it.valorAlvo } ?: metas.firstOrNull()

/** Como a meta fica se o valor digitado for guardado. */
internal data class PreviaDaMeta(val alcancada: Boolean, val antes: Float, val depois: Float)

/** null quando não há o que mostrar: nada digitado ou meta sem alvo. */
internal fun previaDaMeta(meta: Meta, valor: Double): PreviaDaMeta? {
    if (valor <= 0 || meta.valorAlvo <= 0) return null
    val novoTotal = meta.valorAtual + valor
    return PreviaDaMeta(
        alcancada = novoTotal >= meta.valorAlvo,
        antes = meta.progresso,
        depois = fracaoDoAlvo(novoTotal, meta.valorAlvo)
    )
}

/** O valor como o campo de dinheiro espera: "150" ou "150,50". */
internal fun valorParaTexto(valor: Double): String =
    if (valor % 1.0 == 0.0) valor.toLong().toString() else "%.2f".format(Locale.US, valor).replace(".", ",")
