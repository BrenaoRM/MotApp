package com.example.financacelular.ia.conversa

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/** Os casos reais do teste em 2026-12-02 (mês aberto: dezembro); o modelo errava o ano, o resumo e a fonte de ganho. */
class AjustesCincoTest {
    private val hoje = LocalDate.of(2026, 12, 2)
    private val ordem = { _: String -> listOf("periodo", "mes", "tipo", "dia", "ate_mes", "ate_dia", "categoria", "agrupar", "medida", "comparar_com") }

    private fun chamada(funcao: String, vararg args: Pair<String, String>) = ChamadaCinco(funcao, linkedMapOf(*args))
    private fun ajustar(pergunta: String, vararg c: ChamadaCinco) = ajustarChamadasCinco(pergunta, c.toList(), hoje, ordem)

    @Test
    fun `mes dito pelo nome ganha o ano da pessoa e nao o que o modelo sabe de cor`() {
        val r = ajustar(
            "Quanto eu gastei com Viagem em novembro?",
            chamada("consultar", "periodo" to "2025-11", "categoria" to "Viagem"),
        )
        assertEquals("2026-11", r.single().args["periodo"])
    }

    @Test
    fun `o mes dito e o mais recente ja passado, dezembro em dezembro e deste ano, e em fevereiro e do ano passado`() {
        assertEquals(
            "2026-12",
            ajustar("e dezembro?", chamada("consultar", "periodo" to "2025-12")).single().args["periodo"],
        )
        val emFevereiro = ajustarChamadasCinco(
            "e dezembro?", listOf(chamada("consultar", "periodo" to "2026-12")), LocalDate.of(2026, 2, 10), ordem,
        )
        assertEquals("2025-12", emFevereiro.single().args["periodo"])
    }

    @Test
    fun `ano dito na pergunta e respeitado`() {
        val r = ajustar("gastos de novembro de 2025", chamada("consultar", "periodo" to "2026-11"))
        assertEquals("2025-11", r.single().args["periodo"])
    }

    @Test
    fun `mes dito pelo nome vale mais que o mes relativo ao aberto`() {
        val r = ajustar("Como fechou meu resumo de outubro?", chamada("poupanca", "periodo" to "anterior"))
        assertEquals("2026-10", r.single().args["periodo"])
    }

    @Test
    fun `relativo com nome de mes na pergunta fica como veio`() {
        val r = ajustar("gastei mais em outubro ou no mes passado?", chamada("poupanca", "periodo" to "anterior"))
        assertEquals("anterior", r.single().args["periodo"])
    }

    @Test
    fun `resumo de outubro vira saldo e categorias de outubro`() {
        val r = ajustar("Como fechou meu resumo financeiro de outubro?", chamada("resumo_do_mes"))
        assertEquals(listOf("poupanca", "consultar"), r.map { it.funcao })
        assertEquals("2026-10", r[0].args["periodo"])
        assertEquals(mapOf("periodo" to "2026-10", "agrupar" to "categoria"), r[1].args.toMap())
    }

    @Test
    fun `resumo do mes passado usa o mes anterior ao aberto`() {
        val r = ajustar("Resumo total do mês passado", chamada("resumo_do_mes"))
        assertEquals("anterior", r[0].args["periodo"])
    }

    @Test
    fun `resumo deste mes fica como veio`() {
        val c = chamada("resumo_do_mes")
        assertEquals(listOf(c), ajustar("Resumo total desse mês", c))
    }

    @Test
    fun `maior fonte de ganho soma por categoria e traz o maior lancamento de complemento`() {
        val r = ajustar(
            "Qual foi minha maior fonte de ganho em outubro?",
            chamada("consultar", "periodo" to "2026-10", "tipo" to "receita", "medida" to "maior"),
        )
        assertEquals(2, r.size)
        assertEquals("categoria", r[0].args["agrupar"])
        assertEquals(null, r[0].args["medida"])
        assertEquals(null, r[1].args["agrupar"])
        assertEquals("maior", r[1].args["medida"])
        assertEquals("receita", r[1].args["tipo"])
    }

