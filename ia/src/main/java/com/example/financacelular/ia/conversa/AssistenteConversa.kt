package com.example.financacelular.ia.conversa

import com.example.financacelular.ia.calculos.Carteira
import com.example.financacelular.ia.calculos.DadosDaConversa
import com.example.financacelular.ia.calculos.Fato
import com.example.financacelular.ia.calculos.Intencao
import com.example.financacelular.ia.calculos.ItemDoFato
import com.example.financacelular.ia.calculos.RespondedorDePerguntas
import com.example.financacelular.ia.calculos.TipoValor
import com.example.financacelular.ia.llm.MotorDeTexto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.security.MessageDigest
import java.time.YearMonth

/**
 * Uma troca já feita: a pergunta, o pedaço do prompt que ela ocupa (do turno da pessoa até a resposta, como o modelo
 * escreveu) e os resultados das funções, que continuam citáveis.
 */
data class TrocaCinco(val pergunta: String, val texto: String, val fatos: List<Fato>)

sealed interface EventoConversa {
    /** Já conferida; a tela acrescenta. [novaLinha] = começa numa linha própria. */
    data class Frase(val texto: String, val novaLinha: Boolean = false) : EventoConversa

    /** A frase que está sendo escrita, com os números escondidos; vazio quando não há nenhuma. */
    data class Parcial(val texto: String) : EventoConversa

    /** O app vai calcular o que a chamada pede. */
    data class Consultando(val chamada: ChamadaCinco) : EventoConversa

    /** A tela mostra o cartão Registrar/Editar com o que veio na chamada; nada foi gravado. */
    data class RegistrarGasto(val chamada: ChamadaCinco) : EventoConversa

    /**
     * [fatos] = de onde vieram os números desta resposta; [descartadas] = trocas antigas que saíram da conversa;
     * [opcoes] = respostas prontas quando faltou uma informação.
     */
    data class Fim(
        val troca: TrocaCinco, val fatos: List<Fato>, val descartadas: Int, val opcoes: List<String> = emptyList(),
    ) : EventoConversa

    /** Nada foi mostrado e o modelo falhou: a tela responde pelo sistema atual. */
    data object UsarSistemaAtual : EventoConversa
}

/** O aviso mostrado enquanto o app calcula o que a [chamada] pede. */
fun textoDaConsulta(chamada: ChamadaCinco): String {
    val categoria = chamada.args["categoria"]?.let { " com $it" }.orEmpty()
    return when (chamada.funcao) {
        "consultar" ->
            if (chamada.args["tipo"] == "receita") "Olhando seus ganhos…" else "Olhando seus gastos$categoria…"
        "fatura" -> "Olhando a fatura" + chamada.args["cartao"]?.let { " do $it" }.orEmpty() + "…"
        "cartoes" -> "Olhando seus cartões…"
        "parcelas" -> "Olhando suas parcelas…"
        "orcamentos" -> "Olhando seus orçamentos…"
        "recorrentes" -> "Olhando suas contas fixas…"
        "metas" -> "Olhando suas metas…"
        "investimentos" -> "Olhando seus investimentos…"
        "agenda" -> "Olhando sua agenda…"
        "saldo" -> "Somando o seu saldo…"
        "poupanca" -> "Vendo quanto sobrou…"
        "atipicos" -> "Procurando gastos fora do padrão…"
        "explicar_mudanca" -> "Comparando os meses…"
        "divergencias" -> "Comparando com os meses anteriores…"
        "projecao_mes" -> "Estimando o fim do mês…"
        "resumo_do_mes" -> "Resumindo o mês…"
        "como_economizar" -> "Procurando onde economizar…"
        "posso_gastar", "simular" -> "Fazendo as contas…"
        else -> "Calculando…"
    }
}

/**
 * A conversa do contrato 5: o modelo responde direto ou chama funções; o app calcula e devolve o resultado, e o modelo
 * continua. Cada frase com número só aparece se o [Verificador] achar os valores no resumo, nos resultados da conversa
 * ou no que a pessoa disse; a reprovada some sozinha.
 *
 * O flow é frio: cancelar o collect cancela a geração em andamento.
 */
