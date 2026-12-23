package com.example.financacelular.caracterizacao

import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.ia.calculos.RespondedorDePerguntas
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/** C5 sem banco: a conta do assistente para os dados comuns. A comparação com o Início está em [TotaisDasTelasTest]. */
class AssistenteContraTelasTest {
    private val categorias = listOf(
        Categoria(id = 1, nome = "Mercado", tipo = TipoTransacao.DESPESA),
        Categoria(id = 2, nome = "Lazer", tipo = TipoTransacao.DESPESA),
        Categoria(id = 3, nome = "Fatura", tipo = TipoTransacao.DESPESA),
        Categoria(id = 4, nome = "Salário", tipo = TipoTransacao.RECEITA)
    )
    private val dados = DadosComuns(mercado = 1, lazer = 2, fatura = 3, salario = 4)

    @Test
    fun rendaEGastoDoAssistenteDeixamDeForaTodaACategoriaFatura() {
        val hoje = LocalDate.of(2026, 12, 22)
        assertEquals(300_000L to 15_000L, RespondedorDePerguntas.rendaEGasto(dados.transacoes, categorias, OUTUBRO, hoje))
        // A diferença para o Início (17.000) é exatamente a despesa comum posta em "Fatura"
        val semT7 = dados.transacoes - dados.t7ComumNaCategoriaFatura
        assertEquals(300_000L to 15_000L, RespondedorDePerguntas.rendaEGasto(semT7, categorias, OUTUBRO, hoje))
    }
}
