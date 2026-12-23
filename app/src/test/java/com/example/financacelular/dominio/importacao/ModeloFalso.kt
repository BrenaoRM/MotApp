package com.example.financacelular.dominio.importacao

/** Modelo minúsculo (mesmo esquema de modelo_extrato.json) com saídas controláveis para testar a lógica. */
internal object ModeloFalso {
    private val classes = listOf(
        "Alimentação", "Assinaturas", "Contas e serviços", "Despesas médicas", "Habitação",
        "Lazer", "Outros", "Transporte", "Vestuário",
    )

    // colunas do vocabulário: padaria, uber, meio, aluguel
    private fun linha(vararg pesos: Pair<Int, Double>): String {
        val v = DoubleArray(4)
        pesos.forEach { (c, p) -> v[c] = p }
        return v.joinToString(prefix = "[", postfix = "]")
    }

    val json: String = """
        {
          "versao": ${ModeloDeExtrato.VERSAO},
          "classes": [${classes.joinToString { "\"$it\"" }}],
          "limiar_confianca": 0.30,
          "limiar_margem": 0.10,
          "categoria_pessoas": "Transferências para pessoas",
          "vetorizadores": [{
            "analyzer": "word", "ngram": [1, 1], "sublinear_tf": true,
            "vocabulario": {"padaria": 0, "uber": 1, "meio": 2, "aluguel": 3},
            "idf": [1.0, 1.0, 1.0, 1.0]
          }],
          "coef": [
            ${linha(0 to 10.0, 2 to 3.0)},
            ${linha()}, ${linha()}, ${linha()},
            ${linha(3 to 10.0)},
            ${linha(2 to 3.0)},
            ${linha()},
            ${linha(1 to 10.0)},
            ${linha()}
          ],
          "intercept": [0, 0, 0, 0, 0, 0, 0, 0, 0]
        }
    """.trimIndent()

    val modelo: ModeloDeExtrato by lazy { ModeloDeExtrato(json) }
}
