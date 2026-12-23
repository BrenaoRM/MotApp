package com.example.financacelular.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.financacelular.dominio.modelo.ContaPropria

@Dao
interface ContaPropriaDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun definir(c: ContaPropria)

    @Query("DELETE FROM contas_proprias WHERE chave = :chave")
    suspend fun remover(chave: String)

    @Query("SELECT chave FROM contas_proprias")
    suspend fun listar(): List<String>
}
