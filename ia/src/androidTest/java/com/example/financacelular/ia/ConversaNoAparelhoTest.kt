package com.example.financacelular.ia

import android.content.Context
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.financacelular.dominio.modelo.CartaoEntity
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.DespesaRecorrente
import com.example.financacelular.dominio.modelo.FormaPagamento
import com.example.financacelular.dominio.modelo.Meta
import com.example.financacelular.dominio.modelo.Orcamento
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao
import com.example.financacelular.ia.calculos.DadosDaConversa
import com.example.financacelular.ia.conversa.AssistenteConversa
import com.example.financacelular.ia.conversa.ContratoCinco
import com.example.financacelular.ia.conversa.EventoConversa
import com.example.financacelular.ia.conversa.TrocaCinco
import com.example.financacelular.ia.llm.MotorDeTexto
import com.example.financacelular.ia.llm.MotorLlm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import kotlin.random.Random

/**
 * A conversa do contrato 5 no aparelho, com dados inventados. Antes: `adb push <modelo>.gguf
 * /data/local/tmp/motapp-teste.gguf` (e, se houver, `motapp-teste-adaptador.gguf`). Só roda com
 * `-e medir <nome>`; o resultado vai para o logcat, tag MedicaoConversa. `-e contexto N` (padrão 4096).
 */
