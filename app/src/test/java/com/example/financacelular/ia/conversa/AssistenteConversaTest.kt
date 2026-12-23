package com.example.financacelular.ia.conversa

import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao
import com.example.financacelular.ia.GoldenIa
import com.example.financacelular.ia.calculos.DadosDaConversa
import com.example.financacelular.ia.llm.MotorDeTexto
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import kotlin.io.path.createTempDirectory

class AssistenteConversaTest {
    private val contrato = ContratoCinco(GoldenIa.asset("llm/contrato5.json").readText(Charsets.UTF_8))
    private val categorias = listOf(Categoria(1, "Comida", TipoTransacao.DESPESA), Categoria(2, "Salário", TipoTransacao.RECEITA))
    private fun t(id: Long, reais: Long, mes: Int, categoria: Long = 1, tipo: TipoTransacao = TipoTransacao.DESPESA) = Transacao(
        id = id, valorCentavos = reais * 100, data = LocalDate.of(2026, mes, 5), categoriaId = categoria, tipo = tipo,
    )

    private val dados = DadosDaConversa(
        listOf(t(1, 900, 11), t(2, 700, 10), t(3, 3000, 11, 2, TipoTransacao.RECEITA)), categorias,
        emptyList(), emptyList(), emptyList(), emptyList(), YearMonth.of(2026, 11), LocalDate.of(2026, 11, 20),
    )

    private class Geracao(val prompt: String, val gramatica: String?, val prefixo: String)

    /** Devolve as saídas na ordem, em pedaços de poucos caracteres; sem mais saídas, falha como o motor falharia. */
    private class MotorFalso(vararg saidas: String) : MotorDeTexto {
        private val fila = ArrayDeque(saidas.toList())
        val geracoes = ArrayList<Geracao>()
        val preparados = ArrayList<Pair<String, File?>>()

        override suspend fun preparar(prefixo: String, arquivo: File?) {
            preparados += prefixo to arquivo
        }

        override suspend fun gerar(prompt: String, gramatica: String?, maxTokens: Int, prefixo: String, aoPedaco: (String) -> Unit): String {
            geracoes += Geracao(prompt, gramatica, prefixo)
            val saida = fila.removeFirstOrNull() ?: error("sem saída")
            saida.chunked(3).forEach(aoPedaco)
            return saida
        }

        override fun liberar() = Unit
    }

    private fun perguntar(motor: MotorFalso, pergunta: String, conversa: List<TrocaCinco> = emptyList()) = runBlocking {
        AssistenteConversa(motor, contrato, 10_000).responder(pergunta, conversa, dados).toList()
    }

    private fun List<EventoConversa>.frases() = filterIsInstance<EventoConversa.Frase>().map { it.texto }
    private fun List<EventoConversa>.fim() = filterIsInstance<EventoConversa.Fim>().single()

    private val chamada = "<tool_call>\n<function=consultar>\n<parameter=periodo>\nanterior\n</parameter>\n</function>\n</tool_call>"

    @Test fun respostaDiretaDeixaSoAsFrasesComNumeroComprovado() {
        val motor = MotorFalso("Seu mês vai bem. Em novembro você gastou R$ 900. Isso dá R$ 5.555 a mais. Quer ver as categorias?")
        val eventos = perguntar(motor, "como tá meu mês?")
        assertEquals(listOf("Seu mês vai bem.", "Em novembro você gastou R$ 900.", "Quer ver as categorias?"), eventos.frases())
        val prefixo = contrato.prefixo(ResumoParaIa.montar(dados).frase)
        val g = motor.geracoes.single()
        assertEquals(prefixo, g.prefixo)
        assertEquals(prefixo + contrato.turnoDoUsuario("como tá meu mês?") + ContratoCinco.ABRE_RESPOSTA, g.prompt)
        assertTrue(g.gramatica!!.startsWith("root ::= chamada"))
        assertTrue(eventos.last() is EventoConversa.Fim)
        assertTrue(eventos.fim().fatos.isEmpty())
    }

    @Test fun chamadaDeFuncaoExecutaEVoltaParaOModelo() {
        val motor = MotorFalso(chamada, "Em outubro foram R$ 700.")
        val eventos = perguntar(motor, "e no mês passado?")
        assertEquals("consultar", eventos.filterIsInstance<EventoConversa.Consultando>().single().chamada.funcao)
        assertEquals(listOf("Em outubro foram R$ 700."), eventos.frases())
        val (primeira, segunda) = motor.geracoes
        val esperado = primeira.prompt + chamada + "<|im_end|>\n" +
            contrato.turnoDosResultados(listOf("Em outubro você gastou R$ 700.")) + ContratoCinco.ABRE_RESPOSTA
        assertEquals(esperado, segunda.prompt)
        assertEquals(listOf("Em outubro você gastou R$ 700."), eventos.fim().fatos.map { it.frase })
        // a troca guardada é o pedaço do prompt entre o começo fixo e a próxima pergunta
        assertEquals(esperado.removePrefix(primeira.prefixo) + "Em outubro foram R$ 700.<|im_end|>\n", eventos.fim().troca.texto)
    }

