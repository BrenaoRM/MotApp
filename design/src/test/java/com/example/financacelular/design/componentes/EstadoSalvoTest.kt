package com.example.financacelular.design.componentes

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.SaverScope
import com.example.financacelular.dominio.modelo.TipoTransacao
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EstadoSalvoTest {
    private fun <T> guardar(saver: Saver<T, String>, valor: T): String? = with(saver) { SaverScope { true }.save(valor) }

    @Test fun `guarda so o nome e volta igual`() {
        for (tipo in TipoTransacao.entries) {
            assertEquals(tipo.name, guardar(porNome(TipoTransacao.RECEITA), tipo))
            assertEquals(tipo, porNome(TipoTransacao.RECEITA).restore(tipo.name))
        }
    }

    @Test fun `vazio nao guarda nada e nome desconhecido cai no padrao`() {
        assertNull(guardar(porNomeOuNulo<TipoTransacao>(), null))
        assertNull(porNomeOuNulo<TipoTransacao>().restore("NAO_EXISTE"))
        assertEquals(TipoTransacao.DESPESA, porNome(TipoTransacao.DESPESA).restore("NAO_EXISTE"))
    }
}
