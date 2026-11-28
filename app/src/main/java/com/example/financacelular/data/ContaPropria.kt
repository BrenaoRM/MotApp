package com.example.financacelular.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query

/** Conta da própria pessoa (chave normalizada), usada para reconhecer transferências entre contas no extrato importado. */
@Entity(tableName = "contas_proprias")
data class ContaPropria(@PrimaryKey val chave: String)

@Dao
interface ContaPropriaDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun definir(c: ContaPropria)

    @Query("DELETE FROM contas_proprias WHERE chave = :chave")
    suspend fun remover(chave: String)

    @Query("SELECT chave FROM contas_proprias")
    suspend fun listar(): List<String>
}
