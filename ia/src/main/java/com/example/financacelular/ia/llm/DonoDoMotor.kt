package com.example.financacelular.ia.llm

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** O que abrir: os arquivos do modelo ativo e o tamanho do contexto. */
internal data class PedidoDeMotor(val arquivos: ArquivosProntos, val contexto: Int)

/**
 * Guarda o único motor aberto e garante que nunca haja dois modelos na memória: o anterior é solto por inteiro antes de
 * abrir o seguinte (dois de 1,3 GB juntos fazem o Android matar o app em celulares de 6 GB).
 */
internal class DonoDoMotor<M : MotorDeTexto>(private val abrir: (ArquivosProntos, contexto: Int) -> M?) {
    private val trava = Mutex()
    private val fechamento = Any()
    private var motor: M? = null
    private var arquivosDoMotor: ArquivosProntos? = null
    private var arquivosQueFalharam: ArquivosProntos? = null
    @Volatile private var encerrado = false

    /**
     * O motor do [pedido], abrindo se preciso; null = não há modelo, o motor não abriu ou já foi encerrado. O pedido é lido
     * já na vez desta chamada: lido antes, poderia ser o de um modelo trocado enquanto ela esperava.
     */
    suspend fun motorCom(pedido: () -> PedidoDeMotor?): M? = trava.withLock {
        val pedidoAtual = pedido()
        if (pedidoAtual == null || encerrado) {
            soltar()
            return@withLock null
        }
        val (arquivos, contexto) = pedidoAtual
        if (arquivosDoMotor != arquivos) soltar()
        if (arquivos == arquivosQueFalharam) return@withLock null
        val atual = motor ?: try {
            abrir(arquivos, contexto)
        } catch (_: Throwable) {
            null // UnsatisfiedLinkError, OutOfMemoryError…: cai no sistema atual
        }
        if (atual == null) {
            arquivosQueFalharam = arquivos
            return@withLock null
        }
        // Checar e guardar juntos, sob o mesmo lock do encerrar: o motor aberto nunca fica sem dono
        synchronized(fechamento) {
            if (encerrado) {
                atual.liberar()
                return@withLock null
            }
            motor = atual
            arquivosDoMotor = arquivos
        }
        atual
    }

    /** Falta de memória no aparelho: solta o motor; a próxima pergunta abre de novo. */
    suspend fun liberar() = trava.withLock { soltar() }

    /**
     * O modelo pronto mudou ou saiu: quem tinha falhado ganha outra chance (ex.: falta de memória passageira) e, sem
     * modelo para usar ([arquivos] null), o motor aberto é solto, para "Desativar" devolver mesmo a memória e o espaço.
     * Devolve se soltou.
     */
    suspend fun aoMudarModelo(arquivos: () -> ArquivosProntos?): Boolean = trava.withLock {
        arquivosQueFalharam = null
        (motor != null && arquivos() == null).also { if (it) soltar() }
    }

    private suspend fun soltar() {
        val anterior = motor
        motor = null
        arquivosDoMotor = null
        if (anterior != null) withContext(NonCancellable) { anterior.liberarEEsperar() }
    }

    /** Definitivo; não espera, pode ser chamado na thread principal. */
    fun encerrar() = synchronized(fechamento) {
        encerrado = true
        motor?.liberar()
        motor = null
    }
}