    @Test fun textoDaChamadaNaoAparece() {
        val eventos = perguntar(MotorFalso("Vou olhar.\n\n$chamada", "Pronto."), "e antes?")
        assertEquals(listOf("Vou olhar.", "Pronto."), eventos.frases())
        val parciais = eventos.filterIsInstance<EventoConversa.Parcial>().map { it.texto }
        assertTrue(parciais.toString(), parciais.none { "<" in it || "function" in it })
    }

    @Test fun fraseEmAndamentoEscondeOsNumeros() {
        val eventos = perguntar(MotorFalso("Em novembro você gastou R$ 900, dia 5."), "quanto?")
        val parciais = eventos.filterIsInstance<EventoConversa.Parcial>().map { it.texto }
        assertTrue(parciais.toString(), parciais.isNotEmpty() && parciais.none { p -> p.any { it.isDigit() } })
        assertTrue(parciais.toString(), parciais.any { "R$ …, dia …" in it })
    }

    @Test fun semNenhumaFraseComNumeroAprovadaEntraALinhaDoResultado() {
        val eventos = perguntar(MotorFalso(chamada, "Foram R$ 9.999."), "e no mês passado?")
        assertEquals(listOf("Em outubro você gastou R$ 700."), eventos.frases())
    }

    @Test fun faltandoPeriodoOModeloPergunta() {
        val semPeriodo = "<tool_call>\n<function=consultar>\n</function>\n</tool_call>"
        val eventos = perguntar(MotorFalso(semPeriodo, "De qual período?"), "quanto gastei?")
        assertEquals(listOf("De qual período?"), eventos.frases())
        assertTrue(eventos.filterIsInstance<EventoConversa.Consultando>().isEmpty())
        assertTrue("FALTA: periodo" in eventos.fim().troca.texto)
        assertTrue(eventos.fim().fatos.isEmpty())
    }

    @Test fun oQueFaltaViraOpcoesDeResposta() {
        fun opcoes(chamada: String) = perguntar(MotorFalso("<tool_call>\n$chamada\n</tool_call>", "Qual?"), "e aí?").fim().opcoes
        assertEquals(listOf("Este mês", "Mês passado", "Últimos 3 meses"), opcoes("<function=consultar>\n</function>"))
        assertEquals(
            listOf("Comida"),
            opcoes("<function=simular>\n<parameter=percentual>\n10\n</parameter>\n</function>"),
        )
        assertEquals(
            listOf("10%", "20%", "30%"),
            opcoes("<function=simular>\n<parameter=categoria>\nComida\n</parameter>\n</function>"),
        )
        assertEquals(emptyList<String>(), opcoes("<function=posso_gastar>\n</function>"))
        assertEquals(emptyList<String>(), perguntar(MotorFalso("Oi."), "oi").fim().opcoes)
    }

    @Test fun cadaConsultaTemUmAvisoProprio() {
        fun aviso(funcao: String, vararg args: Pair<String, String>) = textoDaConsulta(ChamadaCinco(funcao, mapOf(*args)))
        assertEquals("Olhando a fatura do Nubank…", aviso("fatura", "cartao" to "Nubank"))
        assertEquals("Olhando a fatura…", aviso("fatura"))
        assertEquals("Olhando seus gastos…", aviso("consultar"))
        assertEquals("Olhando seus ganhos…", aviso("consultar", "tipo" to "receita"))
        assertEquals("Olhando suas metas…", aviso("metas"))
        val funcoes = listOf(
            "poupanca", "atipicos", "explicar_mudanca", "cartoes", "parcelas", "divergencias", "projecao_mes",
            "resumo_do_mes", "como_economizar", "orcamentos", "recorrentes", "investimentos", "agenda", "saldo",
            "posso_gastar", "simular",
        )
        assertTrue(funcoes.map { aviso(it) }.all { it.endsWith("…") && it != "Calculando…" })
    }

    @Test fun registrarGastoAbreOCartao() {
        val registrar = "<tool_call>\n<function=registrar_gasto>\n<parameter=valor>\n12\n</parameter>\n</function>\n</tool_call>"
        val eventos = perguntar(MotorFalso(registrar, "Confira o cartão antes de salvar."), "lanche 12")
        assertEquals(mapOf("valor" to "12"), eventos.filterIsInstance<EventoConversa.RegistrarGasto>().single().chamada.args)
        assertEquals(listOf("Confira o cartão antes de salvar."), eventos.frases())
    }

    @Test fun falhaAntesDeMostrarVaiParaOSistemaAtual() {
        assertEquals(listOf<EventoConversa>(EventoConversa.UsarSistemaAtual), perguntar(MotorFalso(), "oi"))
    }