    @Test
    fun `maior gasto continua sendo um lancamento so`() {
        val c = chamada("consultar", "periodo" to "anterior", "medida" to "maior")
        assertEquals(listOf(c), ajustar("Qual foi meu maior gasto no mês passado", c))
    }

    @Test
    fun `gastei mais ou menos do que ganhei cruza receitas e despesas`() {
        val r = ajustar(
            "Gastei mais ou menos do que ganhei em novembro?",
            chamada("consultar", "periodo" to "2026-11", "tipo" to "receita"),
        )
        assertEquals(listOf("poupanca"), r.map { it.funcao })
        assertEquals("2026-11", r.single().args["periodo"])
    }

    @Test
    fun `balanco ja respondido com poupanca nao muda`() {
        val c = chamada("poupanca", "periodo" to "2026-11")
        assertEquals(listOf(c), ajustar("Gastei mais do que ganhei em novembro?", c))
    }

    @Test
    fun `args saem na ordem do contrato`() {
        val r = ajustar("e em novembro?", chamada("consultar", "categoria" to "Viagem", "periodo" to "2025-11"))
        assertEquals(listOf("periodo", "categoria"), r.single().args.keys.toList())
    }

    @Test
    fun `onde mais ganhei tira a categoria inventada e marca receita`() {
        val r = ajustar("Onde eu mais ganhei dinheiro?", chamada("consultar", "categoria" to "Freela"))
        assertEquals(mapOf("tipo" to "receita", "agrupar" to "categoria"), r.single().args.toMap())
    }

    @Test
    fun `qual categoria gastei mais agrupa por categoria`() {
        val r = ajustar(
            "Qual categoria eu tenho gastado mais nos dois últimos meses?",
            chamada("consultar", "periodo" to "ultimos_2", "agrupar" to "lancamento"),
        )
        assertEquals("categoria", r.first().args["agrupar"])
    }

    @Test
    fun `dois meses citados viram duas chamadas`() {
        val r = ajustar("Quais foram os gastos imprevistos em outubro e setembro?", chamada("atipicos", "periodo" to "2026-09"))
        assertEquals(listOf("2026-09", "2026-10"), r.map { it.args["periodo"] }.sortedBy { it.toString() })
        assertEquals(2, r.size)
    }

    @Test
    fun `gastos de dois meses viram uma consulta por mes`() {
        val r = ajustar(
            "Quero saber os gastos de outubro e novembro",
            chamada("consultar", "periodo" to "2026-10", "tipo" to "despesa", "agrupar" to "categoria"),
        )
        assertEquals(setOf("2026-10", "2026-11"), r.map { it.args["periodo"] }.toSet())
        assertEquals(2, r.size)
    }

    @Test
    fun `em qual mes gastei mais entre dois meses agrupa por mes`() {
        val r = ajustar(
            "Em qual mês eu gastei mais: outubro ou novembro?",
            chamada("consultar", "periodo" to "2026-10", "comparar_com" to "anterior"),
        )
        assertEquals(mapOf("periodo" to "2026-10", "ate_mes" to "2026-11", "agrupar" to "mes"), r.single().args.toMap())
    }

    @Test
    fun `fatura deste mes e do mes passado vira duas faturas`() {
        val r = ajustar("como esta a minha fatura desse mês e do mês passado", chamada("fatura", "mes" to "anterior"))
        assertEquals(setOf("atual", "anterior"), r.map { it.args["mes"] }.toSet())
    }

    @Test
    fun `soma das faturas consultada como gastos vira duas faturas`() {
        val r = ajustar(
            "Qual a soma das minhas faturas de novembro e dezembro?",
            chamada("consultar", "periodo" to "2026-11"), chamada("consultar", "periodo" to "2026-12"),
        )
        assertEquals(listOf("fatura", "fatura"), r.map { it.funcao })
        assertEquals(listOf("2026-11", "2026-12"), r.map { it.args["mes"] })
    }

