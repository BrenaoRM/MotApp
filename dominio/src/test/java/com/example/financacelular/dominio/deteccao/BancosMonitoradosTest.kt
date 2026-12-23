package com.example.financacelular.dominio.deteccao

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BancosMonitoradosTest {

    @Test
    fun pacotes_nao_se_repetem() {
        val pacotes = BancosMonitorados.todos.map { it.pacote }
        assertEquals(pacotes.size, pacotes.toSet().size)
    }

    @Test
    fun porPacote_acha_o_inter() {
        assertEquals("Inter", BancosMonitorados.porPacote("br.com.intermedium")?.nome)
    }

    @Test
    fun porPacote_desconhecido_devolve_null() {
        assertNull(BancosMonitorados.porPacote("com.exemplo.jogo"))
    }

    @Test
    fun nomes_seguem_a_ordem_da_lista_e_ignoram_desconhecidos() {
        assertEquals(
            listOf("Inter", "Itaú"),
            BancosMonitorados.nomes(setOf("com.itau", "com.exemplo.jogo", "br.com.intermedium"))
        )
    }
}
