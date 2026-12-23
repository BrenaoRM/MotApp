package com.example.financacelular.dominio.importacao

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regras sem equivalente no Python (o golden cobre só as portadas). */
class RegrasDeNaturezaKotlinTest {
    @Test fun aplicacaoGenericaEInvestimento() {
        val n = RegrasDeNatureza.identificar("Aplicação - Cdb Porq Obj Banco Inter S A", -12000)
        assertEquals(NaturezaContabil.INVESTIMENTO_APLICACAO, n.natureza)
        assertEquals(Tratamento.INVESTIMENTO, n.tratamento)
        assertFalse(n.sinalInconsistente)
    }

    @Test fun resgateGenericoEInvestimento() {
        val n = RegrasDeNatureza.identificar("Resgate - Cdb Porq Obj Banco Inter S A", 3168)
        assertEquals(NaturezaContabil.INVESTIMENTO_RESGATE, n.natureza)
        assertEquals(Tratamento.INVESTIMENTO, n.tratamento)
        assertFalse(n.sinalInconsistente)
    }

    @Test fun regraPortadaTemPrioridade() =
        assertEquals(
            NaturezaContabil.TRANSFERENCIA_SAIDA,
            RegrasDeNatureza.identificar("Pix enviado - Resgate Comercio Ltda", -100).natureza,
        )

    @Test fun palavraNoMeioDoTextoNaoViraInvestimento() {
        assertEquals(
            NaturezaContabil.NAO_IDENTIFICADA,
            RegrasDeNatureza.identificar("Pagamento - Resgate Bar", -100).natureza,
        )
        assertEquals(
            NaturezaContabil.NAO_IDENTIFICADA,
            RegrasDeNatureza.identificar("Recarga - Aplicação Celular Ltda", -2500).natureza,
        )
    }

    @Test fun aplicacaoComSinalTrocadoFicaInconsistente() =
        assertTrue(RegrasDeNatureza.identificar("Aplicação - Cdb", 12000).sinalInconsistente)
}