    @Test
    fun `consulta com filtro nao vira fatura`() {
        val r = ajustar("quanto gastei com fatura de luz", chamada("consultar", "periodo" to "atual", "texto" to "luz"))
        assertEquals("consultar", r.single().funcao)
    }

    @Test
    fun `chamada repetida some`() {
        val r = ajustar("esse saldo desde o começo tá igual ao do mês passado?", chamada("saldo"), chamada("saldo"))
        assertEquals(1, r.size)
    }

    @Test
    fun `em qual mes ganhei mais agrupa por mes no periodo longo`() {
        val r = ajustar(
            "Em qual mês de todo o período existente eu ganhei mais dinheiro?",
            chamada("consultar", "periodo" to "tudo", "tipo" to "receita", "medida" to "maior"),
        )
        assertEquals(mapOf("periodo" to "tudo", "tipo" to "receita", "agrupar" to "mes"), r.single().args.toMap())
    }

    @Test
    fun `em qual mes num mes so nao muda`() {
        val r = ajustar("qual mês foi o maior", chamada("consultar", "periodo" to "atual", "medida" to "maior"))
        assertEquals("maior", r.single().args["medida"])
    }

    @Test
    fun `intervalo de outubro a novembro e uma consulta so com ate_mes`() {
        val r = ajustar(
            "Quais os maiores gastos entre o periodo de 1 de outubro a 30 de novembro",
            chamada("consultar", "periodo" to "2026-10", "medida" to "maior"),
            chamada("consultar", "periodo" to "2026-11", "medida" to "maior"),
        )
        assertEquals(mapOf("periodo" to "2026-10", "ate_mes" to "2026-11", "medida" to "maior"), r.single().args.toMap())
    }

    @Test
    fun `intervalo com dia no meio do mes leva dia e ate_dia`() {
        val r = ajustar("gastos de 5 de outubro a 20 de novembro", chamada("consultar", "periodo" to "2026-10"))
        assertEquals(mapOf("periodo" to "2026-10", "ate_mes" to "2026-11", "dia" to "5", "ate_dia" to "20"), r.single().args.toMap())
    }

    @Test
    fun `dois meses sem marca de intervalo continuam duas consultas`() {
        val r = ajustar("gastos de outubro e novembro", chamada("consultar", "periodo" to "2026-10"))
        assertEquals(listOf("2026-10", "2026-11"), r.map { it.args["periodo"] })
    }

    @Test
    fun `diferenca entre os dois meses vira uma consulta comparada`() {
        val r = ajustar(
            "Qual a diferença em reais entre os dois meses?",
            chamada("consultar", "periodo" to "2026-10", "tipo" to "receita"),
            chamada("consultar", "periodo" to "2026-11", "tipo" to "receita"),
        )
        assertEquals(
            mapOf("periodo" to "2026-11", "tipo" to "receita", "comparar_com" to "2026-10"), r.single().args.toMap(),
        )
    }

    @Test
    fun `tipo receita da pergunta anterior vale numa fala curta sem gasto nem ganho`() {
        val antes = listOf(listOf(chamada("consultar", "periodo" to "2026-10", "tipo" to "receita")))
        val r = ajustarChamadasCinco("e em novembro?", listOf(chamada("consultar", "periodo" to "2026-11")), hoje, ordem, antes)
        assertEquals("receita", r.single().args["tipo"])
        val gastos = ajustarChamadasCinco("agora os gastos", listOf(chamada("consultar", "periodo" to "2026-10")), hoje, ordem, antes)
        assertEquals(null, gastos.single().args["tipo"])
        val categoria = ajustarChamadasCinco(
            "e de transporte?", listOf(chamada("consultar", "periodo" to "2026-10", "categoria" to "Transporte")), hoje, ordem, antes,
        )
        assertEquals(null, categoria.single().args["tipo"])
    }

