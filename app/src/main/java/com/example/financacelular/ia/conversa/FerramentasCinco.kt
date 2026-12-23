package com.example.financacelular.ia.conversa

import com.example.financacelular.dominio.formato.formatarReaisInteiros
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.regras.idDaCategoriaFatura
import com.example.financacelular.ia.calculos.Agrupamento
import com.example.financacelular.ia.calculos.Analises
import com.example.financacelular.ia.calculos.Carteira
import com.example.financacelular.ia.calculos.Consulta
import com.example.financacelular.ia.calculos.Consultas
import com.example.financacelular.ia.calculos.DadosDaConversa
import com.example.financacelular.ia.calculos.Fato
import com.example.financacelular.ia.calculos.Intencao
import com.example.financacelular.ia.calculos.ItemDoFato
import com.example.financacelular.ia.calculos.Medida
import com.example.financacelular.ia.calculos.Pergunta
import com.example.financacelular.ia.calculos.Planejamento
import com.example.financacelular.ia.calculos.RespondedorDePerguntas
import com.example.financacelular.ia.calculos.TODO_O_HISTORICO
import com.example.financacelular.ia.calculos.TipoValor
import java.time.DayOfWeek
import java.time.YearMonth
import java.util.Locale

/**
 * Executa uma chamada do contrato 5. O resultado volta para o modelo como a [Fato.frase]; os itens são os números que a
 * resposta pode citar. Chamada sem argumento obrigatório não consulta nada.
 */
class FerramentasCinco(private val contrato: ContratoCinco) {

    fun nomes(dados: DadosDaConversa) = NomesDaPessoa(
        categorias(dados, TipoTransacao.DESPESA).map { it.nome },
        categorias(dados, TipoTransacao.RECEITA).map { it.nome },
        dados.cartoes.map { it.nome }.distinct(),
    )

    private fun categorias(dados: DadosDaConversa, tipo: TipoTransacao): List<Categoria> {
        val fatura = idDaCategoriaFatura(dados.categorias)
        return dados.categorias.filter { it.tipo == tipo && it.id != fatura }
    }

    fun executar(c: ChamadaCinco, dados: DadosDaConversa): Fato {
        contrato.problema(c, nomes(dados))?.let { return Fato(Intencao.PERGUNTAR, null, it, emptyList()) }
        val a = c.args
        val mes = mes(a["mes"], dados.mesAtual)
        fun categoria(tipo: TipoTransacao) = a["categoria"]?.let { nome -> categorias(dados, tipo).firstOrNull { it.nome == nome }?.id }
        val gasto = categoria(TipoTransacao.DESPESA)
        val cartao = a["cartao"]?.let { nome -> dados.cartoes.firstOrNull { it.nome == nome }?.id }
        val periodo = a["periodo"]
        return when (c.funcao) {
            "consultar" -> Consultas.consultar(consulta(a, cartao, dados), dados, MAX_LINHAS)
            "poupanca" ->
                if (periodo == TODO_O_HISTORICO) Analises.saldo(dados)
                else RespondedorDePerguntas.sobraNoPeriodo(periodo!!, dados)
            "atipicos" -> RespondedorDePerguntas.foraDoPadraoNoPeriodo(
                if (periodo == TODO_O_HISTORICO) "ultimos_60" else periodo ?: "atual", dados,
            )
            "explicar_mudanca" -> Analises.explicarMudanca(mes, gasto, dados)
            "fatura" -> Carteira.fatura(mes, cartao, dados)
            "cartoes" -> Carteira.cartoes(dados)
            "parcelas" -> Carteira.parcelas(dados)
            "divergencias" -> Carteira.divergencias(mes, gasto, dados)
            "projecao_mes" -> Analises.projecaoDoMes(dados)
            "resumo_do_mes" -> Analises.resumoDoMes(dados)
            "como_economizar" -> RespondedorDePerguntas.fato(
                Pergunta(Intencao.COMO_ECONOMIZAR, 1f, dados.mesAtual, null), dados.transacoes, dados.categorias,
                dados.recorrentes, dados.orcamentos, dados.recomendacoes, dados.atipicos, dados.hoje,
            )
            "orcamentos" -> Planejamento.orcamentos(mes, dados)
            "recorrentes" -> Planejamento.recorrentes(dados)
            "metas" -> Planejamento.metas(dados, MAX_LINHAS)
            "investimentos" -> Planejamento.investimentosDetalhados(dados)
            "agenda" -> Planejamento.agendaNoPeriodo(periodo, a["concluidos"] == "true", dados)
            "saldo" -> Analises.saldo(dados)
            "posso_gastar" -> Analises.possoGastar(centavos(a.getValue("valor")), gasto, dados)
            "simular" -> Analises.simular(gasto!!, a.getValue("percentual").toInt(), dados)
            "registrar_gasto" -> cartaoDeConfirmacao(a["valor"]?.let(::centavos))
            else -> Fato(Intencao.PERGUNTAR, null, "ERRO: função desconhecida", emptyList())
        }
    }

