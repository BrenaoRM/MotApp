package com.example.financacelular.ia.calculos

import com.example.financacelular.dominio.importacao.chaveDoEstabelecimento
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao
import com.example.financacelular.dominio.regras.conjuntoFaturasPagas
import com.example.financacelular.dominio.regras.estaRealizada
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Por que um gasto foi marcado. */
enum class MotivoAtipico { DUPLICADO, VALOR_ALTO_NO_LOCAL }

/**
 * Um gasto do hábito da pessoa, já filtrado e agrupado ([DetectorDeAtipicos.gastosParaAnalise]): compra parcelada
 * vira um gasto só, no dia da compra. [chave] identifica o estabelecimento (`"#cat<id>"` quando não há descrição).
 */
data class GastoParaAnalise(
    val transacaoId: Long,
    val data: LocalDate,
    val valorCentavos: Long,
    val categoriaId: Long,
    val chave: String,
)

/**
 * Gasto fora do padrão. [pontuacao] só ordena a lista (cobrança repetida primeiro, depois quantas vezes o costume).
 * [valorReferenciaCentavos] é o valor típico do lugar; null na cobrança repetida.
 */
data class Atipico(
    val transacaoId: Long,
    val pontuacao: Double,
    val motivo: MotivoAtipico,
    val valorCentavos: Long,
    val valorReferenciaCentavos: Long?,
)

/**
 * Gastos fora do padrão da própria pessoa, por duas regras: cobrança repetida (mesmo lugar e valor em poucos dias,
 * quando esse par não é hábito) e valor muito acima do costume naquele lugar. Puro e sem Android.
 */
object DetectorDeAtipicos {
    const val MINIMO_DE_GASTOS = 20
    private const val VALOR_MINIMO_CENTAVOS = 3_000L
    private const val MESES_DE_HISTORICO = 6L
    private const val DIAS_DA_REPETICAO = 3L

    /** Mesmo lugar e valor mais vezes que isto na janela é hábito (o almoço de todo dia), não cobrança repetida. */
    private const val VEZES_DE_HABITO = 3
    private const val VISITAS_PARA_COSTUME = 3
    private const val VEZES_O_COSTUME = 3.0
    private const val PONTUACAO_DA_REPETIDA = 1_000_000.0

    /**
     * Só o hábito: despesas que não são pagamento de fatura, nem da categoria Fatura, nem recorrentes. Compra
     * parcelada (mesmo `grupoParcelamentoId`) vira um gasto com o valor total, no dia da compra, com o id da
     * primeira parcela. Chave = descrição normalizada; sem descrição ou igual ao nome da categoria → `"#cat<id>"`.
     * Com [hoje], só o realizado (compra de fatura aberta e data futura ficam de fora; a compra parcelada vale pela
     * primeira parcela), então um lançamento futuro não desloca a janela do detector.
     */
    fun gastosParaAnalise(
        transacoes: List<Transacao>,
        categoriaFaturaId: Long?,
        nomesDasCategorias: Map<Long, String> = emptyMap(),
        hoje: LocalDate? = null,
    ): List<GastoParaAnalise> {
        val pagas = if (hoje != null) conjuntoFaturasPagas(transacoes) else emptySet()
        fun vale(t: Transacao) = hoje == null || t.estaRealizada(pagas, hoje)
        val habito = transacoes.filter {
            it.tipo == TipoTransacao.DESPESA && it.pagaFaturaDoCartaoId == null &&
                it.categoriaId != categoriaFaturaId && it.recorrenteId == null
        }
        val (parceladas, avulsas) = habito.partition { it.grupoParcelamentoId != null }
        val compras = parceladas.groupBy { it.grupoParcelamentoId }.values.mapNotNull { parcelas ->
            val primeira = parcelas.minWith(compareBy({ it.numeroParcela }, { it.id }))
            if (!vale(primeira)) return@mapNotNull null
            primeira.copy(valorCentavos = parcelas.sumOf { it.valorCentavos }, data = primeira.dataCompra ?: primeira.data)
        }
        return (avulsas.filter(::vale) + compras).map { t ->
            GastoParaAnalise(t.id, t.data, t.valorCentavos, t.categoriaId, chave(t, nomesDasCategorias[t.categoriaId]))
        }
    }

    private fun chave(t: Transacao, nomeDaCategoria: String?): String {
        val descricao = t.descricao?.let(::chaveDoEstabelecimento).orEmpty()
        val categoria = nomeDaCategoria?.let(::chaveDoEstabelecimento)
        return if (descricao.isEmpty() || descricao == categoria) "#cat${t.categoriaId}" else descricao
    }

    /**
     * Atípicos dos últimos 6 meses (contados do gasto mais recente), repetidas primeiro. Vazio com menos de
     * [MINIMO_DE_GASTOS] gastos na janela. Os [dispensados] ficam de fora. Gasto sem descrição não tem lugar e não
     * é comparado.
     */
    fun detectar(gastos: List<GastoParaAnalise>, dispensados: Set<Long>): List<Atipico> {
        if (gastos.isEmpty()) return emptyList()
        val corte = gastos.maxOf { it.data }.minusMonths(MESES_DE_HISTORICO)
        val janela = gastos.filter { it.data.isAfter(corte) }.sortedWith(compareBy({ it.data }, { it.transacaoId }))
        if (janela.size < MINIMO_DE_GASTOS) return emptyList()
        val vezes = janela.groupingBy { it.chave to it.valorCentavos }.eachCount()
        val anteriores = HashMap<String, MutableList<GastoParaAnalise>>()
        val achados = ArrayList<Atipico>()
        for (g in janela) {
            if (g.chave.startsWith("#")) continue
            val doLugar = anteriores.getOrPut(g.chave) { mutableListOf() }
            if (g.valorCentavos >= VALOR_MINIMO_CENTAVOS) {
                val repetida = vezes.getValue(g.chave to g.valorCentavos) <= VEZES_DE_HABITO && doLugar.any {
                    it.valorCentavos == g.valorCentavos && ChronoUnit.DAYS.between(it.data, g.data) <= DIAS_DA_REPETICAO
                }
                if (repetida) {
                    achados += Atipico(g.transacaoId, PONTUACAO_DA_REPETIDA, MotivoAtipico.DUPLICADO, g.valorCentavos, null)
                } else if (doLugar.size >= VISITAS_PARA_COSTUME) {
                    val costume = mediana(doLugar.map { it.valorCentavos })
                    val quantas = g.valorCentavos / costume
                    if (quantas >= VEZES_O_COSTUME) {
                        achados += Atipico(
                            g.transacaoId, quantas, MotivoAtipico.VALOR_ALTO_NO_LOCAL, g.valorCentavos, Math.round(costume),
                        )
                    }
                }
            }
            doLugar += g
        }
        return achados.filter { it.transacaoId !in dispensados }
            .sortedWith(compareByDescending<Atipico> { it.pontuacao }.thenBy { it.transacaoId })
    }

    private fun mediana(valores: List<Long>): Double {
        val s = valores.sorted()
        val meio = s.size / 2
        return if (s.size % 2 == 1) s[meio].toDouble() else (s[meio - 1] + s[meio]) / 2.0
    }
}
