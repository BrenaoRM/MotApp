package com.example.financacelular.ia.conversa

import com.example.financacelular.dominio.modelo.AfazerEntity
import com.example.financacelular.dominio.modelo.CartaoEntity
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.DespesaRecorrente
import com.example.financacelular.dominio.modelo.FormaPagamento
import com.example.financacelular.dominio.modelo.InvestimentoEntity
import com.example.financacelular.dominio.modelo.Meta
import com.example.financacelular.dominio.modelo.Orcamento
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao
import com.example.financacelular.dominio.regras.anoMesDaCompraNoCartao
import com.example.financacelular.ia.GoldenIa
import com.example.financacelular.ia.calculos.AnaliseDoAssistente
import com.example.financacelular.ia.calculos.DadosDaConversa
import com.example.financacelular.ia.calculos.EstadoAssistente
import com.example.financacelular.ia.llm.paraJson
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import kotlin.random.Random

/**
 * Pessoas inventadas, uma por número: os dados, o resumo que o app montaria e uma tabela de chamadas prováveis já
 * executadas pelo próprio app. Nenhum dado real.
 */
object CenariosDeConversa {
    val PERFIS = listOf("estudante", "assalariado", "autonomo", "familia", "endividado", "poupador", "pouco_uso")

    private class Perfil(
        val renda: IntRange, val categorias: List<String>, val ganhos: List<String>, val cartoes: IntRange,
        val parcelas: IntRange, val metas: IntRange, val investimentos: IntRange, val porMes: IntRange,
        val meses: IntRange,
        /** Quanto do que ganha a pessoa gasta num mês, em %. */
        val gasta: IntRange,
    )

    private val perfis = mapOf(
        "estudante" to Perfil(1_100..2_600, listOf("Alimentação", "Transporte", "Lazer", "Delivery", "Estudos", "Assinaturas"),
            listOf("Salário", "Mesada"), 0..1, 0..2, 0..2, 0..1, 8..22, 3..9, 60..105),
        "assalariado" to Perfil(2_600..8_500, listOf("Alimentação", "Transporte", "Lazer", "Contas", "Saúde", "Moradia", "Vestuário"),
            listOf("Salário", "Freela"), 1..3, 0..4, 0..3, 0..3, 15..35, 5..14, 60..105),
        "autonomo" to Perfil(1_800..9_000, listOf("Material", "Transporte", "Casa", "Mercado", "Remédios", "Ferramentas"),
            listOf("Vendas", "Serviços", "Freela"), 0..2, 0..2, 0..2, 0..1, 14..30, 4..13, 55..110),
        "familia" to Perfil(5_500..16_000, listOf("Mercado", "Escola", "Moradia", "Contas", "Lazer", "Farmácia", "Carro", "Pet"),
            listOf("Salário", "Aluguel recebido"), 1..3, 1..5, 0..3, 0..3, 25..45, 6..14, 65..105),
        "endividado" to Perfil(1_500..4_500, listOf("Alimentação", "Transporte", "Contas", "Lazer", "Bebida", "Compras"),
            listOf("Salário"), 1..3, 2..6, 0..1, 0..0, 14..32, 3..10, 110..150),
        "poupador" to Perfil(3_500..12_000, listOf("Moradia", "Alimentação", "Estudos", "Lazer", "Saúde"),
            listOf("Salário", "Rendimentos"), 0..1, 0..1, 1..4, 2..6, 8..20, 8..14, 30..65),
        "pouco_uso" to Perfil(1_200..5_000, listOf("Alimentação", "Transporte", "Lazer", "Contas", "Outros"),
            listOf("Salário"), 0..1, 0..1, 0..1, 0..0, 1..6, 1..2, 10..60),
    )

