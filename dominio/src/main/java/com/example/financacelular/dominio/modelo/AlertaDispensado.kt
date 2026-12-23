package com.example.financacelular.dominio.modelo

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Alerta de lançamento atípico que a pessoa dispensou; [dispensadoEm] em epoch millis. */
@Entity(tableName = "ia_alerta_dispensado")
data class AlertaDispensado(
    @PrimaryKey val transacaoId: Long,
    val dispensadoEm: Long
)
