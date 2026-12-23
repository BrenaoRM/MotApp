package com.example.financacelular.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.financacelular.dominio.modelo.AlertaDispensado
import kotlinx.coroutines.flow.Flow

@Dao
interface AlertaDispensadoDao {
    @Query("SELECT transacaoId FROM ia_alerta_dispensado")
    fun listarIds(): Flow<List<Long>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun dispensar(a: AlertaDispensado)
}
