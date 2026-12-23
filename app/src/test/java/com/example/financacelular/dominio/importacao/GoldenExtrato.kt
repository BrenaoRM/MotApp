package com.example.financacelular.dominio.importacao

import org.json.JSONObject

data class CasoGolden(
    val descricao: String,
    val valorCentavos: Long,
    val normalizada: String,
    val textoModelo: String,
    val estabelecimento: String?,
    val natureza: String,
    val tratamento: String,
    val sinalInconsistente: Boolean,
    val pessoa: Boolean,
    val probabilidades: List<Double>,
)

object GoldenExtrato {
    val casos: List<CasoGolden> by lazy {
        val texto = checkNotNull(GoldenExtrato::class.java.classLoader!!.getResourceAsStream("ia/extrato/golden_extrato.json")) {
            "golden_extrato.json ausente"
        }.use { String(it.readBytes(), Charsets.UTF_8) }
        val arr = JSONObject(texto).getJSONArray("casos")
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val p = o.getJSONArray("probabilidades")
            CasoGolden(
                descricao = o.getString("descricao"),
                valorCentavos = o.getLong("valor_centavos"),
                normalizada = o.getString("normalizada"),
                textoModelo = o.getString("texto_modelo"),
                estabelecimento = if (o.isNull("estabelecimento")) null else o.getString("estabelecimento"),
                natureza = o.getString("natureza"),
                tratamento = o.getString("tratamento"),
                sinalInconsistente = o.getBoolean("sinal_inconsistente"),
                pessoa = o.getBoolean("pessoa"),
                probabilidades = (0 until p.length()).map { p.getDouble(it) },
            )
        }
    }
}
