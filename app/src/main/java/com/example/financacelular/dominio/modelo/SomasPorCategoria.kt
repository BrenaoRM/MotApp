package com.example.financacelular.dominio.modelo

import com.example.financacelular.dominio.formato.centavosEmReais

data class GastoCategoria(val categoriaId: Long, val totalCentavos: Long) {
    val total: Double get() = centavosEmReais(totalCentavos)
}

/** Quantos registros usam cada categoria (lançamentos ou recorrências). */
data class ContagemPorCategoria(val categoriaId: Long, val total: Int)
