package com.example.financacelular.dominio.modelo

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Conta da própria pessoa (chave normalizada), usada para reconhecer transferências entre contas no extrato importado. */
@Entity(tableName = "contas_proprias")
data class ContaPropria(@PrimaryKey val chave: String)