    private val extras = listOf("Presentes", "Academia", "Viagem", "Beleza", "Doações", "Café & Cia", "🍔 Lanche", "Outros")
    private val lugares = mapOf(
        "Alimentação" to listOf("Padaria", "Mercado", "Restaurante", "iFood", "Feira", "Açaí"),
        "Mercado" to listOf("Mercado", "Atacadão", "Feira", "Açougue", "Hortifruti"),
        "Transporte" to listOf("Uber", "Gasolina", "Ônibus", "99", "Estacionamento"),
        "Lazer" to listOf("Cinema", "Show", "Bar", "Parque", "Streaming", "Jogo"),
        "Contas" to listOf("Conta de luz", "Conta de água", "Internet", "Celular"),
        "Saúde" to listOf("Farmácia", "Consulta", "Exame", "Dentista"),
        "Moradia" to listOf("Aluguel", "Condomínio", "IPTU", "Gás"),
        "Vestuário" to listOf("Roupas", "Tênis", "Shopee", "Amazon"),
    )
    private val genericos = listOf("Loja do bairro", "Compra online", "Papelaria", "Utilidades", "Serviço", "Mercado Livre")
    private val nomesDosCartoes = listOf("Nubank", "Inter", "Itaú", "C6", "Santander", "Caixa", "Bradesco", "Banco do Brasil")
    private val pessoas = listOf("Ana", "Bruno", "Carla", "Diego", "Elisa", "Felipe", "Júlia", "Marcos", "Célia", "Rafael", "Lia", "Pedro", "", "", "")
    private val nomesDeMeta = listOf("Viagem", "Notebook", "Reserva de emergência", "Moto", "Casamento", "Celular novo", "Entrada do apartamento", "Forno novo", "Carro")
    private val tiposDeInvestimento = listOf("Renda fixa" to listOf("CDB", "Tesouro Selic", "LCI", "Poupança"), "Ações" to listOf("PETR4", "ITUB4", "VALE3"), "Fundos" to listOf("Fundo DI", "FII Logística"), "Cripto" to listOf("Bitcoin"))
    private val afazeres = listOf("pagar a fatura", "pagar o condomínio", "ligar no banco", "renovar o seguro", "declarar o imposto", "cancelar assinatura", "pagar a luz", "levar o carro na revisão")
    private val textosDeGasto = listOf("lanche", "uber", "cinema", "farmácia", "mercado", "padaria", "gasolina", "netflix")

    /** Os dados da pessoa de número [numero]. */
    fun pessoa(numero: Int): DadosDaConversa =
        dados(Random(70_000 + numero), perfis.getValue(PERFIS[numero % PERFIS.size]))

    fun gerar(numero: Int, contrato: ContratoCinco): JSONObject {
        val nomeDoPerfil = PERFIS[numero % PERFIS.size]
        val dados = pessoa(numero)
        val rnd = Random(90_000 + numero)
        val ferramentas = FerramentasCinco(contrato)
        val nomes = ferramentas.nomes(dados)
        val tabela = JSONArray()
        for (c in chamadas(rnd, dados, nomes, contrato)) {
            if (contrato.problema(c, nomes) != null) continue
            val resultado = ferramentas.executar(c, dados)
            if ("Não entendi" in resultado.frase || "Ainda não sei" in resultado.frase) continue
            tabela.put(
                JSONObject().put("f", c.funcao).put("args", JSONObject(c.args as Map<*, *>)).put("ordem", JSONArray(c.args.keys.toList()))
                    .put("resultado", resultado.paraJson()),
            )
        }
        return JSONObject().put("id", numero).put("perfil", nomeDoPerfil).put("hoje", dados.hoje.toString())
            .put("mes_atual", dados.mesAtual.toString()).put("nome", dados.nome)
            .put(
                "nomes",
                JSONObject().put("gastos", JSONArray(nomes.gastos)).put("ganhos", JSONArray(nomes.ganhos))
                    .put("cartoes", JSONArray(nomes.cartoes)),
            )
            .put("resumo", ResumoParaIa.montar(dados).paraJson()).put("chamadas", tabela)
    }

    private fun IntRange.sorteado(rnd: Random) = rnd.nextInt(first, last + 1)

