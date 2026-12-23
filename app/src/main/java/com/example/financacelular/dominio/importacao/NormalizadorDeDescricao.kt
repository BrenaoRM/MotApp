package com.example.financacelular.dominio.importacao

import java.text.Normalizer
import java.util.Locale

/** Porte de `csv_classifier/description_normalizer.py`; deve ser idêntico byte a byte ao Python. */
object NormalizadorDeDescricao {
    private val UUID = ClassesPython.regex("\\b[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\b", true)
    private val CNPJ = ClassesPython.regex("[•*\\d]{2}\\.[•*\\d]{3}\\.[•*\\d]{3}/[•*\\d]{4}-[•*\\d]{2}")
    private val CPF = ClassesPython.regex("(?:[•*\\d]{3}\\.){2}[•*\\d]{3}-[•*\\d]{2}")
    private val CODIGO_BANCO = ClassesPython.regex("\\(\\s*\\d{3,5}\\s*\\)")
    private val AGENCIA_CONTA = ClassesPython.regex("ag[eê]ncia:?\\s*[\\w\\d]+\\s+conta:?\\s*[-\\w\\d]+", true)
    private val TRACOS = ClassesPython.regex("(?:\\s*-\\s*){2,}")
    private val ESPACOS = ClassesPython.regex("\\s+")
    private val SUFIXO_PIX = ClassesPython.regex("\\s*\\((?:transfer[eê]ncia\\s+(?:enviada|recebida))\\)\\s*$", true)
    private val ALFANUMERICO = ClassesPython.regex("[\\w\\d]")

    internal val padroes
        get() = listOf(UUID, CNPJ, CPF, CODIGO_BANCO, AGENCIA_CONTA, TRACOS, ESPACOS, SUFIXO_PIX, ALFANUMERICO)

    private val PREFIXOS_SEM_ESTABELECIMENTO = listOf(
        "debito em conta", "pagamento de fatura", "fatura", "aplicacao rdb", "aplicacao em rdb",
        "aplicacao financeira", "aplicacao", "resgate rdb", "resgate de rdb", "resgate", "estorno", "rendimento",
    )
    private val PREFIXOS_CAUDA_COMPLETA = listOf(
        "compra no debito", "compra debito", "pagamento de boleto efetuado", "pagamento de boleto",
        "boleto pago", "debito automatico",
    )
    private val TERMOS_GENERICOS = setOf("RDB", "FATURA", "CONTA", "SALDO")

    internal fun tirarAcentos(texto: String): String =
        ClassesPython.removerCombinantes(Normalizer.normalize(texto, Normalizer.Form.NFKD))

    fun normalizar(texto: String?): String {
        if (texto.isNullOrEmpty()) return ""
        var s = tirarAcentos(texto.lowercase(Locale.ROOT))
        s = UUID.replace(s, " ")
        s = CNPJ.replace(s, " ")
        s = CPF.replace(s, " ")
        s = CODIGO_BANCO.replace(s, " ")
        s = AGENCIA_CONTA.replace(s, " ")
        s = TRACOS.replace(s, " - ")
        s = ESPACOS.replace(s, " ").trim(' ', '-')
        return s.trim()
    }

    /**
     * Entrada do classificador (porte de `model_text`): [normalizar] sem o banco recebedor.
     * Em transferências (Pix/TED) mantém só "prefixo - contraparte"; prefixos de cauda
     * completa (compra no débito, boleto, débito automático) ficam inteiros.
     */
    fun textoDoModelo(texto: String?): String {
        val s = normalizar(texto)
        val partes = s.split(" - ")
        if (partes.size > 2 && PREFIXOS_CAUDA_COMPLETA.none { partes[0].startsWith(it) }) {
            return partes[0] + " - " + partes[1]
        }
        return s
    }

    fun estabelecimento(descricao: String?): String? {
        if (descricao.isNullOrEmpty()) return null
        val limpa = descricao.trim()
        if (limpa.isEmpty() || " - " !in limpa) return null
        val partes = limpa.split(" - ")
        val prefixo = tirarAcentos(partes[0].trim().lowercase(Locale.ROOT)).trim()
        if (PREFIXOS_SEM_ESTABELECIMENTO.any { prefixo.startsWith(it) }) return null
        var candidato = if (PREFIXOS_CAUDA_COMPLETA.any { prefixo.startsWith(it) }) {
            partes.drop(1).joinToString(" - ").trim()
        } else {
            partes[1].trim()
        }
        candidato = SUFIXO_PIX.replace(candidato, "").trim()
        if (candidato.isEmpty()) return null
        if (candidato.uppercase(Locale.ROOT) in TERMOS_GENERICOS) return null
        if (CPF.matches(candidato) || CNPJ.matches(candidato)) return null
        if (!ALFANUMERICO.containsMatchIn(candidato)) return null
        return candidato.trim().uppercase(Locale.ROOT)
    }

    /** "<prefixo> - <estabelecimento>" quando há contraparte; senão a descrição original. */
    fun descricaoParaSalvar(descricao: String): String {
        val nome = estabelecimento(descricao) ?: return descricao
        return descricao.trim().split(" - ")[0].trim() + " - " + nome
    }
}
