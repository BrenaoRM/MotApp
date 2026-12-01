package com.example.financacelular.ia

import com.example.financacelular.data.AfazerEntity
import com.example.financacelular.ia.llm.DadosDaConversa
import com.example.financacelular.ia.llm.Fato
import com.example.financacelular.ia.llm.ItemDoFato
import com.example.financacelular.ia.llm.TipoValor
import java.time.LocalDate
import java.time.YearMonth

/** As ferramentas `metas`, `investimentos` e `agenda`. */
object Planejamento {
    private const val MAX_LINHAS = 5
    private const val MAX_NOME = 40
    private const val MESES_DA_SOBRA = 3L

    fun metas(dados: DadosDaConversa): Fato {
        if (dados.metas.isEmpty()) return semDados(Intencao.METAS, "Você não tem metas cadastradas.")
        val itens = ArrayList<ItemDoFato>()
        val ordenadas = dados.metas.sortedByDescending { it.valorAtualCentavos.toDouble() / maxOf(it.valorAlvoCentavos, 1L) }
        val partes = ordenadas.take(MAX_LINHAS).map { m ->
            val nome = m.nome.take(MAX_NOME)
            if (m.valorAtualCentavos >= m.valorAlvoCentavos) {
                itens += reais(nome, m.valorAlvoCentavos)
                return@map "$nome alcançada (${formatarReaisInteiros(m.valorAlvoCentavos)})"
            }
            val falta = m.valorAlvoCentavos - m.valorAtualCentavos
            val porcento = m.valorAtualCentavos * 100 / m.valorAlvoCentavos
            itens += reais(nome, m.valorAtualCentavos)
            itens += reais(nome, m.valorAlvoCentavos)
            itens += ItemDoFato(nome, TipoValor.PORCENTO, porcento.toString())
            itens += reais(nome, falta)
            "$nome ${formatarReaisInteiros(m.valorAtualCentavos)} de ${formatarReaisInteiros(m.valorAlvoCentavos)} " +
                "($porcento%), faltam ${formatarReaisInteiros(falta)}"
        }
        var frase = "Suas metas: ${partes.joinToString("; ")}."
        // recomendação calculada: em quantos meses a meta mais adiantada sairia com a sobra recente
        val proxima = ordenadas.firstOrNull { it.valorAtualCentavos < it.valorAlvoCentavos }
        val sobra = sobraMedia(dados)
        if (proxima != null && sobra > 0) {
            val nome = proxima.nome.take(MAX_NOME)
            val falta = proxima.valorAlvoCentavos - proxima.valorAtualCentavos
            val meses = (falta + sobra - 1) / sobra
            itens += reais(null, sobra)
            itens += ItemDoFato(nome, TipoValor.NUMERO, meses.toString())
            val palavra = if (meses == 1L) "mês" else "meses"
            frase += " Com a sobra média de ${formatarReaisInteiros(sobra)} por mês, $nome levaria $meses $palavra."
        }
        return Fato(Intencao.METAS, null, frase, itens)
    }

    fun investimentos(dados: DadosDaConversa): Fato {
        val lista = dados.investimentos
        if (lista.isEmpty()) return semDados(Intencao.INVESTIMENTOS, "Você não tem investimentos registrados.")
        val total = lista.sumOf { it.valorInvestidoCentavos }
        val itens = ArrayList<ItemDoFato>()
        itens += reais(null, total)
        val partes = lista.groupBy { it.categoria }.map { (tipo, l) -> tipo.take(MAX_NOME) to l.sumOf { it.valorInvestidoCentavos } }
            .sortedByDescending { it.second }.take(MAX_LINHAS).map { (tipo, valor) ->
                val porcento = if (total > 0) Math.round(valor * 100.0 / total) else 0L
                itens += reais(tipo, valor)
                itens += ItemDoFato(tipo, TipoValor.PORCENTO, porcento.toString())
                "$tipo ${formatarReaisInteiros(valor)} ($porcento%)"
            }
        var frase = "Você tem ${formatarReaisInteiros(total)} investidos: ${partes.joinToString("; ")}."
        val noMes = lista.filter { YearMonth.from(it.data) == dados.mesAtual }.sumOf { it.valorInvestidoCentavos }
        if (noMes > 0) {
            itens += reais(null, noMes)
            frase += " Os aportes foram, em ${nomeDoMes(dados.mesAtual.monthValue)}, ${formatarReaisInteiros(noMes)}."
        }
        return Fato(Intencao.INVESTIMENTOS, null, frase, itens)
    }

    fun agenda(dados: DadosDaConversa): Fato {
        val pendentes = dados.afazeres.filter { !it.concluido }.sortedBy { it.data }
        if (pendentes.isEmpty()) return semDados(Intencao.AGENDA, "Não há afazeres pendentes na agenda.")
        val itens = ArrayList<ItemDoFato>()
        fun linha(a: AfazerEntity): String {
            val titulo = a.titulo.take(MAX_NOME)
            val quando = quando(a.data, dados.hoje)
            if (a.data != dados.hoje) {
                itens += ItemDoFato(titulo, TipoValor.NUMERO, a.data.dayOfMonth.toString())
                if (a.data.year != dados.hoje.year) itens += ItemDoFato(titulo, TipoValor.NUMERO, a.data.year.toString())
            }
            return "$titulo ($quando)"
        }
        val (atrasados, proximos) = pendentes.partition { it.data < dados.hoje }
        val partes = ArrayList<String>()
        if (atrasados.isNotEmpty()) partes += "atrasados: " + atrasados.takeLast(MAX_LINHAS).joinToString("; ", transform = ::linha)
        if (proximos.isNotEmpty()) partes += "próximos: " + proximos.take(MAX_LINHAS).joinToString("; ", transform = ::linha)
        return Fato(Intencao.AGENDA, null, "Na agenda, ${partes.joinToString("; ")}.", itens)
    }

    /** Renda menos gasto, na média dos meses anteriores com algum lançamento; 0 sem histórico. */
    private fun sobraMedia(dados: DadosDaConversa): Long {
        val meses = (1..MESES_DA_SOBRA).map {
            RespondedorDePerguntas.rendaEGasto(dados.transacoes, dados.categorias, dados.mesAtual.minusMonths(it), dados.hoje)
        }.filter { it.first != 0L || it.second != 0L }
        return if (meses.isEmpty()) 0L else meses.sumOf { it.first - it.second } / meses.size
    }

    private fun quando(data: LocalDate, hoje: LocalDate) = if (data == hoje) "hoje" else
        "${data.dayOfMonth} de ${nomeDoMes(data.monthValue)}" + if (data.year == hoje.year) "" else " de ${data.year}"

    private fun nomeDoMes(m: Int) = Perguntas.NOMES_DOS_MESES[m - 1]
    private fun semDados(i: Intencao, frase: String) = Fato(i, null, frase, emptyList())
    private fun reais(rotulo: String?, centavos: Long) =
        ItemDoFato(rotulo, TipoValor.REAIS, formatarReaisInteiros(centavos).removePrefix("R$ "))
}
