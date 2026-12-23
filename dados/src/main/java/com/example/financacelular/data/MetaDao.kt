package com.example.financacelular.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.example.financacelular.dominio.modelo.Meta
import kotlinx.coroutines.flow.Flow

@Dao
interface MetaDao {
    @Insert
    suspend fun inserir(meta: Meta): Long

    @Update
    suspend fun atualizar(meta: Meta)

    @Query("UPDATE metas SET valorAtualCentavos = valorAtualCentavos + :valorCentavos WHERE id = :id")
    suspend fun somar(id: Long, valorCentavos: Long)

    @Delete
    suspend fun excluir(meta: Meta)

    @Query("SELECT * FROM metas ORDER BY id DESC")
    fun listarTodas(): Flow<List<Meta>>
}
