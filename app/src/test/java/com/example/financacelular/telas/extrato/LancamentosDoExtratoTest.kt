package com.example.financacelular.telas.extrato

import com.example.financacelular.dominio.modelo.CartaoEntity
import com.example.financacelular.dominio.modelo.DespesaRecorrente
import com.example.financacelular.dominio.modelo.FormaPagamento
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao
import com.example.financacelular.dominio.regras.FaturaChave
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class LancamentosDoExtratoTest {
    private val hoje = LocalDate.of(2026, 11, 15)
    private val cartoes = listOf(
        CartaoEntity(id = 1, nome = "Cartão 1", diaFechamento = 10, diaVencimento = 17),
        CartaoEntity(id = 2, nome = "Cartão 2", diaFechamento = 25, diaVencimento = 5)
    )
    private val academia = DespesaRecorrente(
        id = 7, nome = "Academia", valorCentavos = 9_900, categoriaId = 1, diaDoMes = 20,
        dataCriacao = LocalDate.of(2026, 1, 20), cartaoId = 2
    )
    private val salario = academia.copy(id = 8, nome = "Salário", tipo = TipoTransacao.RECEITA, cartaoId = null, formaPagamento = FormaPagamento.DEBITO, diaDoMes = 31)

    private fun cobranca(data: LocalDate, recorrenteId: Long? = 7, descricao: String = "Academia (Assinatura)", cartaoId: Long? = 2) = Transacao(
        id = 1, valorCentavos = 9_900, data = data, categoriaId = 1, tipo = TipoTransacao.DESPESA, descricao = descricao,
        formaPagamento = FormaPagamento.CARTAO_CREDITO, cartaoId = cartaoId, anoMes = "2026-11", recorrenteId = recorrenteId
    )

    private fun previstas(
        recorrente: DespesaRecorrente,
        transacoes: List<Transacao> = emptyList(),
        cartoes: List<CartaoEntity> = this.cartoes,
        pagas: Set<FaturaChave> = emptySet()
    ) = recorrentesPrevistas(listOf(recorrente), transacoes, cartoes, pagas, hoje)

    @Test
    fun assinaturaNaoLancadaApareceComoPrevistaNaFaturaDela() {
        assertEquals(
            listOf(
                Transacao(
                    id = -1, valorCentavos = 9_900, data = LocalDate.of(2026, 11, 20), categoriaId = 1, tipo = TipoTransacao.DESPESA,
                    descricao = "Academia (Previsto)", formaPagamento = FormaPagamento.CARTAO_CREDITO, cartaoId = 2, anoMes = "2026-11"
                )
            ),
            previstas(academia)
        )
        assertEquals("depois do fechamento, na fatura seguinte", "2026-12", previstas(academia.copy(diaDoMes = 26)).single().anoMes)
    }

    @Test
    fun ganhoFixoDoDia31CaiNoUltimoDiaDoMesESemCartao() {
        val previsto = previstas(salario, cartoes = emptyList()).single()
        assertEquals(LocalDate.of(2026, 11, 30), previsto.data)
        assertEquals(Triple(FormaPagamento.DEBITO, null, "2026-11"), Triple(previsto.formaPagamento, previsto.cartaoId, previsto.anoMes))
    }

    @Test
    fun jaLancadaNoMesNaoEPrevistaDeNovo() {
        val noMes = LocalDate.of(2026, 11, 3)
        assertEquals(emptyList<Transacao>(), previstas(academia, listOf(cobranca(noMes, descricao = "Nome editado"))))
        assertEquals("antiga, sem vínculo, vale pelo nome", emptyList<Transacao>(), previstas(academia, listOf(cobranca(noMes, recorrenteId = null))))
        assertEquals("de outra assinatura com o mesmo nome", 1, previstas(academia, listOf(cobranca(noMes, recorrenteId = 99))).size)
        assertEquals("a do mês passado não conta, mesmo na fatura deste", 1, previstas(academia, listOf(cobranca(LocalDate.of(2026, 10, 26)))).size)
    }

    @Test
    fun semCartaoNaAssinaturaUsaODaUltimaCobrancaEDepoisOPrimeiro() {
        val antiga = academia.copy(cartaoId = null)
        val cobrancas = listOf(cobranca(LocalDate.of(2026, 9, 20), cartaoId = 1), cobranca(LocalDate.of(2026, 10, 20), cartaoId = 2))
        assertEquals(2L, previstas(antiga, cobrancas).single().cartaoId)
        assertEquals(1L, previstas(antiga).single().cartaoId)
        assertEquals("sem cartão não há fatura", emptyList<Transacao>(), previstas(antiga, cartoes = emptyList()))
    }

    @Test
    fun naoPreveEmFaturaPagaNemAntesDoInicio() {
        assertEquals(emptyList<Transacao>(), previstas(academia, pagas = setOf(FaturaChave(2, "2026-11"))))
        assertEquals("paga a de outro cartão", 1, previstas(academia, pagas = setOf(FaturaChave(1, "2026-11"))).size)
        assertEquals(emptyList<Transacao>(), previstas(academia.copy(dataCriacao = LocalDate.of(2026, 12, 1))))
        assertEquals("começa ainda neste mês", 1, previstas(academia.copy(dataCriacao = LocalDate.of(2026, 11, 30))).size)
    }

    @Test
    fun previstasEntramNosPendentesPelaData() {
        val futura = cobranca(LocalDate.of(2026, 11, 25), recorrenteId = null, descricao = "Presente", cartaoId = null).copy(formaPagamento = FormaPagamento.DEBITO)
        val passada = futura.copy(id = 2, data = LocalDate.of(2026, 11, 2), descricao = "Mercado")
        val l = lancamentosDoExtrato(listOf(futura, passada), listOf(salario, academia), cartoes, hoje)
        assertEquals(listOf("Mercado"), l.realizados.map { it.descricao })
        assertEquals(listOf("Academia (Previsto)", "Presente", "Salário (Previsto)"), l.pendentes.map { it.descricao })
    }
}
