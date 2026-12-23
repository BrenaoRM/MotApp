package com.example.financacelular.ia.conversa

import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import com.example.financacelular.ia.calculos.DadosDaConversa
import com.example.financacelular.ia.llm.ArquivosProntos
import com.example.financacelular.ia.llm.DonoDoMotor
import com.example.financacelular.ia.llm.EstadoModelo
import com.example.financacelular.ia.llm.GerenciadorDeModelo
import com.example.financacelular.ia.llm.ModeloDisponivel
import com.example.financacelular.ia.llm.MotorLlm
import com.example.financacelular.ia.llm.PedidoDeMotor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * O modelo de linguagem de uma conversa: abre o que estiver instalado quando alguém pergunta, solta quando falta memória
 * ou a pessoa desativa a IA, e escolhe o contrato certo. Vive enquanto [scope]; quem cria chama [encerrar] no fim.
 */
class MotorDaConversa(context: Context, private val scope: CoroutineScope, private val versaoDoApp: Int) {
    private val app = context.applicationContext
    private val donoDoMotor = DonoDoMotor { arquivos, contexto ->
        MotorLlm.carregar(arquivos.modelo, arquivos.adaptador, contexto = contexto)
    }
    private val contratoLlm by lazy { ContratoLlm.doAsset(app) }
    private val contratoCinco by lazy { ContratoCinco.doAsset(app) }

    private val aoFaltarMemoria = object : ComponentCallbacks2 {
        override fun onTrimMemory(level: Int) {
            if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
                scope.launch(Dispatchers.Default) { donoDoMotor.liberar() }
            }
        }
        override fun onConfigurationChanged(newConfig: Configuration) = Unit
        @Deprecated("Sem uso", ReplaceWith("Unit"))
        override fun onLowMemory() = Unit
    }

    init {
        // O estado do download nasce Desativado a cada processo: reconstrói do WorkManager e do disco
        GerenciadorDeModelo.restaurar(app)
        app.registerComponentCallbacks(aoFaltarMemoria)
        // Desativar solta o motor aberto; baixar de novo ou trocar de modo dá outra chance ao que tinha falhado
        scope.launch(Dispatchers.Default) {
            GerenciadorDeModelo.estado.collect {
                if (it is EstadoModelo.Pronto) return@collect
                val soltou = donoDoMotor.aoMudarModelo { GerenciadorDeModelo.arquivosProntos(app) }
                // uma resposta em andamento pode ter gravado o começo da conversa de novo antes de o motor parar
                if (soltou && it is EstadoModelo.Desativado) GerenciadorDeModelo.pastaDoComeco(app).deleteRecursively()
            }
        }
        // Vê se há modelo novo (só baixa o catálogo, no máximo uma vez por hora). Também sem modelo instalado: num
        // aparelho que ainda não tem nenhum modelo possível, é o catálogo que faz a IA avançada aparecer
        scope.launch(Dispatchers.IO) {
            if (Build.SUPPORTED_ABIS.contains("arm64-v8a")) GerenciadorDeModelo.consultarCatalogo(app)
        }
    }

    /**
     * Carrega o modelo ao abrir o chat, para a primeira pergunta não esperar por isso; no contrato 5, também processa o
     * começo da conversa com os [dados] (null = não precisa). Sem modelo pronto não faz nada.
     */
    suspend fun preparar(dados: suspend () -> DadosDaConversa?) {
        val pronto = motorDoModelo() ?: return
        if (pronto.modelo?.contrato != contratoCinco.versao) return
        val dadosAtuais = dados() ?: return
        try {
            conversaCom(pronto, pronto.modelo).preparar(dadosAtuais)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // a primeira pergunta processa o começo
        }
    }

    /** A conversa do contrato 5; null = sem modelo dele pronto. */
    suspend fun assistenteConversa(): AssistenteConversa? {
        if (!instaladoEDoCinco()) return null
        val pronto = motorDoModelo() ?: return null
        if (pronto.modelo?.contrato != contratoCinco.versao) return null
        return conversaCom(pronto, pronto.modelo)
    }

    /** O pipeline do contrato 4; null = sem modelo pronto, o motor não abriu ou o modelo é do contrato 5. */
    suspend fun assistenteLlm(): AssistenteLlm? {
        if (instaladoEDoCinco()) return null
        val pronto = motorDoModelo() ?: return null
        if (pronto.modelo?.contrato == contratoCinco.versao) return null
        return AssistenteLlm(pronto.motor, contratoLlm, pronto.modelo?.tempoLimiteMs ?: TEMPO_LIMITE_PADRAO_MS)
    }

    /** Definitivo; não espera, pode ser chamado na thread principal. */
    fun encerrar() {
        app.unregisterComponentCallbacks(aoFaltarMemoria)
        donoDoMotor.encerrar()
    }

    private fun conversaCom(pronto: MotorPronto, modelo: ModeloDisponivel): AssistenteConversa {
        // o estado guardado só vale para este app, estes arquivos de modelo e este contexto
        val identidade = listOfNotNull(pronto.arquivos.modelo, pronto.arquivos.adaptador)
            .joinToString("|") { File(it).let { f -> "$it:${f.length()}:${f.lastModified()}" } } +
            "|$versaoDoApp|$CONTEXTO_DA_CONVERSA"
        return AssistenteConversa(
            pronto.motor, contratoCinco, modelo.tempoLimiteMs, GerenciadorDeModelo.pastaDoComeco(app), identidade,
        )
    }

    /** Antes de abrir o motor: carregar 1,3 GB só para descobrir que o modelo é do outro contrato custa tempo e memória. */
    private suspend fun instaladoEDoCinco(): Boolean = withContext(Dispatchers.IO) {
        GerenciadorDeModelo.modeloInstalado(app)?.contrato == contratoCinco.versao
    }

    private class MotorPronto(val motor: MotorLlm, val arquivos: ArquivosProntos, val modelo: ModeloDisponivel?)

    /** O motor com o modelo ativo, carregando se preciso; null = sem modelo pronto ou o motor não abriu. */
    private suspend fun motorDoModelo(): MotorPronto? = withContext(Dispatchers.Default) {
        var arquivos: ArquivosProntos? = null
        var modelo: ModeloDisponivel? = null
        val motor = donoDoMotor.motorCom {
            modelo = GerenciadorDeModelo.modeloInstalado(app)
            arquivos = GerenciadorDeModelo.arquivosProntos(app)
            val contexto = if (modelo?.contrato == contratoCinco.versao) CONTEXTO_DA_CONVERSA else CONTEXTO_PADRAO
            arquivos?.let { PedidoDeMotor(it, contexto) }
        }
        arquivos?.let { a -> motor?.let { MotorPronto(it, a, modelo) } }
    }

    private companion object {
        const val TEMPO_LIMITE_PADRAO_MS = 60_000L
        const val CONTEXTO_PADRAO = 2048
        const val CONTEXTO_DA_CONVERSA = 4096
    }
}
