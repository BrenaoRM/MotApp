package com.example.financacelular.dominio.importacao

import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ImportadorDeExtratoTest {
    private val importador = ImportadorDeExtrato(ModeloFalso.modelo)
    private val dia = LocalDate.of(2026, 11, 10)

    private val alimentacao = Categoria(1, "Alimentação", TipoTransacao.DESPESA)
    private val transporte = Categoria(2, "Transporte", TipoTransacao.DESPESA)
    private val outros = Categoria(3, "Outros", TipoTransacao.DESPESA)
    private val salario = Categoria(4, "Salário", TipoTransacao.RECEITA)
    private val freela = Categoria(5, "Freela", TipoTransacao.RECEITA)
    private val todas = listOf(alimentacao, transporte, outros, salario, freela)

    private val pessoa = "Transferência enviada pelo Pix - FULANO DE TAL - •••.123.456-•• - BANCO X (0001) Agência: 1 Conta: 1-2"
    private val recebida = "Transferência Recebida pelo Pix - BELTRANO SILVA - •••.222.333-•• - BANCO X (0001) Agência: 1 Conta: 1-2"

    private fun linha(desc: String, centavos: Long, id: String = "id-1", data: LocalDate = dia) =
        LinhaDoExtrato(2, data, centavos, id, desc)

    private fun ctx(
        categorias: List<Categoria> = todas,
        memoria: Map<Pair<String, TipoTransacao>, Long> = emptyMap(),
        proprias: Set<String> = emptySet(),
        importados: Set<String> = emptySet(),
        existentes: List<Transacao> = emptyList(),
        uso: Map<Long, Int> = emptyMap(),
    ) = ContextoDeImportacao(categorias, memoria, proprias, importados, existentes, uso)

    private fun um(desc: String, centavos: Long, c: ContextoDeImportacao = ctx()) =
        importador.sugerir(listOf(linha(desc, centavos)), c).single()

    @Test fun memoriaTemPrioridade() {
        val s = um("Compra no débito - PADARIA X", -400, ctx(memoria = mapOf(("padaria x" to TipoTransacao.DESPESA) to 2L)))
        assertEquals(2L, s.categoriaId)
        assertEquals(OrigemDaSugestao.MEMORIA, s.origem)
        assertFalse(s.incerta)
        assertTrue(s.marcada)
    }

    @Test fun modeloConfiante() {
        val s = um("Compra no débito - PADARIA X", -400)
        assertEquals(1L, s.categoriaId)
        assertEquals(OrigemDaSugestao.MODELO, s.origem)
        assertFalse(s.incerta)
        assertFalse(s.categoriaPorFallback)
        assertEquals(TipoTransacao.DESPESA, s.tipo)
        assertEquals("PADARIA X", s.estabelecimento)
        assertNull(s.aviso)
    }

    @Test fun pessoaViraTransferenciasParaPessoasMapeada() {
        val s = um(pessoa, -4000)
        assertEquals(OrigemDaSugestao.PESSOA, s.origem)
        assertEquals(3L, s.categoriaId) // sem categoria própria -> Outros
        assertEquals(Aviso.PESSOA, s.aviso)
        assertTrue(s.marcada)
        val com = um(pessoa, -4000, ctx(categorias = todas + Categoria(9, "Transferências para pessoas", TipoTransacao.DESPESA)))
        assertEquals(9L, com.categoriaId)
    }

    @Test fun modeloIncertoMarcaIncerta() {
        // "meio" divide a probabilidade entre Alimentação e Lazer: margem < 0,10
        val s = um("Compra no débito - MEIO", -400)
        assertEquals(OrigemDaSugestao.MODELO, s.origem)
        assertTrue(s.incerta)
        // palavra desconhecida: distribuição uniforme, abaixo de 0,30
        assertTrue(um("Compra no débito - LOJA ZZ", -400).incerta)
    }

    @Test fun investimentoEFaturaBloqueados() {
        val inv = um("Aplicação RDB", -80000)
        assertTrue(inv.bloqueada); assertFalse(inv.marcada); assertEquals(Aviso.INVESTIMENTO, inv.aviso)
        val res = um("Resgate RDB", 80000)
        assertTrue(res.bloqueada); assertFalse(res.marcada)
        assertEquals(TipoTransacao.RECEITA, res.tipo)
        val fat = um("Pagamento de fatura", -30000)
        assertTrue(fat.bloqueada); assertFalse(fat.marcada); assertEquals(Aviso.FATURA, fat.aviso)
    }

    @Test fun minhaContaDesmarcadaENaoViraPessoa() {
        val c = ctx(proprias = setOf("fulano de tal"))
        val s = um(pessoa, -4000, c)
        assertEquals(Aviso.MINHA_CONTA, s.aviso)
        assertFalse(s.marcada)
        assertFalse(s.bloqueada)
        assertTrue(s.origem != OrigemDaSugestao.PESSOA)
        val entrada = um(recebida.replace("BELTRANO SILVA", "FULANO DE TAL"), 4000, c)
        assertEquals(Aviso.MINHA_CONTA, entrada.aviso)
        assertFalse(entrada.marcada)
    }

    @Test fun reimportacaoMarcaJaImportado() {
        val s = um("Compra no débito - PADARIA X", -400, ctx(importados = setOf("id-1")))
        assertEquals(Aviso.JA_IMPORTADO, s.aviso)
        assertFalse(s.marcada)
    }

    @Test fun possivelDuplicataUmDia() {
        fun existente(d: LocalDate, valor: Long = 400, tipo: TipoTransacao = TipoTransacao.DESPESA) =
            Transacao(valorCentavos = valor, data = d, categoriaId = 1, tipo = tipo)
        fun aviso(e: Transacao) = um("Compra no débito - PADARIA X", -400, ctx(existentes = listOf(e))).aviso
        assertEquals(Aviso.POSSIVEL_DUPLICATA, aviso(existente(dia)))
        assertEquals(Aviso.POSSIVEL_DUPLICATA, aviso(existente(dia.minusDays(1))))
        assertEquals(Aviso.POSSIVEL_DUPLICATA, aviso(existente(dia.plusDays(1))))
        assertNull(aviso(existente(dia.plusDays(2))))
        assertNull(aviso(existente(dia.minusDays(2))))
        assertNull(aviso(existente(dia, valor = 401)))
        assertNull(aviso(existente(dia, tipo = TipoTransacao.RECEITA)))
        val s = um("Compra no débito - PADARIA X", -400, ctx(existentes = listOf(existente(dia))))
        assertFalse(s.marcada)
    }

    @Test fun sinalInconsistenteDesmarcado() {
        val s = um("Compra no débito - PADARIA X", 400)
        assertEquals(Aviso.SINAL_INCONSISTENTE, s.aviso)
        assertFalse(s.marcada)
        assertEquals(TipoTransacao.RECEITA, s.tipo)
    }

    @Test fun debitoEmContaMarcadoComOutrosIncerta() {
        val s = um("Débito em conta", -1500)
        assertEquals(OrigemDaSugestao.PADRAO, s.origem)
        assertEquals(3L, s.categoriaId)
        assertTrue(s.incerta)
        assertTrue(s.marcada)
        assertNull(s.aviso)
    }

    @Test fun receitaUsaMaisUsada() {
        val s = um(recebida, 10000, ctx(uso = mapOf(4L to 1, 5L to 3, 1L to 99)))
        assertEquals(5L, s.categoriaId)
        assertEquals(OrigemDaSugestao.RECEITA_MAIS_USADA, s.origem)
        assertTrue(s.marcada)
        val padrao = um(recebida, 10000)
        assertEquals(4L, padrao.categoriaId)
        assertEquals(OrigemDaSugestao.PADRAO, padrao.origem)
        val mem = um(recebida, 10000, ctx(memoria = mapOf(("beltrano silva" to TipoTransacao.RECEITA) to 5L)))
        assertEquals(OrigemDaSugestao.MEMORIA, mem.origem)
    }

    @Test fun receitaSemCategoriaFicaSemSugestao() {
        val s = um(recebida, 10000, ctx(categorias = listOf(alimentacao, outros)))
        assertNull(s.categoriaId)
        assertTrue(s.marcada)
    }

    @Test fun semOutrosUsaPrimeiraDespesa() {
        val s = um("Compra no débito - UBER", -2500, ctx(categorias = listOf(alimentacao, salario)))
        assertEquals(1L, s.categoriaId)
        assertEquals(OrigemDaSugestao.MODELO, s.origem)
        assertTrue(s.categoriaPorFallback)
    }

    @Test fun descricaoParaSalvarSemDadosPessoais() {
        val s = um(pessoa, -4000)
        assertEquals("Transferência enviada pelo Pix - FULANO DE TAL", s.descricaoParaSalvar)
    }

    // Extrato do Inter (fixture sintética): 0 pix enviado, 1-2 compras iguais, 3 resgate, 4 aplicação,
    // 5 pix recebido, 6 pix recebido devolvido.
    private fun inter() = LeitorDeExtrato.ler(
        checkNotNull(javaClass.classLoader!!.getResourceAsStream("ia/extrato/extrato_inter.csv")).use { it.readBytes() },
    ).linhas

    @Test fun interPixEnviadoETransferenciaComEstabelecimento() {
        val s = importador.sugerir(inter(), ctx())[0]
        assertEquals(NaturezaContabil.TRANSFERENCIA_SAIDA, s.natureza.natureza)
        assertEquals("FULANO DE TAL", s.estabelecimento)
        assertEquals("Pix enviado - FULANO DE TAL", s.descricaoParaSalvar)
    }

    @Test fun interCompraNoDebitoUsaCaudaCompleta() {
        val s = importador.sugerir(inter(), ctx())[1]
        assertEquals(NaturezaContabil.DESPESA, s.natureza.natureza)
        assertEquals("PADARIA EXEMPLO   CIDADE BRA", s.estabelecimento)
    }

    @Test fun interComprasIguaisAmbasMarcadas() {
        val s = importador.sugerir(inter(), ctx())
        assertTrue(s[1].marcada)
        assertTrue(s[2].marcada)
    }

    @Test fun interInvestimentoFicaBloqueado() {
        val s = importador.sugerir(inter(), ctx())
        for (i in listOf(3, 4)) {
            assertTrue(s[i].bloqueada)
            assertFalse(s[i].marcada)
            assertEquals(Aviso.INVESTIMENTO, s[i].aviso)
        }
    }

    @Test fun devolucaoDePixFicaParaRevisao() {
        val s = importador.sugerir(inter(), ctx())[6]
        assertTrue(s.natureza.sinalInconsistente)
        assertFalse(s.marcada)
        assertEquals(Aviso.SINAL_INCONSISTENTE, s.aviso)
    }

    @Test fun interReimportadoMarcaJaImportado() {
        val linhas = inter()
        val s = importador.sugerir(linhas, ctx(importados = setOf(linhas[0].identificador)))[0]
        assertEquals(Aviso.JA_IMPORTADO, s.aviso)
        assertFalse(s.marcada)
    }
}
