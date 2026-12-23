package com.example.financacelular.ia.llm

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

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

    /** O motor com os [arquivos], abrindo se preciso; null = não há arquivos, o motor não abriu ou já foi encerrado. */
    suspend fun motorCom(arquivos: ArquivosProntos?, contexto: Int): M? = trava.withLock {
        if (arquivos == null || encerrado) {
            soltar()
            return@withLock null
        }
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
     */
    suspend fun aoMudarModelo(arquivos: () -> ArquivosProntos?) = trava.withLock {
        arquivosQueFalharam = null
        if (motor != null && arquivos() == null) soltar()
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