    /** Os argumentos de `consultar`, já validados, como a [Consulta] do app. */
    private fun consulta(a: Map<String, String>, cartao: Long?, dados: DadosDaConversa): Consulta {
        val nome = a["categoria"]
        val gastos = categorias(dados, TipoTransacao.DESPESA)
        val ganhos = categorias(dados, TipoTransacao.RECEITA)
        // categoria de ganho sem o tipo dito: a consulta é dos ganhos
        val receita = a["tipo"] == "receita" ||
            (a["tipo"] == null && nome != null && gastos.none { it.nome == nome } && ganhos.any { it.nome == nome })
        val daTela = if (receita) ganhos else gastos
        var categoria = nome?.let { n -> daTela.firstOrNull { it.nome == n }?.id }
        var texto = a["texto"]
        // o modelo às vezes procura o nome de uma categoria como texto ("lazer"): vale a categoria
        if (categoria == null && texto != null) {
            daTela.firstOrNull { Consultas.chave(it.nome) == Consultas.chave(texto!!) }?.let {
                categoria = it.id
                texto = null
            }
        }
        val periodo = a.getValue("periodo")
        val dia = a["dia"]?.toInt()
        // o fim em outro mês só vale quando o período de partida é um mês
        val ateMes = a["ate_mes"]?.let { mes(it, dados.mesAtual) }
            ?.takeIf { periodo == "atual" || periodo == "anterior" || runCatching { YearMonth.parse(periodo) }.isSuccess }
        return Consulta(
            tipo = if (receita) TipoTransacao.RECEITA else TipoTransacao.DESPESA,
            periodo = periodo,
            categoriaId = categoria,
            texto = texto,
            agrupar = a["agrupar"]?.let { Agrupamento.valueOf(it.uppercase(Locale.ROOT)) },
            medida = a["medida"]?.let { Medida.valueOf(it.uppercase(Locale.ROOT)) } ?: Medida.TOTAL,
            compararCom = a["comparar_com"],
            dia = dia,
            ateDia = a["ate_dia"]?.toInt()?.takeIf { dia != null || ateMes != null },
            ateMes = ateMes,
            diaSemana = a["dia_semana"]?.let { DayOfWeek.of(contrato.valores("dia_semana").indexOf(it) + 1) },
            pagamento = a["pagamento"]?.let { ContratoLlm.FORMAS.getValue(it) },
            cartaoId = cartao,
            acimaDe = a["acima"]?.let(::centavos),
            abaixoDe = a["abaixo"]?.let(::centavos),
        )
    }

    /** O cartão Registrar/Editar é desenhado pela tela; aqui o modelo só fica sabendo que nada foi gravado. */
    private fun cartaoDeConfirmacao(valor: Long?): Fato {
        val intencao = Intencao.POSSO_GASTAR
        if (valor == null) return Fato(intencao, null, "Cartão de confirmação na tela. Nada foi gravado ainda.", emptyList())
        val inteiro = formatarReaisInteiros(valor - valor % 100).removePrefix("R$ ")
        val escrito = if (valor % 100 == 0L) inteiro else "$inteiro,%02d".format(Locale.ROOT, valor % 100)
        return Fato(
            intencao, null, "Cartão de confirmação na tela, com R$ $escrito. Nada foi gravado ainda.",
            listOf(ItemDoFato(null, TipoValor.REAIS, escrito)),
        )
    }

    private fun centavos(v: String): Long = v.toBigDecimal().movePointRight(2).toLong()

    private fun mes(v: String?, atual: YearMonth): YearMonth = when (v) {
        null, "atual" -> atual
        "anterior" -> atual.minusMonths(1)
        "proximo" -> atual.plusMonths(1)
        else -> YearMonth.parse(v)
    }

    private companion object {
        const val MAX_LINHAS = 15
    }
}
