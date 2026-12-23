package com.example.financacelular.dominio.regras

/** Parte de uma categoria no total, de 0 a 1 (0 sem total): é o tamanho da barra na lista de categorias. */
fun fracaoDaCategoria(valor: Double, total: Double): Float = if (total > 0) (valor / total).toFloat() else 0f

/** Percentual inteiro da categoria no [total] (que não pode ser zero), sempre arredondado para baixo. */
fun percentualDaCategoria(valor: Double, total: Double): Int = (valor / total * 100).toInt()
