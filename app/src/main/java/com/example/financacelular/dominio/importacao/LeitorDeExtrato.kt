package com.example.financacelular.dominio.importacao

import java.time.LocalDate

data class LinhaDoExtrato(
    val numero: Int,
    val data: LocalDate,
    /** Com sinal: negativo = saída. */
    val valorCentavos: Long,
    val identificador: String,
    val descricao: String,
)

data class LeituraDoExtrato(
    val linhas: List<LinhaDoExtrato>,
    val linhasInvalidas: List<Int>,
    /** Banco cujo layout foi reconhecido (ex.: "Nubank"). */
    val banco: String,
)

class FormatoInvalido(mensagem: String) : Exception(mensagem)

/**
 * Le o CSV de extrato (UTF-8 ou Windows-1252; delimitador vírgula ou ponto e vírgula). O cabeçalho pode vir
 * depois de linhas de apresentação, o banco é escolhido pelo primeiro cabeçalho que um [LayoutDeExtrato] reconhece.
 */
object LeitorDeExtrato {
    /** Quantos registros iniciais são examinados à procura do cabeçalho. */
    private const val LIMITE_CABECALHO = 20

    private class Registro(val linha: Int, val campos: List<String>)

    fun ler(bytes: ByteArray): LeituraDoExtrato {
        val texto = decodificar(bytes)
        if (texto.isBlank()) throw FormatoInvalido("Arquivo vazio.")
        var achado: Triple<List<Registro>, Int, LayoutDeExtrato>? = null
        for (delim in listOf(';', ',')) {
            val registros = dividir(texto, delim)
            for (i in 0 until minOf(LIMITE_CABECALHO, registros.size)) {
                val cab = registros[i].campos.map(::normalizarCabecalho)
                val layout = LAYOUTS.firstOrNull { it.reconhece(cab) } ?: continue
                achado = Triple(registros, i, layout)
                break
            }
            if (achado != null) break
        }
        val (registros, iCab, layout) = achado ?: throw FormatoInvalido("Formato de extrato não reconhecido.")
        val cabecalho = registros[iCab].campos.map(::normalizarCabecalho)
        val linhas = ArrayList<LinhaDoExtrato>()
        val invalidas = ArrayList<Int>()
        for (r in registros.subList(iCab + 1, registros.size)) {
            if (r.campos.all { it.isBlank() }) continue
            val linha = layout.linha(r.linha, cabecalho, r.campos)
            if (linha == null) invalidas += r.linha else linhas += linha
        }
        if (linhas.isEmpty()) throw FormatoInvalido("Nenhuma linha válida no arquivo.")
        return LeituraDoExtrato(if (layout.idsSinteticos) desempatar(linhas) else linhas, invalidas, layout.banco)
    }

    /**
     * Linhas idênticas (mesmo hash) ganham `#2`, `#3`… a partir da segunda ocorrência, na ordem do arquivo; a primeira
     * mantém o id puro para continuar casando com importações anteriores.
     */
    private fun desempatar(linhas: List<LinhaDoExtrato>): List<LinhaDoExtrato> {
        val vistos = HashMap<String, Int>()
        return linhas.map { l ->
            val n = vistos.merge(l.identificador, 1, Int::plus)!!
            if (n == 1) l else l.copy(identificador = "${l.identificador}#$n")
        }
    }

    private fun decodificar(bytes: ByteArray): String {
        val utf8 = String(bytes, Charsets.UTF_8)
        val texto = if (utf8.contains('\uFFFD')) String(bytes, charset("windows-1252")) else utf8
        return texto.removePrefix("\uFEFF")
    }

    /**
     * Divide em registros RFC 4180 (aspas, `""`, quebras dentro de aspas; LF ou CRLF). Cada registro guarda a
     * linha do arquivo em que começa; registros em branco são descartados.
     *
     * Aspa que abre o campo e não tem par é texto da própria linha: ou o arquivo acaba sem fechá-la, ou a próxima aspa
     * está em outra linha e não encerra um campo. A leitura volta só até ela, então o custo segue linear.
     */
    private fun dividir(texto: String, delim: Char): List<Registro> {
        val registros = ArrayList<Registro>()
        var campos = ArrayList<String>()
        val atual = StringBuilder()
        var aspas = false
        var linhaAtual = 1
        var inicio = 1
        var i = 0
        var iAspa = 0
        var linhaDaAspa = 1
        fun lerAspaComoTexto() {
            aspas = false
            atual.setLength(0)
            atual.append('"')
            i = iAspa
            linhaAtual = linhaDaAspa
        }
        fun terminaCampo(pos: Int) = pos >= texto.length || texto[pos] == delim || texto[pos] == '\n' || texto[pos] == '\r'
        fun fecharRegistro() {
            campos.add(atual.toString())
            atual.setLength(0)
            registros.add(Registro(inicio, campos))
            campos = ArrayList()
        }
        while (i < texto.length || aspas) {
            if (i >= texto.length) {
                lerAspaComoTexto()
                i++
                continue
            }
            val ch = texto[i]
            when {
                aspas && ch == '"' && i + 1 < texto.length && texto[i + 1] == '"' -> {
                    atual.append('"')
                    i++
                }
                aspas && ch == '"' -> if (linhaAtual > linhaDaAspa && !terminaCampo(i + 1)) lerAspaComoTexto() else aspas = false
                !aspas && ch == '"' && atual.isEmpty() -> {
                    aspas = true
                    iAspa = i
                    linhaDaAspa = linhaAtual
                }
                aspas -> {
                    atual.append(ch)
                    if (ch == '\n' || (ch == '\r' && (i + 1 >= texto.length || texto[i + 1] != '\n'))) linhaAtual++
                }
                ch == delim -> {
                    campos.add(atual.toString())
                    atual.setLength(0)
                }
                ch == '\r' || ch == '\n' -> {
                    if (ch == '\r' && i + 1 < texto.length && texto[i + 1] == '\n') i++
                    fecharRegistro()
                    linhaAtual++
                    inicio = linhaAtual
                }
                else -> atual.append(ch)
            }
            i++
        }
        if (atual.isNotEmpty() || campos.isNotEmpty()) fecharRegistro()
        return registros.filter { r -> r.campos.size > 1 || r.campos.firstOrNull()?.isNotBlank() == true }
    }
}
