package com.example.financacelular.ia

import com.example.financacelular.data.CartaoEntity
import com.example.financacelular.data.Categoria
import com.example.financacelular.data.FormaPagamento
import com.example.financacelular.data.TipoTransacao
import com.example.financacelular.data.Transacao
import com.example.financacelular.ia.llm.DadosDaConversa
import com.example.financacelular.ia.llm.Fato
import com.example.financacelular.ia.llm.TipoValor
import com.example.financacelular.ia.llm.Verificador
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

/** Recortes de `consultar` do contrato 4: datas (e, adiante, pagamento, cartão, valor e lista). */
class ConsultasDadosTest {
    private val categorias = listOf("Comida", "Transporte", "Compras").mapIndexed { i, n ->
        Categoria(i + 1L, n, TipoTransacao.DESPESA)
    }
    private var id = 0L
    private fun g(
        nome: String, reais: Long, data: LocalDate, cat: Long = 1, compra: LocalDate? = null, anoMes: String? = null,
    ) = Transacao(
        id = ++id, valorCentavos = reais * 100, data = data, categoriaId = cat, tipo = TipoTransacao.DESPESA,
        descricao = nome, dataCompra = compra, anoMes = anoMes,
    )

    private fun d(mes: Int, dia: Int, ano: Int = 2026) = LocalDate.of(ano, mes, dia)

    // 7, 14 e 21/11/2026 são sábados
    private val base = listOf(
        g("Pão", 10, d(11, 3)), g("Feira", 40, d(11, 7)), g("Pizza", 60, d(11, 14)), g("Mercado", 200, d(11, 21)),
        g("Cinema", 30, d(11, 24)), g("Antigo", 500, d(3, 5, 2025)), g("Outubro", 70, d(10, 5)),
    )

    private fun dados(t: List<Transacao>) = DadosDaConversa(
        t, categorias, emptyList(), emptyList(), emptyList(), emptyList(), YearMonth.of(2026, 11), d(11, 28),
        cartoes = listOf(CartaoEntity(1, "Inter", 25, 5), CartaoEntity(2, "Nubank", 1, 10)),
    )

    private fun f(c: Consulta, t: List<Transacao> = base) = Consultas.consultar(c, dados(t)).also(::aprovada)
    private fun Fato.reais() = itens.filter { it.tipo == TipoValor.REAIS }.map { it.valor }

    private fun aprovada(r: Fato) {
        var vigente: String? = null
        for (frase in Verificador.frases(r.frase)) {
            val (ok, novo) = Verificador.verificarFrase(frase, listOf(r), vigente)
            assertTrue(r.frase, ok)
            vigente = novo
        }
    }

    @Test fun umDiaDoMes() {
        val r = f(Consulta(dia = 7))
        assertEquals(listOf("40"), r.reais())
        assertTrue(r.frase, r.frase.startsWith("No dia 7 de novembro"))
    }

    @Test fun intervaloDeDias() {
        val r = f(Consulta(dia = 1, ateDia = 10))
        assertEquals(listOf("50"), r.reais())
        assertTrue(r.frase, r.frase.startsWith("De 1 a 10 de novembro"))
    }

    @Test fun diaValeNoMesDoPeriodoEECortadoNoFim() {
        assertEquals(listOf("70"), f(Consulta(periodo = "anterior", dia = 5)).reais())
        val r = f(Consulta(periodo = "2026-02", dia = 31))
        assertTrue(r.frase, "28 de fevereiro" in r.frase)
    }

    @Test fun parcelaEntraPeloDiaDaCompra() {
        val parcela = listOf(g("Tênis", 300, d(11, 25), compra = d(11, 20)))
        assertEquals(listOf("300"), f(Consulta(dia = 20), parcela).reais())
        assertTrue(f(Consulta(dia = 25), parcela).itens.isEmpty())
    }

    @Test fun diaDaSemana() {
        val r = f(Consulta(diaSemana = DayOfWeek.SATURDAY))
        assertEquals(listOf("300"), r.reais())
        assertTrue(r.frase, "aos sábados" in r.frase)
    }

