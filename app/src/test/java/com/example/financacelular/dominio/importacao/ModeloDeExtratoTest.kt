package com.example.financacelular.dominio.importacao

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ModeloDeExtratoTest {
    companion object {
        private val arquivo = listOf("src/main/assets/ia/extrato/modelo_extrato.json", "app/src/main/assets/ia/extrato/modelo_extrato.json")
            .map(::File).first { it.exists() }
        val modelo: ModeloDeExtrato by lazy { ModeloDeExtrato(arquivo.readText(Charsets.UTF_8)) }
    }

    @Test fun probabilidadesIguaisAoPython() {
        var max = 0.0
        for (c in GoldenExtrato.casos) {
            val p = modelo.probabilidades(c.descricao)
            assertEquals(c.probabilidades.size, p.size)
            for (i in p.indices) max = maxOf(max, kotlin.math.abs(p[i] - c.probabilidades[i]))
        }
        println("MAX_DIFF=$max casos=${GoldenExtrato.casos.size}")
        assertTrue("max diff $max", max <= 1e-6)
    }

    @Test fun recusaJsonDeVersaoAntiga() {
        val v1 = arquivo.readText(Charsets.UTF_8).replaceFirst("\"versao\":2", "\"versao\":1")
        val erro = runCatching { ModeloDeExtrato(v1) }.exceptionOrNull()
        assertTrue("esperava erro para versao 1, veio $erro", erro is IllegalArgumentException)
    }

    @Test fun somaUm() {
        for (c in GoldenExtrato.casos.take(50)) assertEquals(1.0, modelo.probabilidades(c.descricao).sum(), 1e-9)
    }

    @Test fun textoVazioNaoQuebra() {
        for (t in listOf("", "   ", "😀 😀x")) {
            val p = modelo.probabilidades(t)
            assertEquals(modelo.classes.size, p.size)
            assertEquals(1.0, p.sum(), 1e-9)
        }
    }

    @Test fun classesNaOrdemDoJson() {
        assertEquals(9, modelo.classes.size)
        assertTrue(modelo.limiarConfianca > 0 && modelo.limiarMargem >= 0)
        assertTrue(modelo.categoriaPessoas.isNotEmpty())
    }

    @Test fun desempenho500Predicoes() {
        val casos = GoldenExtrato.casos
        modelo.probabilidades(casos[0].descricao)
        val t0 = System.nanoTime()
        repeat(500) { modelo.probabilidades(casos[it % casos.size].descricao) }
        val ms = (System.nanoTime() - t0) / 1_000_000
        println("PERF_500_MS=$ms")
        assertTrue("500 predicoes em $ms ms", ms < 2000)
    }
}
