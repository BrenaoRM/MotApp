package com.example.financacelular.telas.metas

import com.example.financacelular.dominio.modelo.Meta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProgressoDasMetasTest {
    private fun meta(id: Long, atual: Long, alvo: Long) = Meta(id = id, nome = "Meta $id", valorAlvoCentavos = alvo, valorAtualCentavos = atual)

    @Test
    fun progressoVaiDeZeroAUmEConcluiNoAlvo() {
        assertEquals(listOf(0f, 0.5f, 1f, 1f), listOf(0L, 5_000, 10_000, 15_000).map { meta(1, it, 10_000).progresso })
        assertEquals(listOf(false, false, true, true), listOf(0L, 9_999, 10_000, 15_000).map { meta(1, it, 10_000).concluida })
        assertEquals(0f, meta(1, 500, 0).progresso)
        assertEquals(false, meta(1, 500, 0).concluida)
    }

    @Test
    fun metaAcimaDoAlvoNaoInflaOProgressoDasOutras() {
        val resumo = resumoDasMetas(listOf(meta(1, 30_000, 10_000), meta(2, 0, 10_000)))
        assertEquals(ResumoDasMetas(totalAcumulado = 300.0, totalAlvo = 200.0, progresso = 0.5f, concluidas = 1), resumo)
        assertEquals(ResumoDasMetas(0.0, 0.0, 0f, 0), resumoDasMetas(emptyList()))
    }

    @Test
    fun guardarValorSugereAPrimeiraQueFaltaCompletar() {
        val completa = meta(1, 10_000, 10_000)
        val falta = meta(2, 0, 10_000)
        assertEquals(falta, metaSugerida(listOf(completa, falta)))
        assertEquals(completa, metaSugerida(listOf(completa)))
        assertNull(metaSugerida(emptyList()))
    }

    @Test
    fun previaMostraOAntesEODepoisEAvisaQuandoAlcanca() {
        assertEquals(PreviaDaMeta(alcancada = false, antes = 0.25f, depois = 0.75f), previaDaMeta(meta(1, 2_500, 10_000), 50.0))
        assertEquals(PreviaDaMeta(alcancada = true, antes = 0.25f, depois = 1f), previaDaMeta(meta(1, 2_500, 10_000), 75.0))
        assertNull(previaDaMeta(meta(1, 2_500, 10_000), 0.0))
        assertNull(previaDaMeta(meta(1, 2_500, 0), 50.0))
    }

    @Test
    fun oAtalhoDeValorEscreveCentavosSoQuandoTem() {
        assertEquals(listOf("150", "150,50"), listOf(150.0, 150.5).map { valorParaTexto(it) })
    }
}
