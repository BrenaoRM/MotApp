package com.example.financacelular.telas.assistente

import com.example.financacelular.ia.llm.EstadoModelo
import com.example.financacelular.ia.llm.ModoIa
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ConviteDaIaTest {
    private val modo = ModoIa.INTELIGENTE

    private fun convite(
        estado: EstadoModelo, suportada: Boolean = true, funciona: Boolean = false, temNovaVersao: Boolean = false,
    ) = conviteDaIa(suportada, estado, funciona, temNovaVersao)

    @Test
    fun semModeloConvidaAInstalar() {
        assertEquals(ConviteDaIa.INSTALAR, convite(EstadoModelo.Desativado))
    }

    @Test
    fun celularSemSuporteNaoRecebeConvite() {
        for (estado in listOf(EstadoModelo.Desativado, EstadoModelo.Falhou(modo), EstadoModelo.Antigo(modo))) {
            assertNull(convite(estado, suportada = false))
        }
    }

    @Test
    fun primeiraInstalacaoEmAndamentoMostraOProgresso() {
        assertEquals(ConviteDaIa.BAIXANDO, convite(EstadoModelo.Baixando(modo, 0.4f)))
    }

    @Test
    fun atualizandoComAAtualFuncionandoNaoTrocaATela() {
        assertNull(convite(EstadoModelo.Baixando(modo, 0.4f), funciona = true, temNovaVersao = true))
    }

    @Test
    fun modeloDeContratoAntigoPrecisaAtualizar() {
        assertEquals(ConviteDaIa.ATUALIZAR, convite(EstadoModelo.Antigo(modo)))
        assertEquals(ConviteDaIa.ATUALIZAR, convite(EstadoModelo.Antigo(modo, falhou = true)))
    }

    @Test
    fun downloadQueFalhouSemModeloOfereceTentarDeNovo() {
        assertEquals(ConviteDaIa.TENTAR_DE_NOVO, convite(EstadoModelo.Falhou(modo)))
    }

    @Test
    fun prontaEEmDiaNaoMostraNada() {
        assertNull(convite(EstadoModelo.Pronto(modo), funciona = true))
        assertNull(convite(EstadoModelo.Pronto(modo, falhou = true), funciona = true))
    }

    @Test
    fun prontaComVersaoNovaAvisaSemAtrapalhar() {
        assertEquals(ConviteDaIa.NOVA_VERSAO, convite(EstadoModelo.Pronto(modo), funciona = true, temNovaVersao = true))
    }

    @Test
    fun estadoAindaNaoRestauradoComModeloNoDiscoNaoConvidaAInstalar() {
        // O estado em memória nasce Desativado até o gerenciador ler o disco
        assertNull(convite(EstadoModelo.Desativado, funciona = true))
        assertNull(convite(EstadoModelo.Pronto(modo)))
    }

    @Test
    fun soOAvisoDeVersaoNovaDeixaAIaUsavel() {
        assertEquals(
            listOf(ConviteDaIa.NOVA_VERSAO),
            ConviteDaIa.entries.filterNot { it.semIa },
        )
    }
}
