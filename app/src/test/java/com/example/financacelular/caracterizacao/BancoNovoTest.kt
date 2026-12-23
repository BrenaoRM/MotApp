package com.example.financacelular.caracterizacao

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.financacelular.data.AppDatabase
import com.example.financacelular.dominio.modelo.TipoTransacao.DESPESA
import com.example.financacelular.dominio.modelo.TipoTransacao.RECEITA
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** C15: o que existe no banco de uma instalação nova. */
@RunWith(AndroidJUnit4::class)
class BancoNovoTest : TesteComBancoDoApp() {

    @Test
    fun bancoNovoNasceComAsNoveCategoriasPadraoESemFatura() = runBlocking {
        val gravadas = repo.categorias.listarCategorias().first().map { it.nome to it.tipo }.toSet()

        assertEquals(
            setOf(
                "Alimentação" to DESPESA, "Transporte" to DESPESA, "Lazer" to DESPESA, "Contas" to DESPESA,
                "Salário" to RECEITA, "Outros" to DESPESA, "Despesas médicas" to DESPESA,
                "Assinaturas" to DESPESA, "Vestuário" to DESPESA
            ),
            gravadas
        )
        assertEquals(AppDatabase.CATEGORIAS_PADRAO.map { it.nome to it.tipo }.toSet(), gravadas)
        assertEquals(9, repo.categorias.listarCategorias().first().size)
    }
}
