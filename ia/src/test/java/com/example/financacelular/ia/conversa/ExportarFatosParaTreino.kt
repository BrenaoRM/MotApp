package com.example.financacelular.ia.conversa

import com.example.financacelular.dominio.modelo.CartaoEntity
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.DespesaRecorrente
import com.example.financacelular.dominio.modelo.FormaPagamento
import com.example.financacelular.dominio.modelo.Orcamento
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao
import com.example.financacelular.ia.GoldenIa
import com.example.financacelular.ia.calculos.Atipico
import com.example.financacelular.ia.calculos.CodigoRecomendacao
import com.example.financacelular.ia.calculos.Consultas
import com.example.financacelular.ia.calculos.DadosDaConversa
import com.example.financacelular.ia.calculos.MotivoAtipico
import com.example.financacelular.ia.calculos.Recomendacao
import com.example.financacelular.ia.calculos.Severidade
import com.example.financacelular.ia.llm.MotorDeTexto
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
 * Gera os fatos que treinam o LLM (MotApp-treino). Só roda com `-Dexportar.fatos=<saida.jsonl>` (caminho relativo a `app/`);
 * sem a propriedade fica de fora (Assume), para a suíte normal não pagar o custo. Cada linha leva a `chamada` do plano,
 * lida e executada pelo mesmo código do app.
 */
class ExportarFatosParaTreino {
    private val padrao = listOf("Alimentação", "Transporte", "Lazer", "Contas", "Outros")
    private val inventadas = listOf(
        "Mercado", "Saúde", "Pet \"Rex\"", "🍔 Lanche", "Educação", "Academia", "Viagem", "Casa", "Farmácia", "Café & Cia",
        "Streaming", "Presentes", "Carro 2", "Roupas", "Comida", "Compras",
    )
    private val lugares = listOf(
        "Padaria", "Posto Shell", "Cinema", "Uber", "UBER *Trip", "Farmácia Pague Menos", "Amazon", "iFood", "Show 2026",
        "Robô Aspirador", "Starbucks", "Netflix", "Spotify", "Shopee", "Mercado Livre", "Pizza do Zé", "Açaí", "Pão",
        "Gasolina", "Aluguel", "Barbearia", "Ração", "Tênis", "Cabo USB", "Sorvete", "Conta de luz",
    )
    private val nomesDeGasto = listOf(
        "uber", "ifood", "netflix", "spotify", "amazon", "padaria", "posto", "gasolina", "farmácia", "pizza", "cinema",
        "shopee", "starbucks", "mercado livre", "açaí", "aluguel", "barbearia", "ração", "sorvete",
    )
    private val assinaturasNomes = listOf("Netflix", "Spotify", "Academia", "Google One", "Disney+", "Internet")
    private val titulos = listOf(
        "Você está guardando %d%% da renda", "Você gasta %d%% a mais do que ganha", "Reduza gastos com delivery",
        "Revise suas assinaturas",
    )

    private val nomesDosCartoes = listOf("Inter", "Nubank", "Itaú", "C6", "Santander", "Caixa")

    private object SemMotor : MotorDeTexto {
        override suspend fun gerar(prompt: String, gramatica: String?, maxTokens: Int, prefixo: String, aoPedaco: (String) -> Unit) = ""
        override fun liberar() = Unit
    }

