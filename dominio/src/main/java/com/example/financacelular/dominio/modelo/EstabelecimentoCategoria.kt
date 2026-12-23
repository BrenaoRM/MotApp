package com.example.financacelular.dominio.modelo

import androidx.room.Entity

/**
 * Categoria que a pessoa usou da última vez para um estabelecimento detectado pela notificação do banco.
 * Fica escondida: a descrição do lançamento pode ser renomeada à vontade que a sugestão continua valendo.
 */
@Entity(tableName = "estabelecimento_categoria", primaryKeys = ["chave", "tipo"])
data class EstabelecimentoCategoria(
    val chave: String,
    val tipo: TipoTransacao,
    val categoriaId: Long
)
