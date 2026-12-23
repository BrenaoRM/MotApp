package com.example.financacelular.telas.assistente

import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.ia.conversa.Andamento
import com.example.financacelular.ia.conversa.GastoPedido
import com.example.financacelular.ia.conversa.Mensagem
import com.example.financacelular.ia.llm.EstadoModelo
import com.example.financacelular.ia.llm.ModeloDisponivel
import com.example.financacelular.ia.llm.ModoIa
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

/** O que a conversa e a folha da IA decidem mostrar, sem desenhar a tela. */
class ConversaNaTelaTest {
    private val pergunta = Mensagem(true, "Quanto gastei?")
    private val resposta = Mensagem(false, "R$ 10")

    private fun resumo(f: FimDaConversa) = listOf(f.aPensar, f.consultando != null, f.parcialSolta, f.opcoes.isNotEmpty(), f.itensDaLista)

    @Test
    fun pensandoSoAteOPrimeiroSinalDaResposta() {
        fun fim(andamento: Andamento?) = resumo(FimDaConversa(listOf(pergunta), true, andamento, listOf("a")))
        assertEquals(listOf(true, false, false, false, 2), fim(null))
        assertEquals(listOf(false, true, false, false, 2), fim(Andamento(consultando = "Somando outubro")))
        assertEquals(listOf(false, false, true, false, 2), fim(Andamento(parcial = "Você gas")))
    }

    @Test
    fun depoisDaPrimeiraFraseAParcialEntraNoBalaoDaResposta() {
        val fim = FimDaConversa(listOf(pergunta, resposta), true, Andamento(parcial = "E mais"), emptyList())
        assertEquals(listOf(false, false, false, false, 2), resumo(fim))
        assertEquals("E mais", fim.parcial)
    }

    @Test
    fun asOpcoesEsperamARespostaTerminar() {
        val opcoes = listOf("Outubro", "Novembro")
        assertEquals(emptyList<String>(), FimDaConversa(listOf(pergunta, resposta), true, null, opcoes).opcoes)
        assertEquals(listOf(false, false, false, true, 3), resumo(FimDaConversa(listOf(pergunta, resposta), false, null, opcoes)))
    }

    @Test
    fun oGastoSemDataEDeHojeESemDescricaoFicaSemDescricao() {
        val hoje = LocalDate.of(2026, 10, 20)
        val semNada = transacaoDoGasto(GastoPedido("", 3_000), 3_000, null, hoje)
        assertEquals(hoje, semNada.data)
        assertEquals(0L, semNada.categoriaId)
        assertNull(semNada.descricao)

        val completo = transacaoDoGasto(GastoPedido("cinema", 3_000, hoje.minusDays(1)), 3_000, Categoria(7, "Lazer", TipoTransacao.DESPESA), hoje)
        assertEquals(listOf<Any?>(hoje.minusDays(1), 7L, "cinema", TipoTransacao.DESPESA), listOf(completo.data, completo.categoriaId, completo.descricao, completo.tipo))
    }

    @Test
    fun aFolhaDaIaMarcaOTocadoDepoisOEmUsoDepoisOPrimeiro() {
        val padrao = ModeloDisponivel(modo = ModoIa.INTELIGENTE, arquivos = emptyList(), ramMinimaBytes = 0, tempoLimiteMs = 0)
        val completa = padrao.copy(modo = ModoIa.COMPLETA)
        val modelos = listOf(padrao, completa)
        assertEquals(padrao, modeloMarcado(modelos, tocado = null))
        assertEquals(completa, modeloMarcado(modelos, tocado = null, emUso = ModoIa.COMPLETA))
        assertEquals(padrao, modeloMarcado(modelos, tocado = ModoIa.INTELIGENTE, emUso = ModoIa.COMPLETA))
        assertEquals("o modo antigo saiu do catálogo", padrao, modeloMarcado(modelos, tocado = null, emUso = ModoIa.RAPIDA))
        assertNull(modeloMarcado(emptyList(), tocado = ModoIa.COMPLETA))
    }

    @Test
    fun aLinhaDeConfiguracoesDizOEstadoDaIa() {
        assertEquals("Baixando… 42%", textoDoEstadoIa(EstadoModelo.Baixando(ModoIa.COMPLETA, 0.429f)))
        assertEquals("Sem conexão · retoma sozinho", textoDoEstadoIa(EstadoModelo.Baixando(ModoIa.COMPLETA, 0.4f, semConexao = true)))
        assertEquals("Atualização necessária", textoDoEstadoIa(EstadoModelo.Antigo(ModoIa.COMPLETA)))
        assertEquals("Falhou · toque para tentar de novo", textoDoEstadoIa(EstadoModelo.Falhou(ModoIa.COMPLETA)))
    }
}
