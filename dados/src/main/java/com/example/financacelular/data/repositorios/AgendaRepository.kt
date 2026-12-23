package com.example.financacelular.data.repositorios

import com.example.financacelular.data.AppDatabase
import com.example.financacelular.dominio.modelo.AfazerEntity
import kotlinx.coroutines.flow.Flow

/** Afazeres anotados no app. */
class AgendaRepository(banco: AppDatabase) {
    private val afazerDao = banco.afazerDao()

    fun listarAfazeres(): Flow<List<AfazerEntity>> = afazerDao.listarTodos()

    suspend fun salvarAfazer(afazer: AfazerEntity) = afazerDao.inserir(afazer)

    suspend fun atualizarAfazer(afazer: AfazerEntity) = afazerDao.atualizar(afazer)

    suspend fun excluirAfazer(afazer: AfazerEntity) = afazerDao.excluir(afazer)
}