    @Test
    fun `quanto entrou e ganho, nao pagamento em dinheiro`() {
        val r = ajustar("quanto entrou de dinheiro em novembro", chamada("consultar", "periodo" to "2026-11", "pagamento" to "dinheiro"))
        assertEquals(mapOf("periodo" to "2026-11", "tipo" to "receita"), r.single().args.toMap())
        val gasto = ajustar("quanto gastei de dinheiro em novembro", chamada("consultar", "periodo" to "2026-11", "pagamento" to "dinheiro"))
        assertEquals(null, gasto.single().args["tipo"])
    }

    @Test
    fun `quantos lancamentos conta em vez de listar`() {
        val r = ajustar("quantos lançamentos eu tive em novembro?", chamada("consultar", "periodo" to "2026-11", "agrupar" to "lancamento"))
        assertEquals(mapOf("periodo" to "2026-11", "medida" to "quantidade"), r.single().args.toMap())
    }

    @Test
    fun `por que gastei mais em novembro que em outubro explica novembro`() {
        val r = ajustar("por que gastei mais em novembro que em outubro?", chamada("explicar_mudanca", "mes" to "anterior"))
        assertEquals("2026-11", r.single().args["mes"])
    }

    @Test
    fun `registrar sem valor usa o unico numero da fala`() {
        val r = ajustar("anota 12 de pão na padaria hoje", chamada("registrar_gasto", "descricao" to "pão"))
        assertEquals("12", r.single().args["valor"])
        val dois = ajustar("anota 12 de pão, 3 vezes", chamada("registrar_gasto", "descricao" to "pão"))
        assertEquals(null, dois.single().args["valor"])
    }

    @Test
    fun `saldo geral sem mes e o saldo acumulado`() {
        assertEquals("saldo", ajustar("e o saldo geral, quanto eu tenho?", chamada("poupanca")).single().funcao)
        assertEquals("poupanca", ajustar("qual meu saldo em novembro", chamada("poupanca")).single().funcao)
    }

    @Test
    fun `lista de categorias vira topicos`() {
        val r = emTopicos("Em novembro, seus gastos por categoria: Compras R$ 2.016 (59%); Contas R$ 524 (15%); Comida R$ 414 (12%).")
        assertEquals(
            listOf(
                "Em novembro, seus gastos por categoria:", "• Compras R$ 2.016 (59%)", "• Contas R$ 524 (15%)",
                "• Comida R$ 414 (12%)",
            ),
            r,
        )
    }

    @Test
    fun `frase curta ou com menos de tres itens nao vira topicos`() {
        val f = "Fatura de dezembro: Inter R$ 317, fecha dia 18, vence 25 de dezembro, em aberto."
        assertEquals(listOf(f), emTopicos(f))
        val g = "Em novembro, seus gastos: A R$ 1; B R$ 2."
        assertEquals(listOf(g), emTopicos(g))
    }

    @Test
    fun `tipo vem da pergunta anterior que so perguntou o periodo`() {
        val plano = listOf(chamada("consultar", "periodo" to "ultimos_3"))
        val ganhos = ajustarChamadasCinco("nos últimos 3 meses", plano, hoje, ordem, listOf(emptyList()), listOf("Onde eu mais ganhei dinheiro?"))
        assertEquals(listOf(chamada("consultar", "periodo" to "ultimos_3", "tipo" to "receita")), ganhos)
        val gastos = ajustarChamadasCinco("nos últimos 3 meses", plano, hoje, ordem, listOf(emptyList()), listOf("Onde estou gastando mais?"))
        assertEquals(plano, gastos)
    }

    @Test
    fun `comparar dois meses citados nao compara um mes com ele mesmo`() {
        // em dezembro, "anterior" é novembro: o plano do modelo comparava novembro com novembro
        val certo = mapOf("periodo" to "2026-11", "comparar_com" to "2026-10")
        val p = "compara novembro com outubro"
        assertEquals(certo, ajustar(p, chamada("consultar", "periodo" to "anterior", "comparar_com" to "2026-11")).single().args)
        assertEquals(certo, ajustar(p, chamada("consultar", "periodo" to "2026-11", "comparar_com" to "anterior")).single().args)
    }

