package com.example.financacelular.ia

import com.example.financacelular.ia.llm.Fato

import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

enum class Intencao {
    RANKING_CATEGORIAS, GASTO_EM_CATEGORIA, TOTAL_DO_MES, COMPARAR_MES_ANTERIOR, MAIOR_GASTO, ORCAMENTO_RESTANTE,
    ASSINATURAS, POUPANCA, RECEITAS, MEDIA_MENSAL, ATIPICOS, COMO_ECONOMIZAR, DESCONHECIDA,
    // Só da IA avançada: não há pergunta pronta para elas
    CONSULTAR, EXPLICAR_MUDANCA, POSSO_GASTAR, PROJECAO_MES, RESUMO_DO_MES, PERGUNTAR, FATURA, PARCELAS, DIVERGENCIAS,
    METAS, INVESTIMENTOS, AGENDA,
}

/** Pedido de uma resposta pronta ou de ferramenta: a [intencao], o [mes] e a categoria (se houver). */
data class Pergunta(val intencao: Intencao, val confianca: Float, val mes: YearMonth, val categoriaId: Long?)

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

/**
 * Perguntas respondidas sem a IA avançada (só as prontas, pelo texto) e a leitura do mês citado. Puro e sem Android.
 */
object Perguntas {
    /** Perguntas prontas sugeridas antes da primeira resposta e quando não há o que sugerir. */
    val SUGESTOES_INICIAIS = listOf(
        "Onde estou gastando mais?", "Quanto gastei este mês?", "Gastei mais que no mês passado?", "Como posso economizar?",
    )

    internal val NOMES_DOS_MESES = listOf(
        "janeiro", "fevereiro", "março", "abril", "maio", "junho",
        "julho", "agosto", "setembro", "outubro", "novembro", "dezembro",
    )
    private val MESES_SEM_ACENTO = NOMES_DOS_MESES.map { NormalizacaoTexto.semAcento(it) }
    private val ANO = Regex(" (20\\d\\d) ")

    /** Minúsculas, sem acento, só letras/dígitos separados por espaço único e com um espaço em cada ponta. */
    private fun normalizar(texto: String): String =
        " " + NormalizacaoTexto.semAcento(texto.lowercase(Locale.ROOT)).replace(Regex("[^a-z0-9]+"), " ").trim() + " "

    /**
     * Mês da pergunta: nome do mês ("em outubro" = o mais recente que já passou; "outubro de 2025" = o do ano dito),
     * "mês passado/anterior" = [mesGlobal] − 1, senão o [mesGlobal].
     */
    fun extrairMes(texto: String, mesGlobal: YearMonth, hoje: LocalDate): YearMonth =
        mesPeloNome(texto, hoje) ?: if (pedeMesPassado(texto)) mesGlobal.minusMonths(1) else mesGlobal

    private fun mesPeloNome(texto: String, hoje: LocalDate): YearMonth? {
        val t = normalizar(texto)
        val numero = MESES_SEM_ACENTO.indexOfFirst { " $it " in t } + 1
        if (numero == 0) return null
        val ano = ANO.find(t)?.groupValues?.get(1)?.toInt() ?: if (numero <= hoje.monthValue) hoje.year else hoje.year - 1
        return YearMonth.of(ano, numero)
    }

    private fun pedeMesPassado(texto: String): Boolean {
        val t = normalizar(texto)
        return " mes passado " in t || " mes anterior " in t
    }

    private val PRONTAS: Map<String, Intencao> = mapOf(
        "Onde estou gastando mais?" to Intencao.RANKING_CATEGORIAS,
        "Quanto gastei este mês?" to Intencao.TOTAL_DO_MES,
        "Quanto gastei esse mês?" to Intencao.TOTAL_DO_MES,
        "Gastei mais que no mês passado?" to Intencao.COMPARAR_MES_ANTERIOR,
        "Como posso economizar?" to Intencao.COMO_ECONOMIZAR,
        "Qual foi meu maior gasto?" to Intencao.MAIOR_GASTO,
        "Quanto ainda posso gastar?" to Intencao.ORCAMENTO_RESTANTE,
        "Quanto sobrou esse mês?" to Intencao.POUPANCA,
        "Quanto recebi esse mês?" to Intencao.RECEITAS,
        "Tem algum gasto fora do padrão?" to Intencao.ATIPICOS,
        "Quais são minhas assinaturas?" to Intencao.ASSINATURAS,
    ).mapKeys { normalizar(it.key) }

    /** A pergunta pronta escrita em [texto] (sem contar caixa, acento e pontuação), no [mesGlobal]; null = texto livre. */
    fun pronta(texto: String, mesGlobal: YearMonth): Pergunta? =
        PRONTAS[normalizar(texto)]?.let { Pergunta(it, 1f, mesGlobal, null) }

    /** Resposta ao texto que não é pergunta pronta; muda se a IA avançada já está instalada (e mesmo assim não respondeu). */
    fun textoSemResposta(iaAvancadaPronta: Boolean): String =
        if (iaAvancadaPronta) "Ainda não sei responder isso. Tente: \"Onde estou gastando mais?\""
        else "Sem a IA avançada, respondo perguntas como \"Onde estou gastando mais?\", \"Quanto gastei este mês?\" e " +
            "\"Como posso economizar?\"."
}
