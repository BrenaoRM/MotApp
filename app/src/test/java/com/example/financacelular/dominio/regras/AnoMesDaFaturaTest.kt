package com.example.financacelular.dominio.regras

import com.example.financacelular.dominio.modelo.FormaPagamento
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class AnoMesDaFaturaTest {

    @Test
    fun dia_antes_do_fechamento_fica_no_mes_da_compra() {
        assertEquals("2025-03", anoMesDaCompraNoCartao(LocalDate.of(2025, 3, 9), 10))
    }

    @Test
    fun dia_igual_ao_fechamento_vai_para_o_mes_seguinte() {
        assertEquals("2025-04", anoMesDaCompraNoCartao(LocalDate.of(2025, 3, 10), 10))
    }

    @Test
    fun fechamento_31_em_fevereiro_fecha_no_ultimo_dia() {
        assertEquals("2025-02", anoMesDaCompraNoCartao(LocalDate.of(2025, 2, 27), 31))
        assertEquals("2025-03", anoMesDaCompraNoCartao(LocalDate.of(2025, 2, 28), 31))
    }

    @Test
    fun dezembro_apos_fechamento_vira_janeiro_do_ano_seguinte() {
        assertEquals("2026-01", anoMesDaCompraNoCartao(LocalDate.of(2025, 12, 20), 15))
    }

    // ---- C16: anoMes ao editar a data de um lançamento ----

    private val compraNoCartao = Transacao(
        id = 1, valorCentavos = 1_000, data = LocalDate.of(2026, 11, 5), anoMes = "2026-11", categoriaId = 1,
        tipo = TipoTransacao.DESPESA, formaPagamento = FormaPagamento.CARTAO_CREDITO, cartaoId = 1
    )

    @Test
    fun compra_no_cartao_editada_vai_para_a_fatura_da_data_nova() {
        assertEquals("2026-12", anoMesAoEditarData(compraNoCartao, LocalDate.of(2026, 11, 12), diaFechamento = 10))
    }

    @Test
    fun sem_mudar_a_data_o_anoMes_fica_como_estava() {
        val compra = compraNoCartao.copy(anoMes = "2026-08")
        assertEquals("2026-08", anoMesAoEditarData(compra, compra.data, diaFechamento = 10))
    }

    @Test
    fun pagamento_de_fatura_continua_na_fatura_que_ele_paga() {
        val pagamento = compraNoCartao.copy(formaPagamento = FormaPagamento.DINHEIRO, cartaoId = null, pagaFaturaDoCartaoId = 1)
        assertEquals("2026-11", anoMesAoEditarData(pagamento, LocalDate.of(2026, 12, 3), diaFechamento = null))
    }

    @Test
    fun debito_editado_vai_para_o_mes_da_data_nova() {
        val debito = compraNoCartao.copy(formaPagamento = FormaPagamento.DEBITO, cartaoId = null)
        assertEquals("2026-12", anoMesAoEditarData(debito, LocalDate.of(2026, 12, 3), diaFechamento = null))
    }

    @Test
    fun parcela_editada_continua_na_mesma_fatura() {
        // Cartão que fecha dia 3 e vence dia 10: a data da parcela é a do vencimento, não a da compra
        val parcela = compraNoCartao.copy(
            data = LocalDate.of(2026, 7, 10), anoMes = "2026-07", numeroParcela = 2, totalParcelas = 3, grupoParcelamentoId = "g"
        )
        assertEquals("2026-07", anoMesAoEditarData(parcela, LocalDate.of(2026, 7, 11), diaFechamento = 3))
        val antigaSemGrupo = parcela.copy(grupoParcelamentoId = null)
        assertEquals("2026-07", anoMesAoEditarData(antigaSemGrupo, LocalDate.of(2026, 7, 11), diaFechamento = 3))
    }
}
