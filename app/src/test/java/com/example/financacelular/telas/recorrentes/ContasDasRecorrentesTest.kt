package com.example.financacelular.telas.recorrentes

import com.example.financacelular.dominio.modelo.CartaoEntity
import com.example.financacelular.dominio.modelo.DespesaRecorrente
import com.example.financacelular.dominio.modelo.FormaPagamento
import com.example.financacelular.dominio.modelo.TipoTransacao
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class ContasDasRecorrentesTest {
    private val cartoes = listOf(1L, 2L).map { CartaoEntity(id = it, nome = "Cartão $it", diaFechamento = 10, diaVencimento = 17) }
    private val hoje = LocalDate.of(2026, 10, 17)

    private fun recorrente(
        tipo: TipoTransacao = TipoTransacao.DESPESA,
        cartaoId: Long? = null,
        forma: FormaPagamento = FormaPagamento.CARTAO_CREDITO,
        inicio: LocalDate = hoje,
        centavos: Long = 9_990
    ) = DespesaRecorrente(
        id = 1, nome = "Academia", valorCentavos = centavos, categoriaId = 1, diaDoMes = 5, tipo = tipo, dataCriacao = inicio,
        cartaoId = cartaoId, formaPagamento = forma
    )

    @Test
    fun ondeARecorrenteECobrada() {
        assertEquals("Cartão 2", ondeECobrada(recorrente(cartaoId = 2), cartoes))
        assertEquals("Débito", ondeECobrada(recorrente(forma = FormaPagamento.DEBITO), cartoes))
        assertEquals(null, ondeECobrada(recorrente(tipo = TipoTransacao.RECEITA, forma = FormaPagamento.DEBITO), cartoes))
        assertEquals("sem cartão gravado", "Cartão 1", ondeECobrada(recorrente(), cartoes))
        assertEquals("sem nenhum cartão", null, ondeECobrada(recorrente(), emptyList()))
    }

    @Test
    fun tempoAtivoMostraSoAMaiorUnidade() {
        val esperado = mapOf(
            LocalDate.of(2026, 10, 17) to "hoje", LocalDate.of(2026, 10, 16) to "1 dia", LocalDate.of(2026, 9, 18) to "29 dias",
            LocalDate.of(2026, 9, 17) to "1 mês", LocalDate.of(2025, 10, 18) to "11 meses", LocalDate.of(2025, 10, 17) to "1 ano",
            LocalDate.of(2023, 1, 1) to "3 anos", LocalDate.of(2027, 1, 1) to "hoje"
        )
        assertEquals(esperado, esperado.mapValues { (inicio, _) -> tempoAtivo(inicio, hoje) })
    }

    @Test
    fun totalEstimadoContaOPrimeiroMes() {
        assertEquals(99.9, totalEstimado(recorrente(inicio = hoje), hoje), 0.0)
        assertEquals(99.9, totalEstimado(recorrente(inicio = LocalDate.of(2026, 9, 18)), hoje), 0.0)
        assertEquals(299.7, totalEstimado(recorrente(inicio = LocalDate.of(2026, 8, 17)), hoje), 0.0)
        // Início futuro já conta um mês, como sempre foi mostrado
        assertEquals(99.9, totalEstimado(recorrente(inicio = LocalDate.of(2027, 1, 1)), hoje), 0.0)
    }

    @Test
    fun oTotalPorMesNaoMisturaGanhosECobrancas() {
        val todas = listOf(recorrente(centavos = 10_010), recorrente(centavos = 20), recorrente(tipo = TipoTransacao.RECEITA, centavos = 70_000))
        assertEquals(100.3, totalPorMes(todas, TipoTransacao.DESPESA), 0.0)
        assertEquals(700.0, totalPorMes(todas, TipoTransacao.RECEITA), 0.0)
    }
}
