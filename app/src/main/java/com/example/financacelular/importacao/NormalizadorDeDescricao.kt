package com.example.financacelular.importacao

import java.text.Normalizer
import java.util.Locale

/** Porte de `csv_classifier/description_normalizer.py`; deve ser idêntico byte a byte ao Python. */
object NormalizadorDeDescricao {
    private val UUID = Regex("(?iU)\\b[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\b")
    private val CNPJ = Regex("(?U)[•*\\d]{2}\\.[•*\\d]{3}\\.[•*\\d]{3}/[•*\\d]{4}-[•*\\d]{2}")
    private val CPF = Regex("(?U)(?:[•*\\d]{3}\\.){2}[•*\\d]{3}-[•*\\d]{2}")
    private val CODIGO_BANCO = Regex("(?U)\\(\\s*\\d{3,5}\\s*\\)")
    private val AGENCIA_CONTA = Regex("(?iU)ag[eê]ncia:?\\s*[\\w\\d]+\\s+conta:?\\s*[\\w\\d-]+")
    private val TRACOS = Regex("(?U)(?:\\s*-\\s*){2,}")
    private val ESPACOS = Regex("(?U)\\s+")
    private val SUFIXO_PIX = Regex("(?iU)\\s*\\((?:transfer[eê]ncia\\s+(?:enviada|recebida))\\)\\s*$")
    private val ALFANUMERICO = Regex("(?U)[\\w\\d]")
    private val MARCAS = Regex("\\p{M}")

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
        Normalizer.normalize(texto, Normalizer.Form.NFKD).replace(MARCAS, "")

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