    private fun dados(rnd: Random, p: Perfil): DadosDaConversa {
        val atual = YearMonth.of(2026, 1).plusMonths(rnd.nextInt(0, 24).toLong())
        val hoje = atual.atDay(rnd.nextInt(1, atual.lengthOfMonth() + 1))
        val nomesDeGasto = (p.categorias.shuffled(rnd).take(rnd.nextInt(3, p.categorias.size + 1)) +
            extras.shuffled(rnd).take(rnd.nextInt(0, 3))).distinct()
        val despesas = nomesDeGasto.mapIndexed { i, n -> Categoria(i + 1L, n, TipoTransacao.DESPESA) }
        val ganhos = p.ganhos.take(rnd.nextInt(1, p.ganhos.size + 1)).mapIndexed { i, n -> Categoria(100L + i, n, TipoTransacao.RECEITA) }
        val categorias = despesas + ganhos + Categoria(200, "Fatura", TipoTransacao.DESPESA)
        val cartoes = nomesDosCartoes.shuffled(rnd).take(p.cartoes.sorteado(rnd)).mapIndexed { i, n ->
            val fecha = rnd.nextInt(1, 29)
            CartaoEntity(i + 1L, n, fecha, (fecha + 6) % 28 + 1)
        }
        val renda = p.renda.sorteado(rnd) * 100L
        // quem vive de vendas não tem salário fixo
        val ganhoFixo = p.ganhos.first() != "Vendas" && rnd.nextBoolean()
        val recorrentes = (0 until rnd.nextInt(if (ganhoFixo) 1 else 0, 6)).map {
            val receita = it == 0 && ganhoFixo
            val cartao = cartoes.takeIf { l -> l.isNotEmpty() && !receita && rnd.nextBoolean() }?.random(rnd)
            DespesaRecorrente(
                id = it + 1L,
                nome = if (receita) ganhos.first().nome else listOf("Netflix", "Spotify", "Academia", "Internet", "Plano de saúde", "Celular", "Google One").random(rnd),
                valorCentavos = if (receita) renda else rnd.nextLong(1_500, minOf(25_000L, renda / 20) + 1_600),
                categoriaId = if (receita) ganhos.first().id else despesas.random(rnd).id, diaDoMes = rnd.nextInt(1, 29),
                tipo = if (receita) TipoTransacao.RECEITA else TipoTransacao.DESPESA, cartaoId = cartao?.id,
                formaPagamento = if (cartao == null) FormaPagamento.DEBITO else FormaPagamento.CARTAO_CREDITO,
                dataCriacao = LocalDate.of(2020, 1, 1),
            )
        }.distinctBy { it.nome }
        var id = 0L
        val transacoes = ArrayList<Transacao>()
        val meses = p.meses.sorteado(rnd)
        // quanto cada categoria costuma pesar nos gastos, estável entre os meses
        val peso = despesas.associate { it.id to rnd.nextInt(2, 18) }
        val parcelados = if (cartoes.isEmpty()) emptyList() else (0 until p.parcelas.sorteado(rnd)).flatMap { n ->
            val total = rnd.nextInt(2, 13)
            val paga = rnd.nextInt(0, total)
            val cartao = cartoes.random(rnd)
            val c = despesas.random(rnd)
            val valor = rnd.nextLong(3_000, renda / 12 + 4_000)
            val nome = listOf("Celular", "Geladeira", "Sofá", "Notebook", "Passagens", "TV", "Curso", "Pneus", "Fone").random(rnd)
            (1..total).map { parcela ->
                val mes = atual.plusMonths((parcela - 1 - paga).toLong())
                Transacao(
                    id = ++id, valorCentavos = valor, data = mes.atDay(10), categoriaId = c.id, tipo = TipoTransacao.DESPESA,
                    descricao = "$nome ($parcela/$total)", formaPagamento = FormaPagamento.CARTAO_CREDITO, cartaoId = cartao.id,
                    anoMes = mes.toString(), numeroParcela = parcela, totalParcelas = total, grupoParcelamentoId = "p$n",
                )
            }
        }
        transacoes += parcelados
        for (atras in 0 until meses) {
            val mes = atual.minusMonths(atras.toLong())
            val dias = if (mes == YearMonth.from(hoje)) hoje.dayOfMonth else mes.lengthOfMonth()
            fun competencia(data: LocalDate, cartaoId: Long?) = cartoes.firstOrNull { it.id == cartaoId }
                ?.let { anoMesDaCompraNoCartao(data, it.diaFechamento) } ?: mes.toString()
            val fixos = recorrentes.filter { it.diaDoMes <= dias }.map { r ->
                val data = mes.atDay(r.diaDoMes)
                Transacao(
                    id = ++id, valorCentavos = r.valorCentavos, data = data, categoriaId = r.categoriaId, tipo = r.tipo,
                    descricao = r.nome, formaPagamento = if (r.cartaoId == null) FormaPagamento.DEBITO else FormaPagamento.CARTAO_CREDITO,
                    cartaoId = r.cartaoId, anoMes = competencia(data, r.cartaoId), recorrenteId = r.id,
                )
            }
            transacoes += fixos
            // o que sobra do orçamento do mês, depois do fixo e das parcelas, se divide pelas compras avulsas
            val doMes = renda * p.gasta.sorteado(rnd) / 100 * dias / mes.lengthOfMonth()
            val presos = fixos.filter { it.tipo == TipoTransacao.DESPESA }.sumOf { it.valorCentavos } +
                parcelados.filter { it.anoMes == mes.toString() }.sumOf { it.valorCentavos }
            val livre = maxOf(doMes - presos, doMes * 2 / 5)
            val compras = List(p.porMes.sorteado(rnd) * dias / mes.lengthOfMonth() + 1) {
                val c = despesas.random(rnd)
                c to peso.getValue(c.id) * rnd.nextInt(30, 171)
            }
            val soma = compras.sumOf { it.second }.toLong()
            for ((c, w) in compras) {
                val valor = (livre * w / soma).coerceIn(500L, renda / 5)
                val cartao = cartoes.takeIf { it.isNotEmpty() && rnd.nextInt(3) == 0 }?.random(rnd)
                val data = mes.atDay(rnd.nextInt(1, dias + 1))
                transacoes += Transacao(
                    id = ++id, valorCentavos = valor, data = data, categoriaId = c.id, tipo = TipoTransacao.DESPESA,
                    descricao = if (rnd.nextInt(10) < 8) (lugares[c.nome] ?: genericos).random(rnd) else null,
                    formaPagamento = when {
                        cartao != null -> FormaPagamento.CARTAO_CREDITO
                        rnd.nextInt(5) == 0 -> FormaPagamento.DINHEIRO
                        else -> FormaPagamento.DEBITO
                    },
                    cartaoId = cartao?.id, anoMes = competencia(data, cartao?.id),
                )
            }
            // o salário fixo já entrou; sem ele, uma entrada (ou várias, para quem vende) e às vezes um extra
            val soltos = if (ganhoFixo) ganhos.drop(1) else ganhos
            val entradas = if (ganhoFixo) (if (soltos.isNotEmpty() && rnd.nextInt(4) == 0) 1 else 0)
            else if (p.ganhos.first() == "Vendas") rnd.nextInt(2, 7) else 1
            repeat(entradas) { n ->
                val dia = if (ganhoFixo || entradas > 1) rnd.nextInt(1, 29) else rnd.nextInt(1, 11)
                if (dia <= dias) {
                    val g = soltos[if (n == 0) 0 else rnd.nextInt(soltos.size)]
                    val valor = if (ganhoFixo) renda * rnd.nextInt(5, 25) / 100 else renda / entradas * rnd.nextInt(80, 121) / 100
                    transacoes += Transacao(
                        id = ++id, valorCentavos = valor, data = mes.atDay(dia), categoriaId = g.id, tipo = TipoTransacao.RECEITA,
                        descricao = g.nome, anoMes = mes.toString(),
                    )
                }
            }
        }
        // faturas antigas pagas; o endividado deixa algumas em aberto
        for (atras in 1..meses + 6) for (c in cartoes) {
            if (p === perfis.getValue("endividado") && atras <= 2 && rnd.nextBoolean()) continue
            val mes = atual.minusMonths(atras.toLong())
            transacoes += Transacao(
                id = ++id, valorCentavos = 100, data = mes.atDay(1), categoriaId = 200, tipo = TipoTransacao.DESPESA,
                pagaFaturaDoCartaoId = c.id, anoMes = mes.toString(),
            )
        }
        val orcamentos = despesas.filter { rnd.nextInt(4) == 0 }.map {
            Orcamento(it.id, it.id, atual.minusMonths(rnd.nextInt(0, 5).toLong()).toString(), renda * rnd.nextInt(4, 20) / 100)
        }
        val metas = nomesDeMeta.shuffled(rnd).take(p.metas.sorteado(rnd)).mapIndexed { i, n ->
            val alvo = rnd.nextLong(8, 400) * 10_000
            Meta(i + 1L, n, alvo, if (rnd.nextInt(10) == 0) alvo else alvo * rnd.nextInt(0, 95) / 100)
        }
        val investimentos = List(p.investimentos.sorteado(rnd)) {
            val (tipo, nomes) = tiposDeInvestimento.random(rnd)
            val data = atual.minusMonths(rnd.nextInt(0, 12).toLong()).atDay(rnd.nextInt(1, 28)).coerceAtMost(hoje)
            InvestimentoEntity(it + 1L, nomes.random(rnd), tipo, rnd.nextLong(2, 150) * 10_000, data)
        }
        val tarefas = afazeres.shuffled(rnd).take(rnd.nextInt(0, 4)).mapIndexed { i, titulo ->
            AfazerEntity(i + 1L, hoje.plusDays(rnd.nextInt(-8, 15).toLong()), titulo, concluido = rnd.nextInt(4) == 0)
        }
        // o mês aberto é o de hoje; às vezes a pessoa está olhando o anterior
        val aberto = if (rnd.nextInt(12) == 0 && meses > 1) atual.minusMonths(1) else atual
        val analise = AnaliseDoAssistente.analisar(
            transacoes, categorias, recorrentes, orcamentos, emptySet(), aberto, hoje,
        )
        return DadosDaConversa(
            transacoes, categorias, recorrentes, orcamentos,
            (analise.estado as? EstadoAssistente.Pronto)?.recomendacoes.orEmpty(), analise.atipicos, aberto, hoje, cartoes,
            metas, investimentos, tarefas, pessoas.random(rnd),
        )
    }