    @Test fun anoInteiro() {
        val r = f(Consulta(periodo = "2025"))
        assertEquals(listOf("500"), r.reais())
        assertTrue(r.frase, "2025" in r.frase)
    }

    @Test fun comparaOMesmoDiaNosDoisPeriodos() =
        assertEquals(listOf("0", "70", "70"), f(Consulta(dia = 5, compararCom = "anterior")).reais())

    private fun pago(forma: FormaPagamento, reais: Long, cartao: Long? = null, nome: String = "x", dia: Int = 10) =
        g(nome, reais, d(11, dia)).copy(formaPagamento = forma, cartaoId = cartao, anoMes = "2026-11")

    // as compras no cartão estão em fatura aberta (sem pagamento)
    private val formas = listOf(
        pago(FormaPagamento.DEBITO, 10, nome = "Pão", dia = 3), pago(FormaPagamento.DINHEIRO, 20, nome = "Feira", dia = 7),
        pago(FormaPagamento.CARTAO_CREDITO, 150, 1, "Mercado", 12), pago(FormaPagamento.CARTAO_CREDITO, 80, 2, "Jantar", 20),
    )

    @Test fun soDebitoEDinheiro() {
        assertEquals(listOf("10"), f(Consulta(pagamento = FormaPagamento.DEBITO), formas).reais())
        val r = f(Consulta(pagamento = FormaPagamento.DINHEIRO), formas)
        assertEquals(listOf("20"), r.reais())
        assertTrue(r.frase, "em dinheiro" in r.frase)
    }

    @Test fun creditoECartaoIncluemAFaturaEmAberto() {
        val credito = f(Consulta(pagamento = FormaPagamento.CARTAO_CREDITO), formas)
        assertEquals(listOf("230"), credito.reais())
        assertTrue(credito.frase, "fatura em aberto" in credito.frase)
        val inter = f(Consulta(cartaoId = 1), formas)
        assertEquals(listOf("150"), inter.reais())
        assertTrue(inter.frase, "no cartão Inter" in inter.frase)
    }

    @Test fun semFiltroDeCartaoAFaturaAbertaContinuaDeFora() =
        assertEquals(listOf("30"), f(Consulta(), formas).reais())

    @Test fun acimaEAbaixoSaoEstritos() {
        val r = f(Consulta(acimaDe = 1000), formas)
        assertTrue(r.frase, "acima de R$ 10" in r.frase)
        assertEquals("20", r.reais().first())
        assertEquals("10", f(Consulta(abaixoDe = 2000), formas).reais().first())
        assertTrue(f(Consulta(acimaDe = 100000), formas).frase.contains("não encontrei"))
    }

    @Test fun listaOsLancamentosDosMaisRecentes() {
        val r = f(Consulta(agrupar = Agrupamento.LANCAMENTO, pagamento = FormaPagamento.CARTAO_CREDITO), formas)
        assertTrue(r.frase, r.frase.indexOf("Jantar") < r.frase.indexOf("Mercado"))
        assertTrue(r.frase, "dia 20" in r.frase && "crédito" in r.frase)
        assertEquals(listOf("80", "150", "230"), r.reais())
    }

    @Test fun listaMostraCincoEContaOResto() {
        val r = f(Consulta(agrupar = Agrupamento.LANCAMENTO), base)
        assertEquals(6, r.reais().size)
        assertTrue(r.frase, "ao todo 5" in r.frase || "ao todo" in r.frase)
    }

    @Test fun listaPorMaiorValor() {
        val r = f(Consulta(agrupar = Agrupamento.LANCAMENTO, medida = Medida.MAIOR), base)
        assertEquals("200", r.reais().first())
    }

    @Test fun gastoPorDiaDaSemana() {
        val r = f(Consulta(agrupar = Agrupamento.DIA_SEMANA))
        assertEquals("sábado" to "300", r.itens.first { it.tipo == TipoValor.REAIS }.let { it.rotulo to it.valor })
    }
}