    @Test fun numerosDeTrocasAnterioresEDaPessoaContinuamCitaveis() {
        val primeira = perguntar(MotorFalso(chamada, "Em outubro foram R$ 700."), "e no mês passado?").fim().troca
        val motor = MotorFalso("Em outubro foram R$ 700, como eu disse. Guardando R$ 250 por mês você chega lá.")
        val eventos = perguntar(motor, "e se eu guardar 250?", listOf(primeira))
        assertEquals(2, eventos.frases().size)
        val prefixo = motor.geracoes.single().prefixo
        assertEquals(
            prefixo + primeira.texto + contrato.turnoDoUsuario("e se eu guardar 250?") + ContratoCinco.ABRE_RESPOSTA,
            motor.geracoes.single().prompt,
        )
    }

    @Test fun numerosDeConhecimentoGeralPassamMasDinheiroInventadoNao() {
        val eventos = perguntar(
            MotorFalso("A regra 50/30/20 ajuda. Guarde de 3 a 6 meses de gastos. Comece com R$ 50."), "como economizar?",
        )
        assertEquals(listOf("A regra 50/30/20 ajuda.", "Guarde de 3 a 6 meses de gastos."), eventos.frases())
    }

    @Test fun listaEmLinhasMantemAsQuebras() {
        val eventos = perguntar(MotorFalso("Suas categorias:\n- Comida R$ 900\n- nada mais"), "quais?")
        val frases = eventos.filterIsInstance<EventoConversa.Frase>()
        assertEquals(listOf("Suas categorias:", "- Comida R$ 900", "- nada mais"), frases.map { it.texto })
        assertEquals(listOf(false, true, true), frases.map { it.novaLinha })
    }

    @Test fun respostaCortadaNoMeioNaoMostraOPedaco() {
        val eventos = perguntar(MotorFalso("Tudo certo. Em novembro você gast"), "oi")
        assertEquals(listOf("Tudo certo."), eventos.frases())
    }

    @Test fun modeloQueSoRepeteChamadasDeixaAParecerOResultado() {
        val eventos = perguntar(MotorFalso(chamada, chamada, chamada), "e antes?")
        assertEquals(listOf("Em outubro você gastou R$ 700."), eventos.frases())
    }

    @Test fun naUltimaRodadaAGramaticaSai() {
        val motor = MotorFalso(chamada, chamada, "Pronto.")
        perguntar(motor, "e antes?")
        assertEquals(3, motor.geracoes.size)
        assertNull(motor.geracoes.last().gramatica)
    }

    @Test fun conversaGrandePerdeAsTrocasMaisAntigas() {
        val antigas = (1..8).map { TrocaCinco("pergunta $it", "<|im_start|>user\ntroca $it " + "x".repeat(500) + "<|im_end|>\n", emptyList()) }
        val motor = MotorFalso("Certo.")
        val fim = perguntar(motor, "e agora?", antigas).fim()
        val prompt = motor.geracoes.single().prompt
        assertTrue(fim.descartadas > 0 && fim.descartadas < 8)
        assertTrue("troca ${fim.descartadas} " !in prompt && "troca ${fim.descartadas + 1} " in prompt && "troca 8 " in prompt)
        val curtas = antigas.take(2)
        assertEquals(0, perguntar(MotorFalso("Certo."), "e agora?", curtas).fim().descartadas)
    }

    @Test fun prepararProcessaOComecoFixoEDepoisODaPessoa() {
        val motor = MotorFalso()
        runBlocking { AssistenteConversa(motor, contrato, 10_000).preparar(dados) }
        val prefixo = contrato.prefixo(ResumoParaIa.montar(dados).frase)
        assertEquals(listOf(contrato.comecoFixo() to null, prefixo to null), motor.preparados)
        assertTrue(motor.geracoes.isEmpty())
    }

    @Test fun cadaPerguntaGaranteOComecoAntesDeGerar() {
        val motor = MotorFalso("Oi.")
        perguntar(motor, "oi")
        assertEquals(listOf(contrato.comecoFixo(), motor.geracoes.single().prefixo), motor.preparados.map { it.first })
    }

    @Test fun osArquivosDoComecoTrocamComOModeloEComOsDadosESobraUmDeCada() {
        val pasta = createTempDirectory("comeco").toFile()
        fun arquivos(identidade: String, d: DadosDaConversa): List<File> {
            val motor = MotorFalso()
            runBlocking { AssistenteConversa(motor, contrato, 10_000, pasta, identidade).preparar(d) }
            return motor.preparados.map { it.second!!.apply { writeText("estado") } }
        }
        val primeiro = arquivos("modelo A", dados)
        assertTrue(primeiro.all { it.parentFile == pasta })
        assertEquals(primeiro, arquivos("modelo A", dados))
        // dados novos: só o arquivo do resumo muda, e o antigo sai
        val outrosDados = arquivos("modelo A", dados.copy(nome = "Ana"))
        assertEquals(primeiro[0], outrosDados[0])
        assertTrue(primeiro[1] != outrosDados[1] && !primeiro[1].exists())
        val outroModelo = arquivos("modelo B", dados)
        assertTrue(outroModelo[0] != primeiro[0] && !primeiro[0].exists())
        assertEquals(outroModelo.toSet(), pasta.listFiles()!!.toSet())
        pasta.deleteRecursively()
    }
}
