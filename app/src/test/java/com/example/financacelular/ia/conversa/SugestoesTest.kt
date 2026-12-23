package com.example.financacelular.ia.conversa

import com.example.financacelular.dominio.modelo.CartaoEntity
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao
import com.example.financacelular.ia.calculos.Consulta
import com.example.financacelular.ia.calculos.DadosDaConversa
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class SugestoesTest {
    private val mes = YearMonth.of(2026, 11)
    private val padrao = listOf("Onde estou gastando mais?", "Como posso economizar?")

    private fun gasto(id: Long, reais: Long, m: Int, categoria: Long) = Transacao(
        id = id, valorCentavos = reais * 100, data = LocalDate.of(2026, m, 5), categoriaId = categoria,
        tipo = TipoTransacao.DESPESA,
    )

    private fun dados(transacoes: List<Transacao> = emptyList(), cartoes: List<CartaoEntity> = emptyList()) = DadosDaConversa(
        transacoes, listOf(Categoria(1, "Lazer", TipoTransacao.DESPESA), Categoria(2, "Casa", TipoTransacao.DESPESA)),
        emptyList(), emptyList(), emptyList(), emptyList(), mes, LocalDate.of(2026, 11, 20), cartoes,
    )

    @Test fun semNadaNosDadosFicaOPadrao() = assertEquals(padrao, Sugestoes.doContexto(null, padrao, dados()))

    @Test fun faturaQueVenceLogoEACategoriaQueSubiuVemPrimeiro() {
        val d = dados(
            listOf(gasto(1, 100, 10, 1), gasto(2, 400, 11, 1), gasto(3, 500, 10, 2), gasto(4, 500, 11, 2)),
            listOf(CartaoEntity(1, "Longe", 5, 15), CartaoEntity(2, "Perto", 15, 25)),
        )
        assertEquals(
            listOf("Como está a fatura do Perto?", "Por que gastei mais com Lazer?", padrao[0]),
            Sugestoes.doContexto(null, padrao, d),
        )
    }

    @Test fun consultaDeCategoriaNoMesOfereceOMesPassado() = assertEquals(
        listOf("E no mês passado?") + padrao,
        Sugestoes.doContexto(Consulta(categoriaId = 1), padrao, dados()),
    )
}
