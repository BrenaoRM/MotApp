package com.example.financacelular.dominio.importacao

import java.math.BigDecimal
import java.math.RoundingMode
import java.security.MessageDigest
import java.text.Normalizer
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle

/** Colunas de um banco: reconhece o cabeçalho e converte cada linha de dados. */
internal interface LayoutDeExtrato {
    val banco: String

    val idsSinteticos: Boolean

    fun reconhece(cabecalho: List<String>): Boolean

    fun linha(numero: Int, cabecalho: List<String>, campos: List<String>): LinhaDoExtrato?
}

/** Formato do Nubank: Data, Valor, Identificador, Descrição. */
internal object LayoutNubank : LayoutDeExtrato {
    override val banco = "Nubank"
    override val idsSinteticos = false

    override fun reconhece(cabecalho: List<String>) =
        listOf("data", "valor", "identificador", "descricao").all { it in cabecalho }

    override fun linha(numero: Int, cabecalho: List<String>, campos: List<String>): LinhaDoExtrato? = try {
        LinhaDoExtrato(
            numero = numero,
            data = parseData(campos[cabecalho.indexOf("data")].trim()),
            valorCentavos = parseCentavos(campos[cabecalho.indexOf("valor")].trim()),
            identificador = campos[cabecalho.indexOf("identificador")].trim(),
            descricao = campos[cabecalho.indexOf("descricao")].trim(),
        ).takeIf { it.identificador.isNotEmpty() }
    } catch (_: Exception) {
        null
    }
}

/**
 * Formato do Banco Inter: Data Lançamento, Histórico, Descrição, Valor, Saldo (com linhas de apresentação
 * antes do cabeçalho). Sem identificador: ele é um hash do conteúdo da linha, incluindo o saldo, para que a mesma
 * linha tenha o mesmo id em exportações de períodos diferentes.
 */
internal object LayoutInter : LayoutDeExtrato {
    override val banco = "Inter"
    override val idsSinteticos = true

    override fun reconhece(cabecalho: List<String>) =
        listOf("data lancamento", "historico", "descricao", "valor", "saldo").all { it in cabecalho }

    override fun linha(numero: Int, cabecalho: List<String>, campos: List<String>): LinhaDoExtrato? = try {
        val data = parseData(campos[cabecalho.indexOf("data lancamento")].trim())
        val valor = parseCentavos(campos[cabecalho.indexOf("valor")].trim())
        val historico = campos[cabecalho.indexOf("historico")].trim()
        val descricao = campos[cabecalho.indexOf("descricao")].trim()
        val saldo = campos[cabecalho.indexOf("saldo")].trim()
        require(historico.isNotEmpty())
        LinhaDoExtrato(
            numero = numero,
            data = data,
            valorCentavos = valor,
            identificador = "inter:" + sha256Hex("$data|$valor|$historico|$descricao|$saldo").take(32),
            descricao = if (descricao.isEmpty()) historico else "$historico - $descricao",
        )
    } catch (_: Exception) {
        null
    }
}

internal val LAYOUTS: List<LayoutDeExtrato> = listOf(LayoutNubank, LayoutInter)

private fun sha256Hex(s: String): String =
    MessageDigest.getInstance("SHA-256").digest(s.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

private val MARCAS = Regex("\\p{M}+")

internal fun normalizarCabecalho(s: String): String =
    Normalizer.normalize(s.trim(), Normalizer.Form.NFD).replace(MARCAS, "").lowercase()

private val FORMATOS_DATA = listOf("dd/MM/uuuu", "uuuu-MM-dd").map {
    DateTimeFormatter.ofPattern(it).withResolverStyle(ResolverStyle.STRICT)
}

internal fun parseData(s: String): LocalDate {
    for (f in FORMATOS_DATA) {
        try {
            return LocalDate.parse(s, f)
        } catch (_: Exception) {
        }
    }
    throw IllegalArgumentException(s)
}

internal fun parseCentavos(s: String): Long {
    val limpo = when {
        s.contains('.') && s.contains(',') -> s.replace(".", "").replace(',', '.')
        s.contains(',') -> s.replace(',', '.')
        else -> s
    }
    val valor = BigDecimal(limpo)
    // Mais de duas casas rejeita em vez de arredondar
    require(valor.scale() <= 2) { s }
    return valor.movePointRight(2).setScale(0, RoundingMode.UNNECESSARY).longValueExact()
}