    @Test
    fun `comparar meses que viram o ano`() {
        val r = ajustarChamadasCinco(
            "compara janeiro com dezembro", listOf(chamada("consultar", "periodo" to "anterior", "comparar_com" to "atual")),
            LocalDate.of(2027, 1, 10), ordem,
        )
        assertEquals(mapOf("periodo" to "2027-01", "comparar_com" to "2026-12"), r.single().args)
    }

    @Test
    fun `comparar esse mes com o passado`() {
        val r = ajustar(
            "comparando com o mês passado, como foi esse mês?",
            chamada("consultar", "periodo" to "anterior", "comparar_com" to "2026-11"),
        )
        assertEquals(mapOf("periodo" to "atual", "comparar_com" to "anterior"), r.single().args)
    }

    @Test
    fun `comparacao sem os dois meses na pergunta fica como veio`() {
        val c = chamada("consultar", "periodo" to "atual", "comparar_com" to "anterior")
        assertEquals(listOf(c), ajustar("como estou comparado com o mês passado?", c))
    }

    @Test
    fun `gastos duplicados sao atipicos`() {
        assertEquals(listOf(chamada("atipicos")), ajustar("Quais foram esses gastos duplicados?", chamada("divergencias")))
        assertEquals(
            listOf(chamada("atipicos", "periodo" to "2026-11")),
            ajustar("gastos duplicados de novembro", chamada("divergencias", "mes" to "2026-11")),
        )
    }

    @Test
    fun `ano dito vira o periodo`() {
        assertEquals(
            listOf(chamada("consultar", "periodo" to "2025")),
            ajustar("quanto gastei em 2025?", chamada("consultar", "periodo" to "ano", "texto" to "2025")),
        )
        val c = chamada("consultar", "periodo" to "2025-11")
        assertEquals(listOf(c), ajustar("gastos de novembro de 2025", c))
    }

    @Test
    fun `comparar esse ano com o passado`() {
        assertEquals(
            listOf(chamada("consultar", "periodo" to "ano", "comparar_com" to "ano_anterior")),
            ajustar("compara esse ano com o ano passado", chamada("consultar", "periodo" to "tudo", "comparar_com" to "anterior")),
        )
    }

    @Test
    fun `compromisso de hoje`() {
        assertEquals(listOf(chamada("agenda", "periodo" to "hoje")), ajustar("tenho algum compromisso hoje?", chamada("agenda")))
    }

    @Test
    fun `azul ou vermelho e sobra`() {
        assertEquals(
            listOf(chamada("poupanca", "periodo" to "atual")),
            ajustar("tô no azul ou no vermelho esse mês?", chamada("consultar", "periodo" to "atual", "cartao" to "Inter")),
        )
    }

    @Test
    fun `o que vence e agenda`() {
        assertEquals(
            listOf(chamada("agenda", "periodo" to "semana")),
            ajustar("o que vence essa semana", chamada("consultar", "periodo" to "semana")),
        )
    }

    private fun valorDe(pergunta: String) =
        ajustar(pergunta, chamada("registrar_gasto", "descricao" to "aluguel")).single().args["valor"]

    @Test
    fun `valor com milhar nao vira o primeiro algarismo`() {
        assertEquals("1500", valorDe("anota 1.500 de aluguel"))
        assertEquals("1500.90", valorDe("anota 1.500,90 de aluguel"))
        assertEquals("1250000", valorDe("anota 1.250.000 de aluguel"))
        assertEquals("1500", valorDe("anota R$ 1500 de aluguel"))
        assertEquals("12.50", valorDe("anota 12,50 de pão"))
        assertEquals("12", valorDe("anota 12 de pão."))
    }

    @Test
    fun `valor dito em mil`() {
        assertEquals("2000", valorDe("anota 2 mil de aluguel"))
        assertEquals("1500", valorDe("anota 1,5 mil de aluguel"))
        assertEquals("2000", valorDe("anota 2k de aluguel"))
        assertEquals("2", valorDe("anota 2 de milho"))
    }

