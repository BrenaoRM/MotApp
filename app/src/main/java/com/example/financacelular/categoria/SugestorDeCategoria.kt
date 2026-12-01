package com.example.financacelular.categoria

import com.example.financacelular.data.Categoria
import com.example.financacelular.data.chaveDoEstabelecimento
import com.example.financacelular.importacao.ModeloDeExtrato
import com.example.financacelular.importacao.mapearCategoriaComFallback

/** Uma palavra só sugere quando a categoria mais usada com ela passa desta parte: q / (total + 0,5). */
private const val PARTE_MINIMA_DA_PALAVRA = 0.6

private val LETRAS = Regex("[a-z]{3,}")

/** Palavras de extrato que não dizem nada sobre a categoria. */
private val IGNORADAS = setOf(
    "compra", "cartao", "debito", "credito", "pag", "pgto", "pix", "enviado", "recebido", "boleto", "automatico",
    "transferencia", "pagamento", "pelo", "para", "com", "dos", "das",
)

/**
 * Sugere a categoria de uma descrição, nesta ordem: a última que a pessoa deu a essa mesma descrição; a que ela mais
 * dá a uma das palavras; o classificador de extrato, quando ele tem certeza e a pessoa tem uma categoria com o nome
 * da classe. Puro e sem Android. Regra e números medidos em `MotApp-treino` (comparação com o modelo anterior).
 *
 * [categorias]: as do tipo do lançamento, sem a "Fatura". [exemplos]: (descrição, categoriaId), do mais antigo ao mais
 * novo. [modelo]: null quando não vale (receitas, ou o modelo não abriu).
 */
class SugestorDeCategoria(
    private val categorias: List<Categoria>,
    exemplos: List<Pair<String, Long>>,
    private val modelo: ModeloDeExtrato?,
) {
    private val ids = categorias.map { it.id }.toSet()
    private val nomes = categorias.map { chaveDoEstabelecimento(it.nome) }.toSet()
    private val descricoes = HashMap<String, Long>()
    private val palavras = HashMap<String, HashMap<Long, Int>>()

    init {
        for ((descricao, id) in exemplos) {
            if (id !in ids) continue
            descricoes[chaveDoEstabelecimento(descricao)] = id
            for (p in palavrasDe(descricao)) palavras.getOrPut(p) { HashMap() }.merge(id, 1, Int::plus)
        }
    }

    /** Id da categoria sugerida, ou null quando não há base para sugerir. */
    fun sugerir(descricao: String): Long? {
        val chave = chaveDoEstabelecimento(descricao)
        if (chave.isEmpty() || chave in nomes) return null
        return descricoes[chave] ?: pelasPalavras(descricao) ?: peloModelo(descricao)
    }

    private fun pelasPalavras(descricao: String): Long? {
        var melhor: Long? = null
        var maior = 0.0
        for (p in palavrasDe(descricao).sorted()) {
            val usos = palavras[p] ?: continue
            val (id, quantas) = usos.entries.maxWith(compareBy<Map.Entry<Long, Int>> { it.value }.thenByDescending { it.key })
            val parte = quantas / (usos.values.sum() + 0.5)
            if (parte > maior) {
                maior = parte
                melhor = id
            }
        }
        return melhor.takeIf { maior >= PARTE_MINIMA_DA_PALAVRA }
    }

    private fun peloModelo(descricao: String): Long? {
        val m = modelo ?: return null
        val p = m.probabilidades(descricao)
        val ordem = p.indices.sortedByDescending { p[it] }
        val primeira = p[ordem[0]]
        val segunda = if (ordem.size > 1) p[ordem[1]] else 0.0
        if (primeira < m.limiarConfianca || primeira - segunda < m.limiarMargem) return null
        val mapeada = mapearCategoriaComFallback(m.classes[ordem[0]], categorias)
        return mapeada.id.takeUnless { mapeada.porFallback }
    }

    private fun palavrasDe(descricao: String): Set<String> =
        LETRAS.findAll(chaveDoEstabelecimento(descricao)).map { it.value }.filter { it !in IGNORADAS }.toSet()
}
