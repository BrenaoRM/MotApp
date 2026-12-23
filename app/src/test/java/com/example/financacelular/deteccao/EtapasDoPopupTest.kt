package com.example.financacelular.deteccao

import com.example.financacelular.deteccao.EtapaDoPopup.CARTAO
import com.example.financacelular.deteccao.EtapaDoPopup.CATEGORIA
import com.example.financacelular.deteccao.EtapaDoPopup.CONFIRMAR
import com.example.financacelular.deteccao.EtapaDoPopup.DESCRICAO
import com.example.financacelular.deteccao.EtapaDoPopup.VALOR
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EtapasDoPopupTest {
    private val etapas = EtapasDoPopup()

    private fun irAteOResumo(comCartao: Boolean) {
        etapas.confirmarValor("10,00", comCartao)
        while (etapas.atual != CONFIRMAR) etapas.avancar(etapas.atual, comCartao)
    }

    private fun caminho(comCartao: Boolean): List<Pair<EtapaDoPopup, Int>> = buildList {
        add(etapas.atual to etapas.posicao(comCartao))
        etapas.confirmarValor("10,00", comCartao)
        while (etapas.atual != CONFIRMAR) {
            add(etapas.atual to etapas.posicao(comCartao))
            etapas.avancar(etapas.atual, comCartao)
        }
        add(etapas.atual to etapas.posicao(comCartao))
    }

    @Test
    fun comMaisDeUmCartaoPassaPelaEscolhaDele() {
        assertEquals(listOf(VALOR to 0, DESCRICAO to 1, CATEGORIA to 2, CARTAO to 3, CONFIRMAR to 4), caminho(comCartao = true))
        assertEquals(5, etapas.total(temEtapaCartao = true))
        etapas.voltar(temEtapaCartao = true)
        assertEquals(CARTAO, etapas.atual)
    }

    @Test
    fun semEscolhaDeCartaoAEtapaSomeNaIdaENaVolta() {
        assertEquals(listOf(VALOR to 0, DESCRICAO to 1, CATEGORIA to 2, CONFIRMAR to 3), caminho(comCartao = false))
        etapas.voltar(temEtapaCartao = false)
        assertEquals(CATEGORIA, etapas.atual)
        etapas.avancar(CATEGORIA, temEtapaCartao = false)
        etapas.salvo()
        assertEquals(3, etapas.posicao(temEtapaCartao = false))
        assertFalse(etapas.podeVoltar)
    }

    @Test
    fun editarPeloResumoVoltaDiretoAoResumo() {
        irAteOResumo(comCartao = true)
        etapas.editar(DESCRICAO)
        etapas.avancar(DESCRICAO, temEtapaCartao = true)
        assertEquals(CONFIRMAR, etapas.atual)

        // Quem desiste da edição pela seta segue etapa por etapa
        etapas.editar(CATEGORIA)
        etapas.voltar(temEtapaCartao = true)
        etapas.avancar(DESCRICAO, temEtapaCartao = true)
        assertEquals(CATEGORIA, etapas.atual)
    }

    @Test
    fun toqueDuploNaoPulaEtapaNemMostraSalvoSemSalvar() {
        etapas.confirmarValor("10,00", temEtapaCartao = false)
        etapas.confirmarValor("10,00", temEtapaCartao = false)
        assertEquals(DESCRICAO, etapas.atual)

        etapas.avancar(DESCRICAO, temEtapaCartao = false)
        etapas.avancar(CATEGORIA, temEtapaCartao = false)
        etapas.avancar(CATEGORIA, temEtapaCartao = false)
        assertEquals(CONFIRMAR, etapas.atual)
    }

    @Test
    fun voltarEmDobroParaNaPrimeiraEtapaENadaDesfazOSalvo() {
        etapas.confirmarValor("10,00", temEtapaCartao = false)
        etapas.voltar(temEtapaCartao = false)
        etapas.voltar(temEtapaCartao = false)
        assertEquals(VALOR, etapas.atual)

        etapas.salvo()
        etapas.voltar(temEtapaCartao = false)
        assertEquals(EtapaDoPopup.SALVO, etapas.atual)
    }

    @Test
    fun valorApagadoNaoAvanca() {
        etapas.corrigirValor()
        etapas.confirmarValor("", temEtapaCartao = false)
        assertEquals(Triple(VALOR, true, "Informe o valor."), Triple(etapas.atual, etapas.corrigindoValor, etapas.erro))

        etapas.confirmarValor("5,00", temEtapaCartao = false)
        assertEquals(Triple(DESCRICAO, false, null), Triple(etapas.atual, etapas.corrigindoValor, etapas.erro))
    }

    @Test
    fun soPedeOTecladoComCampoDeTextoNaTela() {
        assertFalse(etapas.precisaDoTeclado)
        etapas.corrigirValor()
        assertTrue(etapas.precisaDoTeclado)
        etapas.confirmarValor("5,00", temEtapaCartao = false)
        assertTrue(etapas.precisaDoTeclado)
        etapas.avancar(DESCRICAO, temEtapaCartao = false)
        assertFalse(etapas.precisaDoTeclado)
    }
}
