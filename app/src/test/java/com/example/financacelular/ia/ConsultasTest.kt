package com.example.financacelular.ia

import com.example.financacelular.data.Categoria
import com.example.financacelular.data.TipoTransacao
import com.example.financacelular.data.Transacao
import com.example.financacelular.ia.llm.DadosDaConversa
import com.example.financacelular.ia.llm.Fato
import com.example.financacelular.ia.llm.TipoValor
import com.example.financacelular.ia.llm.Verificador
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class ConsultasTest {
    private val categorias = listOf("Comida", "Transporte", "Compras").mapIndexed { i, n ->
        Categoria(i + 1L, n, TipoTransacao.DESPESA)
    }
    private var id = 0L
    private fun g(nome: String, reais: Long, cat: Long, mes: Int, dia: Int) = Transacao(
        id = ++id, valorCentavos = reais * 100, data = LocalDate.of(2026, mes, dia), categoriaId = cat,
        tipo = TipoTransacao.DESPESA, descricao = nome,
    )

    private val base = listOf(
        g("Pão", 10, 1, 11, 3), g("UBER *Trip", 30, 2, 11, 24), g("Robô Aspirador", 1690, 3, 11, 6),
        g("Cabo", 212, 3, 11, 8), g("Uber", 20, 2, 10, 15),
    )

    private fun dados(t: List<Transacao>) = DadosDaConversa(
        t, categorias, emptyList(), emptyList(), emptyList(), emptyList(), YearMonth.of(2026, 11), LocalDate.of(2026, 11, 28),
    )

    private fun f(c: Consulta, t: List<Transacao> = base) = Consultas.consultar(c, dados(t))
    private fun Fato.reais() = itens.filter { it.tipo == TipoValor.REAIS }.map { it.valor }

    @Test fun todoOHistoricoComecaNoPrimeiroLancamento() {
        val t = base + g("Táxi", 100, 2, 3, 5).copy(data = LocalDate.of(2024, 3, 5))
        val r = f(Consulta(periodo = "tudo", categoriaId = 2), t)
        assertEquals("março de 2024 a novembro", r.periodo)
        assertTrue(r.frase, r.frase.startsWith("De março de 2024 a novembro") && "R$ 150" in r.frase)
        val media = f(Consulta(periodo = "tudo", categoriaId = 2, medida = Medida.MEDIA), t).frase
        assertTrue(media, "R$ 50" in media && "3 meses" in media)
        // o histórico inteiro não tem período anterior para comparar
        assertEquals(r.frase, f(Consulta(periodo = "tudo", categoriaId = 2, compararCom = "anterior"), t).frase)
        assertEquals("novembro", f(Consulta(periodo = "tudo"), listOf(base[0])).periodo)
        assertEquals("novembro", f(Consulta(periodo = "tudo"), emptyList()).periodo)
    }

    @Test fun maiorDaCategoriaTrazNomeEDia() {
        val r = f(Consulta(categoriaId = 1, medida = Medida.MAIOR))
        assertEquals(listOf("10"), r.reais())
        assertTrue(r.itens.any { it.tipo == TipoValor.NUMERO && it.valor == "3" && it.rotulo == "Pão" })
    }

    @Test fun itensDeUmaCategoria() {
        val r = f(Consulta(categoriaId = 3, agrupar = Agrupamento.NOME))
        assertEquals(listOf("Robô Aspirador" to "1.690", "Cabo" to "212"), r.itens.map { it.rotulo to it.valor })
    }

    @Test fun textoIgnoraAcentoEMaiuscula() {
        assertEquals(listOf("50"), f(Consulta(texto = "uber", periodo = "ultimos_3")).reais())
        assertEquals(listOf("10"), f(Consulta(texto = "pao")).reais())
    }

    @Test fun ultimosMesesDizemQuaisSao() {
        val frase = f(Consulta(categoriaId = 2, periodo = "ultimos_3")).frase
        assertTrue(frase, frase.startsWith("Nos últimos 3 meses (setembro a novembro)"))
        val virada = Consultas.consultar(
            Consulta(periodo = "ultimos_3"),
            dados(base).copy(mesAtual = YearMonth.of(2026, 1), hoje = LocalDate.of(2026, 1, 20)),
        ).frase
        assertTrue(virada, "(novembro de 2025 a janeiro de 2026)" in virada)
    }

    @Test fun semResultadoDizOQueProcurou() {
        val r = f(Consulta(texto = "netflix"))
        assertTrue(r.frase, "netflix" in r.frase && "ovembro" in r.frase)
        assertTrue(r.itens.isEmpty())
    }

    @Test fun limitaGruposEJuntaOutros() {
        val muitos = (1..30).map { g("Loja $it " + "x".repeat(200), it.toLong(), 3, 11, 5) }
        val r = f(Consulta(agrupar = Agrupamento.NOME), muitos)
        assertEquals(6, r.reais().size)
        assertEquals("outros", r.itens.last().rotulo)
        assertTrue(r.itens.all { (it.rotulo?.length ?: 0) <= 40 })
        assertTrue(r.frase.length < 600)
    }

    @Test fun comparaPeriodos() =
        assertEquals(listOf("30", "20", "10"), f(Consulta(texto = "uber", compararCom = "anterior")).reais())

    @Test fun mediaPorMesSoContaMesComLancamento() {
        val r = f(Consulta(texto = "uber", periodo = "ultimos_3", medida = Medida.MEDIA))
        assertEquals(listOf("25"), r.reais())
        assertTrue(r.itens.any { it.tipo == TipoValor.NUMERO && it.valor == "2" })
    }

    @Test fun agrupaNomesIguais() {
        val r = f(Consulta(texto = "uber", periodo = "ultimos_3", agrupar = Agrupamento.NOME), base + g("uber", 5, 2, 11, 2))
        assertTrue(r.itens.toString(), r.itens.any { it.valor == "25" })
    }

    @Test fun todoFatoPassaNoVerificador() {
        val extras = (1..9).map { g("Item $it", it * 7L, 1 + it % 3L, 9 + it % 3, it) }
        for (periodo in listOf("atual", "ultimos_3", "semana", "ontem")) {
            for (agrupar in listOf<Agrupamento?>(null) + Agrupamento.entries) for (medida in Medida.entries) {
                for (comparar in listOf(null, "anterior")) {
                    val r = f(Consulta(periodo = periodo, agrupar = agrupar, medida = medida, compararCom = comparar), base + extras)
                    var vigente: String? = null
                    for (frase in Verificador.frases(r.frase)) {
                        val (ok, novo) = Verificador.verificarFrase(frase, listOf(r), vigente)
                        assertTrue("$periodo $agrupar $medida $comparar: $frase ${r.itens}", ok)
                        vigente = novo
                    }
                }
            }
        }
    }
}
