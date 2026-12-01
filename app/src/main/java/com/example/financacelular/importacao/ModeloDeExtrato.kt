package com.example.financacelular.importacao

import android.content.Context
import java.util.Locale
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt
import org.json.JSONObject

/** Inferência no aparelho do pipeline sklearn (TF-IDF word + char_wb, regressão logística multinomial). */
class ModeloDeExtrato(json: String) {
    private class Vetorizador(
        val char: Boolean,
        val minN: Int,
        val maxN: Int,
        val vocabulario: HashMap<String, Int>,
        val idf: DoubleArray,
        val sublinear: Boolean,
    )

    val classes: List<String>
    val limiarConfianca: Double
    val limiarMargem: Double
    val categoriaPessoas: String
    private val vetorizadores: List<Vetorizador>
    private val coef: Array<DoubleArray>
    private val intercept: DoubleArray

    init {
        val o = JSONObject(json)
        val versao = o.optInt("versao", 1)
        require(versao == VERSAO) {
            "modelo_extrato.json versão $versao; o app espera $VERSAO (entrada = textoDoModelo)"
        }
        classes = o.getJSONArray("classes").let { a -> List(a.length()) { a.getString(it) } }
        limiarConfianca = o.getDouble("limiar_confianca")
        limiarMargem = o.getDouble("limiar_margem")
        categoriaPessoas = o.getString("categoria_pessoas")
        val vs = o.getJSONArray("vetorizadores")
        vetorizadores = List(vs.length()) { i ->
            val v = vs.getJSONObject(i)
            val voc = v.getJSONObject("vocabulario")
            val mapa = HashMap<String, Int>(voc.length() * 2)
            val chaves = voc.keys()
            while (chaves.hasNext()) {
                val k = chaves.next()
                mapa[k] = voc.getInt(k)
            }
            val idfJ = v.getJSONArray("idf")
            val ng = v.getJSONArray("ngram")
            Vetorizador(
                char = v.getString("analyzer") == "char_wb",
                minN = ng.getInt(0),
                maxN = ng.getInt(1),
                vocabulario = mapa,
                idf = DoubleArray(idfJ.length()) { idfJ.getDouble(it) },
                sublinear = v.optBoolean("sublinear_tf", false),
            )
        }
        val c = o.getJSONArray("coef")
        coef = Array(c.length()) { k -> c.getJSONArray(k).let { r -> DoubleArray(r.length()) { r.getDouble(it) } } }
        val ic = o.getJSONArray("intercept")
        intercept = DoubleArray(ic.length()) { ic.getDouble(it) }
    }

    /** Recebe a descrição bruta; normaliza internamente (primeiro passo do pipeline Python, `model_text`). */
    fun probabilidades(descricao: String): DoubleArray {
        val texto = NormalizadorDeDescricao.textoDoModelo(descricao).lowercase(Locale.ROOT)
        val cols = ArrayList<Int>()
        val vals = ArrayList<Double>()
        var base = 0
        for (v in vetorizadores) {
            val termos = if (v.char) ngramasChar(texto, v.minN, v.maxN) else ngramasPalavra(texto, v.minN, v.maxN)
            val contagem = HashMap<Int, Int>()
            for (t in termos) {
                val col = v.vocabulario[t] ?: continue
                contagem.merge(col, 1, Int::plus)
            }
            val ini = vals.size
            var soma = 0.0
            for ((col, n) in contagem) {
                val tf = if (v.sublinear) 1.0 + ln(n.toDouble()) else n.toDouble()
                val x = tf * v.idf[col]
                cols.add(base + col)
                vals.add(x)
                soma += x * x
            }
            val norma = sqrt(soma)
            if (norma > 0.0) for (i in ini until vals.size) vals[i] = vals[i] / norma
            base += v.idf.size
        }
        val scores = DoubleArray(classes.size) { k ->
            var s = intercept[k]
            val w = coef[k]
            for (i in cols.indices) s += w[cols[i]] * vals[i]
            s
        }
        val max = scores.max()
        var soma = 0.0
        for (k in scores.indices) {
            scores[k] = exp(scores[k] - max)
            soma += scores[k]
        }
        for (k in scores.indices) scores[k] /= soma
        return scores
    }

    companion object {
        private const val ASSET = "ia/extrato/modelo_extrato.json"
        /** Formato do JSON gerado por `export_android.py` que este código entende. */
        const val VERSAO = 2
        @Volatile private var instancia: ModeloDeExtrato? = null

        fun doAsset(context: Context): ModeloDeExtrato =
            instancia ?: synchronized(this) {
                instancia ?: ModeloDeExtrato(
                    context.applicationContext.assets.open(ASSET).use { String(it.readBytes(), Charsets.UTF_8) },
                ).also { instancia = it }
            }

        private val RUN_ESPACOS = ClassesPython.regex("\\s\\s+")
        private val TOKEN = ClassesPython.regex("\\b\\w\\w+\\b")
        private val ESPACO = ClassesPython.regex("\\s+")

        internal fun ngramasPalavra(texto: String, minN: Int, maxN: Int): List<String> {
            val tokens = TOKEN.findAll(texto).map { it.value }.toList()
            val saida = ArrayList<String>()
            for (n in minN..maxN) {
                if (n == 1) saida.addAll(tokens)
                else for (i in 0..tokens.size - n) saida.add(tokens.subList(i, i + n).joinToString(" "))
            }
            return saida
        }

        internal fun ngramasChar(texto: String, minN: Int, maxN: Int): List<String> {
            val limpo = RUN_ESPACOS.replace(texto, " ")
            val saida = ArrayList<String>()
            for (palavra in limpo.split(ESPACO)) {
                if (palavra.isEmpty()) continue
                val w = " $palavra ".codePoints().toArray()
                val len = w.size
                for (n in minN..maxN) {
                    var offset = 0
                    saida.add(String(w, offset, minOf(n, len - offset)))
                    while (offset + n < len) {
                        offset++
                        saida.add(String(w, offset, n))
                    }
                    if (offset == 0) break
                }
            }
            return saida
        }
    }
}
