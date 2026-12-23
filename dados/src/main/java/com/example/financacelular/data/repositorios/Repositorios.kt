package com.example.financacelular.data.repositorios

import android.content.Context
import androidx.room.withTransaction
import com.example.financacelular.data.AppDatabase

/**
 * Os repositórios de um banco. Peça sempre por [de] e não guarde além da vida da tela: depois de um restauro o banco
 * é outro, e um repositório sobre o banco fechado não grava nada.
 */
class Repositorios(private val banco: AppDatabase) {
    val lancamentos = LancamentosRepository(banco)
    val cartoes = CartoesRepository(banco)
    val recorrentes = RecorrentesRepository(banco)
    val categorias = CategoriasRepository(banco)
    val planejamento = PlanejamentoRepository(banco)
    val agenda = AgendaRepository(banco)
    val importacao = ImportacaoRepository(banco)

    /** Tudo o que [bloco] gravar, em qualquer repositório, entra junto ou não entra. */
    suspend fun <T> emTransacao(bloco: suspend () -> T): T = banco.withTransaction { bloco() }

    companion object {
        @Volatile
        private var atual: Repositorios? = null

        /** Os repositórios do banco aberto agora. */
        fun de(context: Context): Repositorios {
            val banco = AppDatabase.getInstance(context)
            atual?.let { if (it.banco === banco) return it }
            return synchronized(this) {
                atual?.takeIf { it.banco === banco } ?: Repositorios(banco).also { atual = it }
            }
        }
    }
}