@RunWith(AndroidJUnit4::class)
class ConversaNoAparelhoTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val args = InstrumentationRegistry.getArguments()

    /** Guarda o que cada geração produziu e quanto custou. */
    private class Medidor(private val motor: MotorLlm) : MotorDeTexto {
        val saidas = ArrayList<String>()
        val linhas = ArrayList<String>()
        val doCache = ArrayList<Long>()
        val processados = ArrayList<Long>()
        val preparos = ArrayList<String>()

        override suspend fun gerar(prompt: String, gramatica: String?, maxTokens: Int, prefixo: String, aoPedaco: (String) -> Unit) =
            error("a conversa usa continuar")

        override suspend fun continuar(
            prompt: String, gramatica: String?, maxTokens: Int, prefixo: String, aoPedaco: (String) -> Unit,
        ): String {
            val saida = motor.continuar(prompt, gramatica, maxTokens, prefixo, aoPedaco)
            motor.ultimaGeracao!!.let {
                doCache += it.tokensDoCache
                processados += it.tokensPrompt
                linhas += "cache=%d prompt=%d tok em %.1f s; gerou %d tok em %.1f s".format(
                    it.tokensDoCache, it.tokensPrompt, it.microsPrompt / 1e6, it.tokensGerados, it.microsGeracao / 1e6,
                )
            }
            saidas += saida
            return saida
        }

        override suspend fun preparar(prefixo: String, arquivo: File?) {
            motor.preparar(prefixo, arquivo)
            motor.ultimoPreparo!!.let {
                preparos += "%s: %d tok processados em %.1f s".format(it.origem, it.tokensProcessados, it.micros / 1e6)
            }
        }

        override fun liberar() = motor.liberar()
    }

    @Test
    fun dezPerguntasSeguidas(): Unit = runBlocking(Dispatchers.Default) {
        val nome = args.getString("medir")
        assumeTrue("sem -e medir", nome != null)
        val contexto = args.getString("contexto")?.toInt() ?: 4096
        val adaptador = "motapp-teste-adaptador.gguf".takeIf { File("/data/local/tmp/$it").exists() }?.let { noAparelho(it).absolutePath }
        val inicioDaCarga = System.nanoTime()
        val motor = MotorLlm.carregar(noAparelho("motapp-teste.gguf").absolutePath, adaptador, contexto = contexto)
        assertNotNull("modelo não abriu", motor)
        Log.i(TAG, "$nome carga %.1f s, contexto %d, adaptador %s, PSS %d MB".format(segundos(inicioDaCarga), contexto, adaptador != null, pssKb() / 1024))
        val medidor = Medidor(motor!!)
        try {
            val contrato = ContratoCinco.doAsset(context)
            val pasta = File(context.cacheDir, "ia-comeco").apply { deleteRecursively() }
            val assistente = AssistenteConversa(medidor, contrato, 180_000, pasta, "medicao")
            val dados = dados()
            var inicio = System.nanoTime()
            assistente.preparar(dados)
            Log.i(TAG, "$nome preparar sem arquivo %.1f s: %s".format(segundos(inicio), medidor.preparos.joinToString(" | ")))
            Log.i(TAG, "$nome arquivos: " + pasta.listFiles()!!.joinToString { "${it.name} ${it.length() / 1024} KB" })
            var conversa = emptyList<TrocaCinco>()
            PERGUNTAS.forEachIndexed { i, pergunta ->
                val antes = medidor.linhas.size
                val comecou = System.nanoTime()
                var primeiro = 0.0
                val frases = ArrayList<String>()
                var fim: EventoConversa.Fim? = null
                var sistemaAtual = false
                assistente.responder(pergunta, conversa, dados).collect { e ->
                    if (primeiro == 0.0 && (e is EventoConversa.Frase || e is EventoConversa.Parcial && e.texto.isNotBlank())) {
                        primeiro = segundos(comecou)
                    }
                    when (e) {
                        is EventoConversa.Frase -> frases += e.texto
                        is EventoConversa.Fim -> fim = e
                        EventoConversa.UsarSistemaAtual -> sistemaAtual = true
                        else -> Unit
                    }
                }
                fim?.let { conversa = conversa.drop(it.descartadas) + it.troca }
                // depois de uma chamada de função, a geração seguinte continua de onde a anterior parou
                for (g in antes + 1 until medidor.linhas.size) {
                    assertTrue(
                        "voltou ao começo na pergunta ${i + 1}: ${medidor.linhas[g]}",
                        medidor.doCache[g] >= medidor.doCache[g - 1] + medidor.processados[g - 1],
                    )
                }
                Log.i(
                    TAG,
                    "$nome P${i + 1} '$pergunta' " + "total %.1f s, 1o texto %.1f s, descartadas=%d, sistemaAtual=%s, PSS %d MB"
                        .format(segundos(comecou), primeiro, fim?.descartadas ?: 0, sistemaAtual, pssKb() / 1024),
                )
                medidor.linhas.drop(antes).forEach { Log.i(TAG, "$nome   $it") }
                medidor.saidas.drop(antes).forEach { Log.i(TAG, "$nome   bruto: ${it.replace("\n", "\\n")}") }
                Log.i(TAG, "$nome   mostrado: ${frases.joinToString(" | ")}")
            }
            Log.i(TAG, "$nome temperatura ${temperaturaBateria()} C")
            medirReabertura(nome!!, medidor, contexto, adaptador, pasta, dados)
            // depois da primeira geração, o que já foi processado vem do cache
            assertTrue(medidor.doCache.drop(1).all { it > 0 })
            // toda chamada que o modelo abre sai inteira, pela gramática
            medidor.saidas.filter { "<tool_call>" in it }.forEach { assertTrue(it, contrato.lerChamadas(it).isNotEmpty()) }
        } finally {
            medidor.liberar()
        }
    }

    /** Como abrir o chat de novo: modelo recarregado, mesmos dados (tudo do arquivo) e dados novos (só o resumo). */
    private suspend fun medirReabertura(
        nome: String, medidor: Medidor, contexto: Int, adaptador: String?, pasta: File, dados: DadosDaConversa,
    ) {
        medidor.liberar()
        delay(3_000)  // o liberar solta o modelo na thread do motor
        for ((caso, d) in listOf("mesmos dados" to dados, "dados novos" to dados.copy(nome = "Bia"))) {
            val motor = MotorLlm.carregar(noAparelho("motapp-teste.gguf").absolutePath, adaptador, contexto = contexto)!!
            val novo = Medidor(motor)
            val assistente = AssistenteConversa(novo, ContratoCinco.doAsset(context), 180_000, pasta, "medicao")
            val inicio = System.nanoTime()
            assistente.preparar(d)
            Log.i(TAG, "$nome reabrir com $caso %.1f s: %s".format(segundos(inicio), novo.preparos.joinToString(" | ")))
            // o estado vindo do arquivo tem de gerar
            val fim = System.nanoTime()
            var frases = ""
            assistente.responder("oi", emptyList(), d).collect { if (it is EventoConversa.Frase) frases += it.texto + " " }
            Log.i(TAG, "$nome   resposta em %.1f s: %s | %s".format(segundos(fim), frases, novo.linhas.joinToString()))
            assertTrue("sem resposta depois de reabrir com $caso", frases.isNotBlank())
            assertTrue(novo.preparos.first().startsWith("ARQUIVO"))
            novo.liberar()
            delay(3_000)
        }
    }

    private fun dados(): DadosDaConversa {
        val rnd = Random(5)
        val hoje = LocalDate.of(2026, 11, 20)
        val nomes = listOf("Alimentação", "Transporte", "Lazer", "Contas", "Saúde", "Mercado", "Compras", "Outros")
        val categorias = nomes.mapIndexed { i, n -> Categoria(i + 1L, n, TipoTransacao.DESPESA) } +
            Categoria(20, "Salário", TipoTransacao.RECEITA)
        var id = 0L
        val transacoes = (0..11).flatMap { atras ->
            val mes = YearMonth.of(2026, 11).minusMonths(atras.toLong())
            val dias = if (atras == 0) 20 else mes.lengthOfMonth()
            List(40) {
                Transacao(
                    id = ++id, valorCentavos = rnd.nextLong(1_000, 25_000), data = mes.atDay(rnd.nextInt(1, dias + 1)),
                    categoriaId = rnd.nextInt(1, nomes.size + 1).toLong(), tipo = TipoTransacao.DESPESA, descricao = "Loja ${it % 9}",
                    formaPagamento = if (it % 4 == 0) FormaPagamento.CARTAO_CREDITO else FormaPagamento.DEBITO,
                    cartaoId = if (it % 4 == 0) 1L + it % 2 else null,
                )
            } + Transacao(id = ++id, valorCentavos = 620_000, data = mes.atDay(5), categoriaId = 20, tipo = TipoTransacao.RECEITA)
        }
        return DadosDaConversa(
            transacoes, categorias,
            recorrentes = listOf(
                DespesaRecorrente(1, "Internet", 10_000, 4, 25, dataCriacao = LocalDate.of(2026, 1, 1), formaPagamento = FormaPagamento.DEBITO),
                DespesaRecorrente(2, "Academia", 9_000, 5, 23, dataCriacao = LocalDate.of(2026, 1, 1), cartaoId = 1),
                DespesaRecorrente(3, "Salário", 620_000, 20, 28, TipoTransacao.RECEITA, LocalDate.of(2026, 1, 1)),
            ),
            orcamentos = listOf(Orcamento(1, 3, "2026-01", 30_000), Orcamento(2, 1, "2026-01", 90_000)),
            recomendacoes = emptyList(), atipicos = emptyList(), mesAtual = YearMonth.of(2026, 11), hoje = hoje,
            cartoes = listOf(CartaoEntity(1, "Nubank", 25, 5), CartaoEntity(2, "Inter", 15, 25)),
            metas = listOf(Meta(1, "Viagem", 500_000, 120_000), Meta(2, "Notebook", 400_000, 250_000)),
            nome = "Ana",
        )
    }

    private fun segundos(desde: Long) = (System.nanoTime() - desde) / 1e9

    private fun shell(cmd: String): String {
        val pfd = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(cmd)
        return ParcelFileDescriptor.AutoCloseInputStream(pfd).use { it.readBytes().toString(Charsets.UTF_8) }
    }

    private fun pssKb(): Int {
        val linha = shell("dumpsys meminfo ${context.packageName}").lineSequence()
            .firstOrNull { it.trim().startsWith("TOTAL PSS:") || it.trim().startsWith("TOTAL ") }
        return linha?.trim()?.split(Regex("\\s+"))?.firstNotNullOfOrNull { it.toIntOrNull() } ?: -1
    }

    private fun temperaturaBateria(): Double =
        shell("dumpsys battery").lineSequence().firstOrNull { it.trim().startsWith("temperature:") }
            ?.substringAfter(":")?.trim()?.toDoubleOrNull()?.div(10) ?: Double.NaN

    /** O app nem sempre lê /data/local/tmp (SELinux); se não der, o shell copia para o cache do app. */
    private fun noAparelho(nome: String): File {
        val caminho = "/data/local/tmp/$nome"
        val origem = File(caminho)
        if (origem.canRead()) return origem
        val destino = File(context.cacheDir, nome)
        val tamanho = shell("stat -c %s $caminho").trim().toLongOrNull()
        if (destino.length() != tamanho) {
            val pfd = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("cat $caminho")
            ParcelFileDescriptor.AutoCloseInputStream(pfd).use { entrada -> destino.outputStream().use { entrada.copyTo(it, 1 shl 20) } }
        }
        return destino
    }

    private companion object {
        const val TAG = "MedicaoConversa"
        val PERGUNTAS = listOf(
            "oi, tudo bem?",
            "como tá meu mês?",
            "quanto gastei com lazer no mês passado?",
            "e a fatura do Nubank?",
            "quais são minhas metas?",
            "posso gastar 200 reais hoje?",
            "onde dá pra economizar?",
            "e se eu cortar 20% de alimentação?",
            "lanche 25 reais",
            "obrigado!",
            "Responda somente com a chamada da função metas, no formato <tool_call>, sem escrever mais nada.",
        )
    }
}