    @Test
    fun `data ou numero estranho nao vira valor`() {
        assertEquals(null, valorDe("anota o aluguel de 15.12.2026"))
        assertEquals(null, valorDe("anota 2 mil e 500 de aluguel"))
    }

    @Test
    fun `cada mes fica com o ano dito junto dele`() {
        val c = arrayOf(chamada("consultar", "periodo" to "2024-10"), chamada("consultar", "periodo" to "2025-03"))
        assertEquals(c.toList(), ajustar("gastos de outubro de 2024 e março de 2025", *c))
        // o modelo errou o segundo ano: vale o que a pessoa disse
        val errado = arrayOf(chamada("consultar", "periodo" to "2024-10"), chamada("consultar", "periodo" to "2026-03"))
        assertEquals(c.toList(), ajustar("gastos de outubro de 2024 e março de 2025", *errado))
        // uma chamada só: a que falta entra com o ano certo
        assertEquals(c.toList(), ajustar("gastos de outubro de 2024 e março de 2025", c[0]))
    }

    @Test
    fun `mes sem ano claro entre dois anos fica como veio`() {
        val c = chamada("consultar", "periodo" to "2024-11", "comparar_com" to "2025-11")
        assertEquals(listOf(c), ajustar("compara novembro de 2024 com novembro de 2025", c))
        val d = chamada("consultar", "periodo" to "2025-11", "comparar_com" to "2024-11")
        assertEquals(listOf(d), ajustar("compara novembro de 2025 e de 2024", d))
    }

    @Test
    fun `um ano so vale para os dois meses`() {
        val r = ajustar(
            "gastos de março e outubro de 2025",
            chamada("consultar", "periodo" to "2026-03"), chamada("consultar", "periodo" to "2026-10"),
        )
        assertEquals(listOf("2025-03", "2025-10"), r.map { it.args["periodo"] })
    }

    @Test
    fun `qual dos dois meses vai do mais velho ao mais novo`() {
        val r = ajustar("em qual mês gastei mais: janeiro de 2026 ou dezembro de 2025?", chamada("consultar", "periodo" to "2026-01"))
        assertEquals(mapOf("periodo" to "2025-12", "ate_mes" to "2026-01", "agrupar" to "mes"), r.single().args.toMap())
    }

    @Test
    fun `a mudanca e a do mes mais novo mesmo na virada do ano`() {
        val r = ajustar("por que gastei mais em janeiro de 2026 que em dezembro de 2025?", chamada("explicar_mudanca", "mes" to "atual"))
        assertEquals("2026-01", r.single().args["mes"])
    }

    @Test
    fun `milhar terminado por extenso nao vira valor redondo`() {
        assertEquals("2500", valorDe("anota 2 mil e quinhentos de aluguel"))
        assertEquals("2250", valorDe("anota 2 mil e duzentos e cinquenta reais de aluguel"))
        assertEquals("2050", valorDe("anota 2 mil e cinquenta de aluguel"))
        // o c7 responde 2000 (visto no app em 2026-12-23): vale o que a pessoa disse
        val c7 = chamada("registrar_gasto", "descricao" to "aluguel", "valor" to "2000")
        assertEquals("2500", ajustar("anota 2 mil e quinhentos de aluguel", c7).single().args["valor"])
        assertEquals("2255", valorDe("anota 2 mil duzentos e cinquenta e cinco de aluguel"))
        assertEquals("2015", valorDe("anota 2 mil e quinze de aluguel"))
        // só o cartão do valor por extenso muda; o outro gasto fica como o modelo leu
        val luz = chamada("registrar_gasto", "descricao" to "luz", "valor" to "50")
        assertEquals(
            listOf("2500", "50"),
            ajustar("anota 2 mil e quinhentos de aluguel e 50 de luz", c7, luz).map { it.args["valor"] },
        )
        // e o valor que o modelo já somou certo fica
        val certo = chamada("registrar_gasto", "descricao" to "aluguel", "valor" to "2500")
        assertEquals("2500", ajustar("anota 2 mil e quinhentos de aluguel", certo).single().args["valor"])
        // sem o número por extenso, o valor do modelo fica
        val cinquenta = chamada("registrar_gasto", "descricao" to "pizza", "valor" to "50")
        assertEquals("50", ajustar("gastei cinquenta em 2 pizzas", cinquenta).single().args["valor"])
        assertEquals("2000", valorDe("anota 2  mil de aluguel e condomínio"))
    }