    /** Chamadas prováveis para os dados da pessoa, com os parâmetros na ordem do contrato. */
    private fun chamadas(rnd: Random, d: DadosDaConversa, nomes: NomesDaPessoa, contrato: ContratoCinco): List<ChamadaCinco> {
        val mes = d.mesAtual
        val saida = ArrayList<ChamadaCinco>()
        fun c(funcao: String, vararg args: Pair<String, String?>) {
            val dados = args.mapNotNull { (k, v) -> v?.let { k to it } }.toMap()
            val ordem = contrato.ordemDosParametros(funcao)
            saida += ChamadaCinco(funcao, ordem.filter { it in dados }.associateWith { dados.getValue(it) })
        }
        fun gasto() = nomes.gastos.random(rnd)
        fun cartao() = nomes.cartoes.randomOrNull(rnd)
        fun passado() = mes.minusMonths(rnd.nextInt(1, 6).toLong()).toString()
        fun periodo() = listOf("atual", "atual", "anterior", "anterior", "ultimos_3", "ultimos_6", "ano", passado(), passado()).random(rnd)

        c("consultar", "periodo" to "atual")
        c("consultar", "periodo" to "anterior")
        repeat(5) { c("consultar", "periodo" to periodo(), "categoria" to gasto()) }
        repeat(3) { c("consultar", "periodo" to periodo(), "agrupar" to "categoria") }
        repeat(2) { c("consultar", "periodo" to periodo(), "medida" to "maior") }
        c("consultar", "periodo" to periodo(), "categoria" to gasto(), "agrupar" to "nome")
        c("consultar", "periodo" to periodo(), "agrupar" to "lancamento", "medida" to "maior")
        repeat(3) { c("consultar", "periodo" to periodo(), "texto" to textosDeGasto.random(rnd)) }
        c("consultar", "periodo" to "ultimos_6", "categoria" to gasto(), "medida" to "media")
        c("consultar", "periodo" to "ultimos_6", "agrupar" to "mes")
        c("consultar", "periodo" to "atual", "comparar_com" to "anterior")
        c("consultar", "periodo" to "anterior", "categoria" to gasto(), "comparar_com" to passado())
        c("consultar", "periodo" to periodo(), "medida" to "quantidade", "categoria" to gasto())
        c("consultar", "periodo" to periodo(), "pagamento" to listOf("debito", "credito", "dinheiro").random(rnd))
        c("consultar", "periodo" to periodo(), "cartao" to cartao())
        c("consultar", "periodo" to periodo(), "tipo" to "receita")
        c("consultar", "periodo" to periodo(), "categoria" to nomes.ganhos.randomOrNull(rnd))
        c("consultar", "periodo" to "atual", "dia" to rnd.nextInt(1, 15).toString(), "ate_dia" to rnd.nextInt(15, 29).toString())
        c("consultar", "periodo" to periodo(), "dia_semana" to listOf("segunda", "sexta", "sabado", "domingo").random(rnd))
        c("consultar", "periodo" to "tudo", "categoria" to gasto())
        c("consultar", "periodo" to periodo(), "acima" to (rnd.nextInt(1, 30) * 10).toString())
        c("consultar", "periodo" to listOf("hoje", "ontem", "semana", "semana_anterior").random(rnd))
        c("poupanca", "periodo" to "atual")
        c("poupanca", "periodo" to periodo())
        c("atipicos")
        c("atipicos", "periodo" to "ultimos_3")
        c("explicar_mudanca")
        c("explicar_mudanca", "mes" to "anterior")
        c("explicar_mudanca", "categoria" to gasto())
        for (n in nomes.cartoes) {
            c("fatura", "cartao" to n)
            c("fatura", "cartao" to n, "mes" to listOf("proximo", "anterior").random(rnd))
        }
        if (nomes.cartoes.size <= 1) c("fatura")
        c("cartoes")
        c("parcelas")
        c("divergencias")
        c("divergencias", "mes" to "anterior")
        c("projecao_mes")
        c("resumo_do_mes")
        c("como_economizar")
        c("orcamentos")
        c("orcamentos", "mes" to "anterior")
        c("recorrentes")
        c("metas")
        c("investimentos")
        c("agenda")
        c("agenda", "periodo" to "semana")
        c("agenda", "periodo" to "atual", "concluidos" to "true")
        c("saldo")
        repeat(3) { c("posso_gastar", "valor" to (rnd.nextInt(1, 150) * 10).toString(), "categoria" to if (rnd.nextBoolean()) gasto() else null) }
        repeat(3) { c("simular", "categoria" to gasto(), "percentual" to listOf("10", "15", "20", "30", "50").random(rnd)) }
        repeat(5) {
            val categoria = gasto()
            val reais = rnd.nextInt(5, 400)
            c(
                "registrar_gasto", "valor" to if (rnd.nextInt(4) == 0) "$reais.90" else reais.toString(),
                "descricao" to (lugares[categoria] ?: genericos).random(rnd).lowercase(),
                "categoria" to categoria, "data" to listOf(null, null, "hoje", "ontem").random(rnd),
            )
        }
        return saida.distinct()
    }
}

/** Só roda com `-Dexportar.cenarios=<saida.jsonl>` (caminho relativo a `app/`); `-Dexportar.quantos=N` (padrão 1500). */
class ExportarCenariosDeConversa {
    @Test fun exportar() {
        val saida = System.getProperty("exportar.cenarios").orEmpty()
        assumeTrue("sem -Dexportar.cenarios", saida.isNotBlank())
        val contrato = ContratoCinco(GoldenIa.asset("llm/contrato5.json").readText(Charsets.UTF_8))
        val quantos = System.getProperty("exportar.quantos")?.toInt() ?: 1_500
        val arquivo = File(saida).also { it.absoluteFile.parentFile.mkdirs() }
        arquivo.bufferedWriter(Charsets.UTF_8).use { w ->
            repeat(quantos) {
                w.write(CenariosDeConversa.gerar(it, contrato).toString())
                w.newLine()
            }
        }
    }
}