    @Test
    fun exportar() {
        val saida = System.getProperty("exportar.fatos").orEmpty()
        assumeTrue("sem -Dexportar.fatos", saida.isNotBlank())
        val contrato = ContratoLlm(GoldenIa.asset("llm/contrato.json").readText(Charsets.UTF_8))
        val assistente = AssistenteLlm(SemMotor, contrato, 1_000)
        val rnd = Random(300)
        val atual = YearMonth.of(2026, 11)
        val arquivo = File(saida).also { it.absoluteFile.parentFile.mkdirs() }
        arquivo.bufferedWriter(Charsets.UTF_8).use { w ->
            repeat(400) { _ ->
                val hoje = atual.atDay(rnd.nextInt(2, 29))
                var proximoId = 1L
                val nomes = (padrao + inventadas.shuffled(rnd).take(4)).shuffled(rnd).take(rnd.nextInt(3, 9))
                val cartoes = nomesDosCartoes.shuffled(rnd).take(rnd.nextInt(1, 4))
                    .mapIndexed { i, n -> CartaoEntity(i + 1L, n, 25, 5) }
                val despesas = nomes.mapIndexed { i, n -> Categoria(i + 1L, n, TipoTransacao.DESPESA) }
                val categorias = despesas + Categoria(100, "Salário", TipoTransacao.RECEITA)
                val pesos = despesas.associate { it.id to rnd.nextInt(20, 1500) }
                val transacoes = (0..13).flatMap { atras ->
                    val mes = atual.minusMonths(atras.toLong())
                    val dias = if (mes == atual) hoje.dayOfMonth else mes.lengthOfMonth()
                    val gastos = List(rnd.nextInt(2, 25)) {
                        val c = despesas.random(rnd)
                        val credito = rnd.nextInt(4) == 0
                        Transacao(
                            id = proximoId++, valorCentavos = rnd.nextLong(500, pesos.getValue(c.id) * 100L),
                            data = mes.atDay(rnd.nextInt(1, dias + 1)), categoriaId = c.id, tipo = TipoTransacao.DESPESA,
                            descricao = if (rnd.nextInt(10) < 7) lugares.random(rnd) else null,
                            formaPagamento = if (credito) FormaPagamento.CARTAO_CREDITO else FormaPagamento.entries.take(2).random(rnd),
                            cartaoId = if (credito) cartoes.random(rnd).id else null,
                        )
                    }
                    val entradas = List(rnd.nextInt(0, 3)) {
                        Transacao(
                            id = proximoId++, valorCentavos = rnd.nextLong(100_000, 800_000), data = mes.atDay(1),
                            categoriaId = 100, tipo = TipoTransacao.RECEITA, descricao = if (rnd.nextBoolean()) "Salário" else null,
                        )
                    }
                    gastos + entradas
                }
                val orcamentos = despesas.filter { rnd.nextInt(3) == 0 }.map {
                    Orcamento(it.id, it.id, atual.minusMonths(5).toString(), rnd.nextLong(20_000, 150_000))
                }
                val recorrentes = List(rnd.nextInt(0, 6)) {
                    DespesaRecorrente(
                        id = it + 1L, nome = assinaturasNomes.random(rnd), valorCentavos = rnd.nextLong(1_500, 15_000),
                        categoriaId = despesas.random(rnd).id, diaDoMes = rnd.nextInt(1, 29),
                        dataCriacao = LocalDate.of(2020, 1, 1),
                    )
                }
                val atipicos = transacoes.filter { it.tipo == TipoTransacao.DESPESA }.shuffled(rnd).take(rnd.nextInt(0, 5)).map {
                    Atipico(
                        it.id, rnd.nextDouble(1.0, 5.0), MotivoAtipico.entries.random(rnd), it.valorCentavos,
                        if (rnd.nextBoolean()) it.valorCentavos / 3 else null,
                    )
                }
                val recomendacoes = titulos.shuffled(rnd).take(rnd.nextInt(0, 4)).map {
                    Recomendacao(
                        CodigoRecomendacao.POUPANCA_BAIXA, Severidade.MEDIA, if ('%' in it) it.format(rnd.nextInt(1, 60)) else it,
                        "", "", 0, null,
                    )
                }
                // as faturas dos meses passados pagas, para as compras no crédito deles contarem
                val pagamentos = (1..13).flatMap { atras ->
                    cartoes.map { c ->
                        Transacao(
                            id = proximoId++, valorCentavos = 100, data = atual.minusMonths(atras.toLong()).atDay(1),
                            categoriaId = 100, tipo = TipoTransacao.DESPESA, cartaoId = null, pagaFaturaDoCartaoId = c.id,
                            anoMes = atual.minusMonths(atras.toLong()).toString(),
                        )
                    }
                }
                val dados = DadosDaConversa(
                    transacoes + pagamentos, categorias, recorrentes, orcamentos, recomendacoes, atipicos, atual, hoje, cartoes,
                )
                val cartaoPorNome = cartoes.associate { it.id to it.nome }
                val porNome = despesas.associate { it.id to it.nome }
                val chamadas = List(18) { consultar(rnd, nomes) } + List(10) { recorte(rnd, nomes, cartoes.map { it.nome }) } + List(3) { mudanca(rnd, nomes) } +
                    List(3) { possoGastar(rnd, nomes) } + chamada("projecao_mes") + chamada("resumo_do_mes") +
                    listOf("orcamento_restante", "assinaturas", "poupanca", "atipicos", "como_economizar").flatMap { f ->
                        List(2) { simples(rnd, f, nomes) }
                    }
                chamadas.forEach { c ->
                    val lida = contrato.lerPlano("{\"chamadas\":[$c]}", atual, porNome, cartaoPorNome)!!.single()
                    val fato = assistente.executar(lida, dados)
                    val extras = lida.consulta?.let { Consultas.contexto(it, dados) }.orEmpty()
                    val linha = fato.paraJson().put("chamada", JSONObject(c.toString()))
                    if (extras.isNotEmpty()) linha.put("contexto", JSONArray(extras.map { it.paraJson() }))
                    w.write(linha.toString())
                    w.newLine()
                }
            }
        }
    }

    // ---------------------------------------------------------------- chamadas sorteadas (as variantes de gerar_planos)

    private fun chamada(f: String) = JSONObject().put("f", f)

    private fun mes(rnd: Random): String? = when (rnd.nextInt(10)) {
        in 0..5 -> null
        in 6..7 -> "anterior"
        else -> YearMonth.of(2026, 11).minusMonths(rnd.nextInt(1, 6).toLong()).toString()
    }

    private fun periodo(rnd: Random): String? = when (rnd.nextInt(10)) {
        in 0..3 -> null
        4 -> "anterior"
        5 -> listOf("hoje", "ontem", "semana", "semana_anterior").random(rnd)
        6 -> listOf("ultimos_3", "ultimos_6", "ultimos_12").random(rnd)
        7 -> listOf("ano", "ano_anterior").random(rnd)
        else -> YearMonth.of(2026, 11).minusMonths(rnd.nextInt(1, 11).toLong()).toString()
    }

