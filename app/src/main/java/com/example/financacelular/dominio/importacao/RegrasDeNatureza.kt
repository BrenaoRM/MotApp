package com.example.financacelular.dominio.importacao

import java.text.Normalizer
import java.util.Locale

enum class NaturezaContabil {
    INVESTIMENTO_APLICACAO, INVESTIMENTO_RESGATE, PAGAMENTO_FATURA, ESTORNO, BENEFICIO,
    TRANSFERENCIA_ENTRADA, TRANSFERENCIA_SAIDA, RENDA, PAGAMENTO_BOLETO, DESPESA, NAO_IDENTIFICADA,
}

enum class Tratamento { DESPESA, ENTRADA, INVESTIMENTO, FATURA, REVISAO }

data class NaturezaDaLinha(
    val natureza: NaturezaContabil,
    val tratamento: Tratamento,
    val sinalInconsistente: Boolean,
)

/** Porte de `csv_classifier/nature_rules.py` (regras na mesma ordem de prioridade). */
object RegrasDeNatureza {
    private class Regra(
        val padrao: Regex,
        val natureza: NaturezaContabil,
        val tratamento: Tratamento,
        /** true = espera entrada (valor > 0); false = espera saída. */
        val esperaEntrada: Boolean,
    )

    private fun r(p: String) = ClassesPython.regex(p, true)

    private val REGRAS = listOf(
        Regra(r("\\baplica[cç][aã]o\\s+rdb\\b"), NaturezaContabil.INVESTIMENTO_APLICACAO, Tratamento.INVESTIMENTO, false),
        Regra(r("\\bresgate\\s+rdb\\b"), NaturezaContabil.INVESTIMENTO_RESGATE, Tratamento.INVESTIMENTO, true),
        Regra(r("\\bpagamento\\s+de\\s+fatura\\b"), NaturezaContabil.PAGAMENTO_FATURA, Tratamento.FATURA, false),
        Regra(r("\\bestorno\\b"), NaturezaContabil.ESTORNO, Tratamento.ENTRADA, true),
        Regra(r("\\b(cashback|reembolso\\s+recebido)\\b"), NaturezaContabil.BENEFICIO, Tratamento.ENTRADA, true),
        Regra(r("\\b(transfer[eê]ncia\\s+recebida|pix\\s+recebido)\\b"), NaturezaContabil.TRANSFERENCIA_ENTRADA, Tratamento.ENTRADA, true),
        Regra(r("\\b(transfer[eê]ncia\\s+enviada|pix\\s+enviado)\\b"), NaturezaContabil.TRANSFERENCIA_SAIDA, Tratamento.DESPESA, false),
        Regra(r("\\b(sal[aá]rio|cr[eé]dito\\s+recebido)\\b"), NaturezaContabil.RENDA, Tratamento.ENTRADA, true),
        Regra(r("\\b(pagamento\\s+de\\s+boleto|boleto\\s+pago)\\b"), NaturezaContabil.PAGAMENTO_BOLETO, Tratamento.DESPESA, false),
        Regra(r("\\b(compra\\s+(no\\s+)?d[eé]bito|d[eé]bito\\s+autom[aá]tico)\\b"), NaturezaContabil.DESPESA, Tratamento.DESPESA, false),
    )

    /**
     * Sem equivalente no Python; só roda se nenhuma regra portada casar, então o golden não muda.
     * Cobre aplicação/resgate sem "RDB" (ex.: CDB do Banco Inter). Só no início do texto: a palavra no meio
     * (ex.: nome de loja) não pode travar a linha como investimento.
     */
    private val REGRAS_SO_KOTLIN = listOf(
        Regra(r("^aplica[cç][aã]o\\b"), NaturezaContabil.INVESTIMENTO_APLICACAO, Tratamento.INVESTIMENTO, false),
        Regra(r("^resgate\\b"), NaturezaContabil.INVESTIMENTO_RESGATE, Tratamento.INVESTIMENTO, true),
    )

    private val ESPACOS = ClassesPython.regex("\\s+")

    internal val padroes get() = (REGRAS + REGRAS_SO_KOTLIN).map { it.padrao } + ESPACOS

    private fun normalizarTexto(v: String): String {
        val semAcento = ClassesPython.removerCombinantes(Normalizer.normalize(v.trim(), Normalizer.Form.NFKD))
        return ESPACOS.replace(semAcento, " ").lowercase(Locale.ROOT)
    }

    /** Como o exportador Python: normalizada = normalizar(descricao); direção pelo sinal (0 conta como saída). */
    fun identificar(descricao: String, valorCentavos: Long): NaturezaDaLinha {
        var norm = normalizarTexto(NormalizadorDeDescricao.normalizar(descricao))
        var orig = normalizarTexto(descricao)
        if (norm.isEmpty()) norm = orig
        if (orig.isEmpty()) orig = norm

        val casa = { rg: Regra -> rg.padrao.containsMatchIn(norm) || rg.padrao.containsMatchIn(orig) }
        val regra = REGRAS.firstOrNull(casa) ?: REGRAS_SO_KOTLIN.firstOrNull(casa)
            ?: return NaturezaDaLinha(NaturezaContabil.NAO_IDENTIFICADA, Tratamento.REVISAO, false)
        val entrada = valorCentavos > 0
        return NaturezaDaLinha(regra.natureza, regra.tratamento, entrada != regra.esperaEntrada)
    }
}
