package com.example.financacelular.dominio.importacao

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Confere no runtime do Android (ICU, \p{M}, \b, \w) o que os testes de JVM garantem: regex e modelo
 * dão o mesmo resultado do Python. Casos copiados de golden_extrato.json (descricoes ficticias).
 */
@RunWith(AndroidJUnit4::class)
class ImportacaoNoAparelhoTest {
    private class Caso(
        val descricao: String,
        val valorCentavos: Long,
        val normalizada: String,
        val estabelecimento: String?,
        val natureza: String,
        val tratamento: String,
        val sinalInconsistente: Boolean,
        val pessoa: Boolean,
    )

    private val casos = listOf(
        Caso("D\u00e9bito autom\u00e1tico - JUIZ DE FORA TRIP", -42405L, "debito automatico - juiz de fora trip", "JUIZ DE FORA TRIP", "DESPESA", "DESPESA", false, false),
        Caso("Transfer\u00eancia enviada pelo Pix - CINEMA 3D DOURADO - 70.224.867/0001-76 - NU PAGAMENTOS - IP (0260) Ag\u00eancia: 0001 Conta: 766573694-0", -7796L, "transferencia enviada pelo pix - cinema 3d dourado - nu pagamentos - ip", "CINEMA 3D DOURADO", "TRANSFERENCIA_SAIDA", "DESPESA", false, false),
        Caso("Pagamento de boleto efetuado - SAPATO E CIA PRIMAVERA", -36241L, "pagamento de boleto efetuado - sapato e cia primavera", "SAPATO E CIA PRIMAVERA", "PAGAMENTO_BOLETO", "DESPESA", false, false),
        Caso("Transfer\u00eancia enviada pelo Pix - Fulano de Tal - \u2022\u2022\u2022.123.456-\u2022\u2022 - NU PAGAMENTOS - IP (0260) Ag\u00eancia: 1 Conta: 1234567-8", -15000L, "transferencia enviada pelo pix - fulano de tal - nu pagamentos - ip", "FULANO DE TAL", "TRANSFERENCIA_SAIDA", "DESPESA", false, true),
        Caso("Transfer\u00eancia Recebida - Fulano de Tal - \u2022\u2022\u2022.123.456-\u2022\u2022 - NU PAGAMENTOS - IP (0260) Ag\u00eancia: 1 Conta: 1234567-8", 20000L, "transferencia recebida - fulano de tal - nu pagamentos - ip", "FULANO DE TAL", "TRANSFERENCIA_ENTRADA", "ENTRADA", false, false),
        Caso("Aplica\u00e7\u00e3o RDB", -100000L, "aplicacao rdb", null, "INVESTIMENTO_APLICACAO", "INVESTIMENTO", false, false),
        Caso("Resgate RDB", 100000L, "resgate rdb", null, "INVESTIMENTO_RESGATE", "INVESTIMENTO", false, false),
        Caso("Pagamento de fatura", -154321L, "pagamento de fatura", null, "PAGAMENTO_FATURA", "FATURA", false, false),
        Caso("Estorno de compra no d\u00e9bito - LOJA FICTICIA", 2990L, "estorno de compra no debito - loja ficticia", null, "ESTORNO", "ENTRADA", false, false),
        Caso("Cashback Nubank - Programa Exemplo", 350L, "cashback nubank - programa exemplo", "PROGRAMA EXEMPLO", "BENEFICIO", "ENTRADA", false, false),
        Caso("D\u00e9bito em conta", -999L, "debito em conta", null, "NAO_IDENTIFICADA", "REVISAO", false, false),
        Caso("Sal\u00e1rio - EMPRESA FICTICIA S.A", 450000L, "salario - empresa ficticia s.a", "EMPRESA FICTICIA S.A", "RENDA", "ENTRADA", false, false),
    )

    private val probabilidades = listOf(
        "D\u00e9bito autom\u00e1tico - JUIZ DE FORA TRIP" to doubleArrayOf(0.004205483, 0.01566734, 0.02367924, 0.005784122, 0.01138426, 0.008640616, 0.007067405, 0.9142926, 0.009278936),
        "Transfer\u00eancia enviada pelo Pix - Fulano de Tal - \u2022\u2022\u2022.123.456-\u2022\u2022 - NU PAGAMENTOS - IP (0260) Ag\u00eancia: 1 Conta: 1234567-8" to doubleArrayOf(0.08612843, 0.08626991, 0.02945696, 0.1945002, 0.02286596, 0.07247142, 0.0725536, 0.2868439, 0.1489096),
    )

    @Test
    fun regexNoAparelhoDaOMesmoResultadoDoPython() {
        for (c in casos) {
            assertEquals(c.descricao, c.normalizada, NormalizadorDeDescricao.normalizar(c.descricao))
            assertEquals(c.descricao, c.estabelecimento, NormalizadorDeDescricao.estabelecimento(c.descricao))
            val r = RegrasDeNatureza.identificar(c.descricao, c.valorCentavos)
            assertEquals(c.descricao, c.natureza, r.natureza.name)
            assertEquals(c.descricao, c.tratamento, r.tratamento.name)
            assertEquals(c.descricao, c.sinalInconsistente, r.sinalInconsistente)
            assertEquals(c.descricao, c.pessoa, RegraDePessoa.ehPessoa(c.descricao))
        }
    }

    @Test
    fun modeloDoAssetDaAsMesmasProbabilidadesDoPython() {
        val contexto = ApplicationProvider.getApplicationContext<Context>()
        val modelo = com.example.financacelular.data.ClassificadorDoApp.abrir(contexto)
        for ((descricao, esperado) in probabilidades) {
            val p = modelo.probabilidades(descricao)
            assertEquals(esperado.size, p.size)
            for (i in p.indices) assertEquals("$descricao [$i]", esperado[i], p[i], 1e-6)
            assertTrue(kotlin.math.abs(p.sum() - 1.0) < 1e-9)
        }
    }
}
