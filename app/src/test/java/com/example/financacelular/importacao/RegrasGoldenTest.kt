package com.example.financacelular.importacao

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RegrasGoldenTest {
    private val casos = GoldenExtrato.casos

    private fun conferir(campo: String, obtido: (CasoGolden) -> Any?, esperado: (CasoGolden) -> Any?) {
        val falhas = casos.filter { obtido(it) != esperado(it) }.map {
            "'${it.descricao}' esperado=${esperado(it)} obtido=${obtido(it)}"
        }
        assertTrue("$campo: ${falhas.size}/${casos.size} divergências:\n" + falhas.take(10).joinToString("\n"), falhas.isEmpty())
    }

    @Test fun goldenTemCasos() = assertTrue(casos.size >= 300)

    @Test fun normalizadaIgualAoPython() =
        conferir("normalizada", { NormalizadorDeDescricao.normalizar(it.descricao) }, { it.normalizada })

    @Test fun estabelecimentoIgualAoPython() =
        conferir("estabelecimento", { NormalizadorDeDescricao.estabelecimento(it.descricao) }, { it.estabelecimento })

    @Test fun naturezaIgualAoPython() {
        val r = { c: CasoGolden -> RegrasDeNatureza.identificar(c.descricao, c.valorCentavos) }
        conferir("natureza", { r(it).natureza.name }, { it.natureza })
        conferir("tratamento", { r(it).tratamento.name }, { it.tratamento })
        conferir("sinalInconsistente", { r(it).sinalInconsistente }, { it.sinalInconsistente })
    }

    @Test fun pessoaIgualAoPython() =
        conferir("pessoa", { RegraDePessoa.ehPessoa(it.descricao) }, { it.pessoa })

    @Test fun descricaoParaSalvarTiraDocumentos() {
        val d = "Transferência enviada pelo Pix - FULANO DE TAL - •••.123.456-•• - NU PAGAMENTOS - IP (0260) Agência: 1 Conta: 1234567-8"
        assertEquals("Transferência enviada pelo Pix - FULANO DE TAL", NormalizadorDeDescricao.descricaoParaSalvar(d))
    }

    @Test fun descricaoParaSalvarSemEstabelecimentoMantemOriginal() {
        assertEquals("Débito em conta", NormalizadorDeDescricao.descricaoParaSalvar("Débito em conta"))
    }
}