    private fun consultar(rnd: Random, categorias: List<String>): JSONObject {
        val v = listOf(
            "total", "cat", "categorias", "maior", "maior_cat", "nomes", "nomes_cat", "texto", "texto_vezes", "quantidade",
            "quantidade_cat", "media", "media_cat", "menor", "dia", "mes", "pagamento", "receita", "comparar_texto",
            "comparar_ano", "comparar_receita",
        ).random(rnd)
        var quando = periodo(rnd)
        var comparar: String? = null
        val c = chamada("consultar")
        val agrupar = when (v) {
            "categorias" -> "categoria"
            "nomes", "nomes_cat" -> "nome"
            "dia", "mes", "pagamento" -> v
            else -> null
        }
        val medida = when {
            v.startsWith("maior") -> "maior"
            v == "menor" -> "menor"
            v.startsWith("media") -> "media"
            v.startsWith("quantidade") || v == "texto_vezes" -> "quantidade"
            else -> null
        }
        if (v == "mes") quando = listOf("ano", "ultimos_3", "ultimos_6", "ultimos_12").random(rnd)
        if (v.startsWith("media")) quando = "ultimos_6"
        if (v == "comparar_texto" || v == "comparar_receita") {
            quando = null
            comparar = "anterior"
        }
        if (v == "comparar_ano") {
            quando = "ano"
            comparar = "ano_anterior"
        }
        // a ordem das chaves é a do contrato
        if (v == "receita" || v == "comparar_receita") c.put("tipo", "receita")
        quando?.let { c.put("periodo", it) }
        if (v == "cat" || v.endsWith("_cat")) c.put("categoria", categorias.random(rnd))
        if (v.startsWith("texto") || v == "comparar_texto") c.put("texto", nomesDeGasto.random(rnd))
        agrupar?.let { c.put("agrupar", it) }
        medida?.let { c.put("medida", it) }
        comparar?.let { c.put("comparar_com", it) }
        return c
    }

    /** Os recortes do contrato 4, com as chaves na ordem do contrato. */
    private fun recorte(rnd: Random, categorias: List<String>, cartoes: List<String>): JSONObject {
        val c = chamada("consultar")
        val v = rnd.nextInt(10)
        if (v >= 8) {
            // entre meses: 8 inteiros, 9 de um dia a outro
            val atual = YearMonth.of(2026, 11)
            val inicio = rnd.nextInt(1, 6)
            c.put("periodo", atual.minusMonths(inicio.toLong()).toString())
            if (v == 9) c.put("dia", rnd.nextInt(1, 28))
            val fim = rnd.nextInt(0, inicio)
            c.put("ate_mes", if (fim == 0) "atual" else atual.minusMonths(fim.toLong()).toString())
            if (v == 9) c.put("ate_dia", rnd.nextInt(1, 28))
        } else if (v < 2) {
            if (rnd.nextBoolean()) c.put("periodo", "anterior")
            val dia = rnd.nextInt(1, 20)
            c.put("dia", dia)
            if (v == 1) c.put("ate_dia", dia + rnd.nextInt(2, 10))
        } else {
            periodo(rnd)?.let { c.put("periodo", it) }
        }
        if (v == 2) c.put("dia_semana", listOf("segunda", "sexta", "sabado", "domingo").random(rnd))
        if (rnd.nextInt(4) == 0) c.put("categoria", categorias.random(rnd))
        if (v == 3) c.put("pagamento", listOf("debito", "credito", "dinheiro").random(rnd))
        if (v == 4) c.put("cartao", cartoes.random(rnd))
        if (v == 5) c.put(if (rnd.nextBoolean()) "acima" else "abaixo", rnd.nextInt(2, 40) * 10)
        if (v == 6) c.put("agrupar", "lancamento")
        if (v == 7) c.put("agrupar", "dia_semana")
        return c
    }

    private fun mudanca(rnd: Random, categorias: List<String>): JSONObject {
        val c = chamada("explicar_mudanca")
        mes(rnd)?.let { c.put("mes", it) }
        if (rnd.nextInt(3) == 0) c.put("categoria", categorias.random(rnd))
        return c
    }

    private fun possoGastar(rnd: Random, categorias: List<String>): JSONObject {
        val c = chamada("posso_gastar").put("valor", if (rnd.nextInt(3) == 0) rnd.nextInt(15, 300) * 10 else rnd.nextInt(5, 150))
        if (rnd.nextInt(3) == 0) c.put("categoria", categorias.random(rnd))
        return c
    }

    private fun simples(rnd: Random, f: String, categorias: List<String>): JSONObject {
        val c = chamada(f)
        if (f == "orcamento_restante") mes(rnd)?.let { c.put("mes", it) }
        if (f == "poupanca" || f == "atipicos") periodo(rnd)?.let { c.put("periodo", it) }
        if (f == "orcamento_restante" && rnd.nextBoolean()) c.put("categoria", categorias.random(rnd))
        return c
    }
}
