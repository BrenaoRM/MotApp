package com.example.financacelular.navegacao

import com.example.financacelular.dominio.modelo.TipoTransacao
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RotasTest {
    @Test fun novaTransacaoLevaOQueFoiPedido() {
        assertEquals("nova_transacao?tipo=RECEITA&parcelado=false&recorrente=false", rotaNovaTransacao(TipoTransacao.RECEITA))
        assertEquals("nova_transacao?tipo=DESPESA&parcelado=true&recorrente=false", rotaNovaTransacao(TipoTransacao.DESPESA, parcelado = true))
        assertEquals("nova_transacao?tipo=DESPESA&parcelado=false&recorrente=true", rotaNovaTransacao(TipoTransacao.DESPESA, recorrente = true))
    }

    @Test fun formularioConfiguracoesEConversaFicamSemBarra() {
        listOf(ROTA_NOVA_TRANSACAO, ROTA_CONFIGURACOES, ROTA_PERMISSOES, ROTA_ERROS_DA_IA, ROTA_IMPORTAR_EXTRATO, ROTA_CONVERSA)
            .forEach { assertFalse(it, temBarraInferior(it)) }
        (DestinoPrincipal.values().map { it.rota } + listOf(ROTA_EXTRATO, ROTA_INVESTIMENTO, ROTA_CARTAO, ROTA_CATEGORIAS))
            .forEach { assertTrue(it, temBarraInferior(it)) }
    }

    @Test fun cabecalhoFixoSoNasAbasENasInternasQueRolamComEle() {
        (DestinoPrincipal.values().map { it.rota } + listOf(ROTA_CARTAO, ROTA_RECORRENTES, ROTA_PARCELADOS, ROTA_METAS, ROTA_ORCAMENTO))
            .forEach { assertTrue(it, temCabecalhoFixo(it)) }
        listOf(ROTA_EXTRATO, ROTA_INVESTIMENTO, ROTA_CONFIGURACOES, ROTA_CONVERSA, null).forEach { assertFalse("$it", temCabecalhoFixo(it)) }
    }
}
