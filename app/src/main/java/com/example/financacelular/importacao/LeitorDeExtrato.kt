package com.example.financacelular.importacao

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.Normalizer
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle

data class LinhaDoExtrato(
    val numero: Int,
    val data: LocalDate,
    /** Com sinal: negativo = saída. */
    val valorCentavos: Long,
    val identificador: String,
    val descricao: String,
)

data class LeituraDoExtrato(val linhas: List<LinhaDoExtrato>, val linhasInvalidas: List<Int>)

class FormatoInvalido(mensagem: String) : Exception(mensagem)

/** Lê o CSV de extrato da conta do Nubank (UTF-8 ou Windows-1252; delimitador vírgula ou ponto e vírgula). */
object LeitorDeExtrato {
    private val FORMATOS_DATA = listOf("dd/MM/uuuu", "uuuu-MM-dd").map {
        DateTimeFormatter.ofPattern(it).withResolverStyle(ResolverStyle.STRICT)
    }
    private val MARCAS = Regex("\\p{M}+")

    fun ler(bytes: ByteArray): LeituraDoExtrato {
        val registros = dividir(decodificar(bytes))
        if (registros.isEmpty()) throw FormatoInvalido("Arquivo vazio.")
        val cabecalho = registros[0].map { normalizar(it) }
        val iData = cabecalho.indexOf("data")
        val iValor = cabecalho.indexOf("valor")
        val iId = cabecalho.indexOf("identificador")
        val iDesc = cabecalho.indexOf("descricao")
        if (minOf(iData, iValor, iId, iDesc) < 0) {
            throw FormatoInvalido("Cabeçalho sem as colunas Data, Valor, Identificador e Descrição.")
        }
        val linhas = ArrayList<LinhaDoExtrato>()
        val invalidas = ArrayList<Int>()
        for (n in 1 until registros.size) {
            val c = registros[n]
            if (c.all { it.isBlank() }) continue
            val numero = n + 1
            val linha = try {
                LinhaDoExtrato(
                    numero = numero,
                    data = parseData(c[iData].trim()),
                    valorCentavos = parseCentavos(c[iValor].trim()),
                    identificador = c[iId].trim(),
                    descricao = c[iDesc].trim(),
                )
            } catch (_: Exception) {
                null
            }
            if (linha == null || linha.identificador.isEmpty()) invalidas += numero else linhas += linha
        }
        if (linhas.isEmpty()) throw FormatoInvalido("Nenhuma linha válida no arquivo.")
        return LeituraDoExtrato(linhas, invalidas)
    }

    private fun decodificar(bytes: ByteArray): String {
        val utf8 = String(bytes, Charsets.UTF_8)
        val texto = if (utf8.contains('�')) String(bytes, charset("windows-1252")) else utf8
        return texto.removePrefix("\uFEFF")
    }

    private fun normalizar(s: String): String =
        Normalizer.normalize(s.trim(), Normalizer.Form.NFD).replace(MARCAS, "").lowercase()

    private fun parseData(s: String): LocalDate {
        for (f in FORMATOS_DATA) {
            try {
                return LocalDate.parse(s, f)
            } catch (_: Exception) {
            }
        }
        throw IllegalArgumentException(s)
    }

    private fun parseCentavos(s: String): Long {
        val limpo = when {
            s.contains('.') && s.contains(',') -> s.replace(".", "").replace(',', '.')
            s.contains(',') -> s.replace(',', '.')
            else -> s
        }
        val valor = BigDecimal(limpo)
        // Mais de duas casas é ambíguo (ex.: "1.234" pode ser milhar): rejeita em vez de arredondar.
        require(valor.scale() <= 2) { s }
        return valor.movePointRight(2).setScale(0, RoundingMode.UNNECESSARY).longValueExact()
    }

    /** Divide em registros RFC 4180 (aspas, `""`, quebras dentro de aspas; LF ou CRLF). */
    private fun dividir(texto: String): List<List<String>> {
        val fimCab = texto.indexOfFirst { it == '\n' || it == '\r' }.let { if (it < 0) texto.length else it }
        val cab = texto.substring(0, fimCab)
        val delim = if (cab.count { it == ';' } > cab.count { it == ',' }) ';' else ','
        val registros = ArrayList<List<String>>()
        var campos = ArrayList<String>()
        val atual = StringBuilder()
        var aspas = false
        var i = 0
        fun fecharRegistro() {
            campos.add(atual.toString())
            atual.setLength(0)
            registros.add(campos)
            campos = ArrayList()
        }
        while (i < texto.length) {
            val ch = texto[i]
            when {
                aspas && ch == '"' && i + 1 < texto.length && texto[i + 1] == '"' -> {
                    atual.append('"')
                    i++
                }
                aspas && ch == '"' -> aspas = false
                !aspas && ch == '"' && atual.isEmpty() -> aspas = true
                aspas -> atual.append(ch)
                ch == delim -> {
                    campos.add(atual.toString())
                    atual.setLength(0)
                }
                ch == '\r' -> {
                    if (i + 1 < texto.length && texto[i + 1] == '\n') i++
                    fecharRegistro()
                }
                ch == '\n' -> fecharRegistro()
                else -> atual.append(ch)
            }
            i++
        }
        if (atual.isNotEmpty() || campos.isNotEmpty()) fecharRegistro()
        return registros.filter { r -> r.size > 1 || r.firstOrNull()?.isNotBlank() == true }
    }
}