class AssistenteConversa(
    private val motor: MotorDeTexto, private val contrato: ContratoCinco, private val tempoLimiteMs: Long,
    /** Onde guardar o começo já processado; null = não guardar em arquivo. */
    private val pasta: File? = null,
    /** O que muda o estado processado (app, modelo, contexto): outro valor, outro arquivo. */
    private val identidade: String = "",
) {
    private val ferramentas = FerramentasCinco(contrato)

    private sealed interface Interno {
        class Pedaco(val texto: String) : Interno
        /** Acabou uma geração; [chamadas] vazio = era a resposta. */
        class FimDaRodada(val chamadas: List<ChamadaCinco>) : Interno
        class Resultado(val fato: Fato, val funcao: String) : Interno
        class Terminou(val troca: String) : Interno
    }

    private fun comeco(dados: DadosDaConversa): Pair<Fato, String> {
        val resumo = ResumoParaIa.montar(dados)
        return resumo to contrato.prefixo(resumo.frase)
    }

    /** Processa o começo da conversa antes da primeira pergunta. */
    suspend fun preparar(dados: DadosDaConversa) = prepararComeco(comeco(dados).second)

    /** Primeiro o trecho que nunca muda, depois o da pessoa: com dados novos, só o resumo é processado de novo. */
    private suspend fun prepararComeco(prefixo: String) {
        val fixo = contrato.comecoFixo()
        motor.preparar(fixo, arquivo("fixo", fixo))
        motor.preparar(prefixo, arquivo("resumo", prefixo))
    }

    /** O arquivo do estado de [texto]; os do mesmo [nivel] feitos de outro texto ou outro modelo saem. */
    private fun arquivo(nivel: String, texto: String): File? {
        val onde = pasta ?: return null
        onde.mkdirs()
        val resumo = MessageDigest.getInstance("SHA-256").digest("$identidade\n$texto".toByteArray())
        val nome = "comeco-$nivel-" + resumo.take(8).joinToString("") { "%02x".format(it) } + ".bin"
        onde.listFiles()?.filter { it.name.startsWith("comeco-$nivel-") && it.name != nome }?.forEach { it.delete() }
        return File(onde, nome)
    }

    fun responder(pergunta: String, conversa: List<TrocaCinco>, dados: DadosDaConversa): Flow<EventoConversa> = flow {
        val (resumo, prefixo) = comeco(dados)
        val descartadas = quantasDescartar(prefixo, conversa)
        val doPrompt = conversa.drop(descartadas)
        val citaveis = ArrayList<Fato>()
        citaveis += resumo
        conversa.forEach { citaveis += it.fatos }
        citaveis += CONHECIMENTO_GERAL
        citaveis += ditosPelaPessoa(conversa.map { it.pergunta } + pergunta)

        coroutineScope {
            val canal = Channel<Interno>(Channel.UNLIMITED)
            val geracao = launch {
                try {
                    withTimeoutOrNull(tempoLimiteMs) { gerar(pergunta, prefixo, doPrompt, dados, canal) }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // sem Terminou: o que já saiu fica; sem nada mostrado, vai para o sistema atual
                } finally {
                    canal.close()
                }
            }

            val bruto = StringBuilder()
            var consumido = 0
            var fimDaAnterior = 0
            var parcial = ""
            var periodo: String? = null
            var mostrou = false
            var mostrouNumero = false
            var reprovou = false
            var terminou: Interno.Terminou? = null
            val resultados = ArrayList<Fato>()
            val consultados = ArrayList<Fato>() // os que são fonte de número: nem problema, nem o aviso do cartão
            val ditas = HashSet<String>()

            suspend fun emitirEmTopicos(frase: String, novaLinha: Boolean) {
                emTopicos(frase).forEachIndexed { i, parte -> emit(EventoConversa.Frase(parte, novaLinha || i > 0)) }
            }

            suspend fun conferir(frase: String, novaLinha: Boolean) {
                val temNumero = frase.any { it.isDigit() }
                if (temNumero) {
                    val (ok, novo) = Verificador.verificarFrase(frase, citaveis, periodo, dados.mesAtual, dados.hoje.year)
                    if (!ok) {
                        reprovou = true
                        return
                    }
                    periodo = novo
                }
                if (!ditas.add(AssistenteLlm.normalizada(frase))) return
                mostrou = true
                mostrouNumero = mostrouNumero || temNumero
                emitirEmTopicos(frase, novaLinha)
            }

            suspend fun mostrarParcial(texto: String) {
                if (texto == parcial) return
                parcial = texto
                emit(EventoConversa.Parcial(texto))
            }

            /** Confere as frases completas do que é visível; no [fim] da geração, também a última, se não foi cortada. */
            suspend fun ler(fim: Boolean) {
                val visivel = semChamada(bruto.toString())
                while (true) {
                    val (frase, depois) = AssistenteLlm.proximaFrase(visivel, consumido) ?: break
                    val inicio = visivel.indexOf(frase, consumido)
                    val novaLinha = '\n' in visivel.substring(fimDaAnterior, inicio)
                    consumido = depois
                    fimDaAnterior = inicio + frase.length
                    mostrarParcial("")
                    conferir(frase, novaLinha)
                }
                val resto = visivel.substring(minOf(consumido, visivel.length)).trim()
                if (!fim) {
                    mostrarParcial(esconder(resto))
                    return
                }
                mostrarParcial("")
                if (resto.isNotEmpty() && (resto.last() in TERMINAM || resto.startsWith("- "))) {
                    val novaLinha = '\n' in visivel.substring(fimDaAnterior, visivel.indexOf(resto, consumido))
                    conferir(resto, novaLinha)
                }
            }

            for (m in canal) {
                when (m) {
                    is Interno.Pedaco -> {
                        bruto.append(m.texto)
                        ler(fim = false)
                    }
                    is Interno.FimDaRodada -> {
                        ler(fim = true)
                        bruto.clear()
                        consumido = 0
                        fimDaAnterior = 0
                        for (c in m.chamadas) {
                            if (contrato.problema(c, ferramentas.nomes(dados)) != null) continue
                            if (c.funcao == "registrar_gasto") emit(EventoConversa.RegistrarGasto(c))
                            else emit(EventoConversa.Consultando(c))
                        }
                    }
                    is Interno.Resultado -> {
                        citaveis += m.fato
                        resultados += m.fato
                        if (!ehProblema(m.fato) && m.funcao != "registrar_gasto") consultados += m.fato
                    }
                    is Interno.Terminou -> terminou = m
                }
            }
            geracao.join()
            mostrarParcial("")

            // a pergunta pedia número e nenhuma frase com número passou, ou nada foi escrito: vale a linha que o app calculou
            if (reprovou && !mostrouNumero || !mostrou) {
                for (f in consultados) for (linha in f.frase.lines()) {
                    if (ditas.add(AssistenteLlm.normalizada(linha))) {
                        mostrou = true
                        emitirEmTopicos(linha, novaLinha = true)
                    }
                }
            }
            if (!mostrou) {
                emit(EventoConversa.UsarSistemaAtual)
                return@coroutineScope
            }
            // gerada pela metade (tempo ou falha), a troca não entra na conversa
            val t = terminou ?: return@coroutineScope
            val troca = TrocaCinco(pergunta, t.troca, resultados.toList())
            emit(EventoConversa.Fim(troca, consultados, descartadas, opcoes(resultados, dados)))
        }
    }

    /** Roda na coroutine filha: gera, executa as chamadas e gera de novo, até a resposta. */
    private suspend fun gerar(
        pergunta: String, prefixo: String, anteriores: List<TrocaCinco>, dados: DadosDaConversa, canal: Channel<Interno>,
    ) {
        prepararComeco(prefixo)
        val gramatica = contrato.gramatica(dados.mesAtual, ferramentas.nomes(dados))
        val turno = contrato.turnoDoUsuario(pergunta)
        val inicio = prefixo + anteriores.joinToString("") { it.texto }
        val troca = StringBuilder(turno)
        for (rodada in 1..MAX_RODADAS) {
            troca.append(ContratoCinco.ABRE_RESPOSTA)
            val ultima = rodada == MAX_RODADAS
            // aoPedaco roda na thread do motor: trySend no canal sem limite nunca bloqueia
            val saida = motor.continuar(
                inicio + troca, gramatica.takeUnless { ultima }, MAX_TOKENS, prefixo,
            ) { canal.trySend(Interno.Pedaco(it)) }
            val lidas = if (ultima) emptyList() else contrato.lerChamadas(saida)
            val planosAnteriores = anteriores.map { contrato.lerChamadas(it.texto) }
            val chamadas = ajustarChamadasCinco(pergunta, lidas, dados.hoje, ::ordemDosParametros, planosAnteriores, anteriores.map { it.pergunta })
            // com o plano ajustado, o que o modelo vê no histórico é o plano que foi executado
            val escrito = if (chamadas == lidas) saida else contrato
                .turnoDoAssistente(saida.substringBefore(ABRE_CHAMADA).trim(), chamadas)
                .removePrefix(ContratoCinco.ABRE_RESPOSTA).removeSuffix(FIM)
            troca.append(escrito).append(FIM)
            canal.send(Interno.FimDaRodada(chamadas))
            if (chamadas.isEmpty()) break
            val fatos = chamadas.map { cortado(ferramentas.executar(it, dados)) }.toMutableList()
            val somaFaturas = somaDasFaturasPedida(pergunta, chamadas, dados)
            val chamadasComSoma = if (somaFaturas == null) chamadas else chamadas + chamadas.last()
            if (somaFaturas != null) fatos += somaFaturas
            fatos.forEachIndexed { i, f -> canal.send(Interno.Resultado(f, chamadasComSoma[i].funcao)) }
            troca.append(contrato.turnoDosResultados(fatos.map { it.frase }))
        }
        canal.send(Interno.Terminou(troca.toString()))
    }

    /** Duas faturas de meses diferentes e a pergunta pede a soma: o resultado a mais é a soma, feita pelo app. */
    private fun somaDasFaturasPedida(pergunta: String, chamadas: List<ChamadaCinco>, dados: DadosDaConversa): Fato? {
        val faturas = chamadas.filter { it.funcao == "fatura" }
        if (faturas.size < 2 || !Regex("\\b(soma|somar|somando|total)\\b").containsMatchIn(soPalavras(pergunta))) return null
        val meses = faturas.map { c ->
            when (val m = c.args["mes"]) {
                null, "atual" -> dados.mesAtual
                "anterior" -> dados.mesAtual.minusMonths(1)
                "proximo" -> dados.mesAtual.plusMonths(1)
                else -> runCatching { YearMonth.parse(m) }.getOrNull() ?: return null
            }
        }.distinct()
        return Carteira.somaDasFaturas(meses, dados)
    }

    private fun ordemDosParametros(funcao: String): List<String> =
        if (funcao in contrato.nomesDasFuncoes()) contrato.ordemDosParametros(funcao) else emptyList()

    /** Resultado grande demais não cabe no contexto: ficam as primeiras linhas. */
    private fun cortado(f: Fato): Fato {
        if (f.frase.length <= MAX_RESULTADO) return f
        val corte = f.frase.lastIndexOf('\n', MAX_RESULTADO).takeIf { it > 0 } ?: MAX_RESULTADO
        return f.copy(frase = f.frase.substring(0, corte))
    }

    /** Quando as trocas antigas passam do espaço que sobra no contexto, saem em bloco, até sobrar metade dele. */
    private fun quantasDescartar(prefixo: String, conversa: List<TrocaCinco>): Int {
        val espaco = (MAX_ENTRADA - prefixo.length).coerceIn(0, MAX_CONVERSA)
        var tamanho = conversa.sumOf { it.texto.length }
        if (tamanho <= espaco) return 0
        var n = 0
        while (n < conversa.size && tamanho > espaco / 2) tamanho -= conversa[n++].texto.length
        // a mais recente fica, se couber
        if (n == conversa.size && n > 0 && conversa.last().texto.length <= espaco) n--
        return n
    }

    private fun ditosPelaPessoa(perguntas: List<String>): Fato {
        val itens = perguntas.flatMap { p -> NUMERO.findAll(p).map { it.value }.toList() }.distinct().flatMap { n ->
            TipoValor.entries.map { ItemDoFato(null, it, n) }
        }
        return Fato(Intencao.CONSULTAR, null, "", itens)
    }

    /** Respostas prontas para o último dado que faltou. */
    private fun opcoes(resultados: List<Fato>, dados: DadosDaConversa): List<String> {
        val falta = resultados.lastOrNull { it.frase.startsWith("FALTA:") }?.frase?.substringAfter(": ") ?: return emptyList()
        val nomes = ferramentas.nomes(dados)
        return when (falta) {
            "periodo" -> listOf("Este mês", "Mês passado", "Últimos 3 meses")
            "cartao" -> nomes.cartoes.take(MAX_OPCOES)
            "categoria" -> {
                val base = RespondedorDePerguntas.Base(dados.transacoes, dados.categorias, dados.hoje)
                base.porCategoria(dados.mesAtual).map { base.nome(it.first) }.filter { it in nomes.gastos }
                    .ifEmpty { nomes.gastos }.take(MAX_OPCOES - 1)
            }
            "percentual" -> listOf("10%", "20%", "30%")
            else -> emptyList()
        }
    }

    private fun ehProblema(f: Fato) = f.frase.startsWith("FALTA:") || f.frase.startsWith("ERRO:")

    private companion object {
        const val MAX_RODADAS = 3
        const val MAX_OPCOES = 4
        const val MAX_TOKENS = 400
        const val MAX_RESULTADO = 1_200
        /** Em caracteres (uns 3,3 por token), para um contexto de 4096 com folga para resultados e resposta. */
        const val MAX_ENTRADA = 10_000
        const val MAX_CONVERSA = 3_000
        const val FIM = "<|im_end|>\n"
        const val ABRE_CHAMADA = "<tool_call>"
        const val TERMINAM = ".!?…)"
        val NUMERO = Regex("""[0-9]+(?:\.[0-9]{3})*(?:,[0-9]+)?""")
        val A_ESCONDER = Regex("""(R\$ ?)?[0-9](?:[0-9.,/]*[0-9])?(?: ?%)?""")

        /** Regras e percentuais de conhecimento geral (50/30/20, 10%, 3 a 6 meses de reserva); dinheiro nunca. */
        val CONHECIMENTO_GERAL = Fato(
            Intencao.COMO_ECONOMIZAR, null, "",
            listOf("50", "30", "20", "3", "6").map { ItemDoFato(null, TipoValor.NUMERO, it) } +
                listOf("10", "20", "30", "50").map { ItemDoFato(null, TipoValor.PORCENTO, it) },
        )

        /** O que a pessoa pode ver: tudo antes de uma chamada, sem um começo de `<tool_call>` ainda incompleto. */
        fun semChamada(texto: String): String {
            val chamada = texto.indexOf(ABRE_CHAMADA)
            if (chamada >= 0) return texto.substring(0, chamada).trimEnd()
            val abre = texto.lastIndexOf('<')
            return if (abre >= 0 && ABRE_CHAMADA.startsWith(texto.substring(abre))) texto.substring(0, abre) else texto
        }

        fun esconder(texto: String): String =
            A_ESCONDER.replace(texto) { if (it.groups[1] != null) "R$ …" else "…" }
    }
}