    @Test
    fun `dia, ano e milhao nao viram valor`() {
        assertEquals(null, valorDe("anota o aluguel do dia 15"))
        assertEquals(null, valorDe("anota aluguel de dezembro de 2026"))
        assertEquals(null, valorDe("anota 2 milhões de aluguel"))
        assertEquals("900", valorDe("anota 900 de aluguel do dia 15"))
        assertEquals("900", valorDe("anota 900 de aluguel em 15 de março"))
    }

    private val janeiro = LocalDate.of(2026, 1, 10)
    private fun emJaneiro(pergunta: String, vararg c: ChamadaCinco) = ajustarChamadasCinco(pergunta, c.toList(), janeiro, ordem)

    @Test
    fun `um ano so na virada, dezembro e o que ja passou`() {
        val certo = chamada("consultar", "periodo" to "2026-01", "comparar_com" to "2025-12")
        assertEquals(listOf(certo), emJaneiro("compara janeiro de 2026 com dezembro", certo))
        val mudanca = emJaneiro("por que gastei mais em janeiro de 2026 que em dezembro?", chamada("explicar_mudanca", "mes" to "atual"))
        assertEquals("2026-01", mudanca.single().args["mes"])
        val qual = emJaneiro("em qual mês gastei mais: dezembro ou janeiro de 2026?", chamada("consultar", "periodo" to "2026-01"))
        assertEquals(mapOf("periodo" to "2025-12", "ate_mes" to "2026-01", "agrupar" to "mes"), qual.single().args.toMap())
    }

    @Test
    fun `meses futuros com um ano ficam no ano dito`() {
        val c = arrayOf(chamada("fatura", "mes" to "2027-01"), chamada("fatura", "mes" to "2027-02"))
        assertEquals(c.toList(), ajustar("fatura de janeiro de 2027 e fevereiro", *c))
        assertEquals(c.toList(), ajustar("fatura de janeiro e fevereiro de 2027", *c))
    }

    @Test
    fun `o mesmo mes em dois anos nunca vira o mes atual`() {
        val resumo = ajustar("resumo de novembro de 2024 e novembro de 2025", chamada("resumo_do_mes"))
        assertEquals(listOf("2024-11", "2024-11"), resumo.map { it.args["periodo"] })
        val p = "gastos de novembro de 2025, foi mais que em 2024?"
        assertEquals("2025-11", ajustar(p, chamada("consultar", "periodo" to "anterior")).single().args["periodo"])
        assertEquals("2025-11", ajustar(p, chamada("consultar", "periodo" to "2026-11")).single().args["periodo"])
        assertEquals("2024-11", ajustar(p, chamada("consultar", "periodo" to "2024-11")).single().args["periodo"])
    }

    /** O plano que o c7 fez de verdade no app, em 2026-12-23. */
    @Test
    fun `ano com fim em outro mes vira os dois meses pedidos`() {
        val c7 = chamada("consultar", "periodo" to "2024", "ate_mes" to "2025-03")
        assertEquals(
            listOf(chamada("consultar", "periodo" to "2024-10"), chamada("consultar", "periodo" to "2025-03")),
            ajustar("Quanto gastei em outubro de 2024 e em março de 2025?", c7),
        )
        val intervalo = listOf(chamada("consultar", "periodo" to "2024-10", "ate_mes" to "2025-03"))
        assertEquals(intervalo, ajustar("quanto gastei de outubro de 2024 a março de 2025?", c7))
        assertEquals(intervalo, ajustar("gastos entre outubro de 2024 e março de 2025", c7))
    }
}
