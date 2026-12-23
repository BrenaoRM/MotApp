package com.example.financacelular.data.repositorios

import androidx.room.withTransaction
import com.example.financacelular.data.AppDatabase
import com.example.financacelular.dominio.importacao.chaveDoEstabelecimento
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.EstabelecimentoCategoria
import com.example.financacelular.dominio.modelo.TipoTransacao
import kotlinx.coroutines.flow.Flow

/** Categorias e a categoria lembrada por estabelecimento. */
class CategoriasRepository(private val banco: AppDatabase) {
    private val transacaoDao = banco.transacaoDao()
    private val categoriaDao = banco.categoriaDao()
    private val despesaRecorrenteDao = banco.despesaRecorrenteDao()
    private val estabelecimentoDao = banco.estabelecimentoCategoriaDao()

    fun listarCategorias(): Flow<List<Categoria>> = categoriaDao.listarTodas()

    fun listarCategoriasPorTipo(tipo: TipoTransacao): Flow<List<Categoria>> = categoriaDao.listarPorTipo(tipo)

    suspend fun salvarCategoria(categoria: Categoria): Long = categoriaDao.inserir(categoria)

    suspend fun atualizarCategoria(categoria: Categoria) = categoriaDao.atualizar(categoria)

    /**
     * Exclui a categoria junto com tudo que depende dela: os lançamentos e as recorrências que a usam
     * (as chaves estrangeiras impedem apagar só a categoria) e, em cascata, os limites de orçamento.
     * Tudo numa transação: se algo falhar, nada é apagado.
     */
    suspend fun excluirCategoriaComDados(categoria: Categoria) {
        banco.withTransaction {
            transacaoDao.excluirPorCategoria(categoria.id)
            despesaRecorrenteDao.excluirPorCategoria(categoria.id)
            estabelecimentoDao.excluirPorCategoria(categoria.id)
            categoriaDao.excluir(categoria)
        }
    }

    /**
     * Passa os lançamentos, as recorrências e a categoria lembrada por estabelecimento para [destino] e só então
     * exclui [categoria]. O limite de orçamento da categoria excluída é descartado (cascata); o do destino fica.
     * Tudo numa transação.
     */
    suspend fun moverEExcluirCategoria(categoria: Categoria, destino: Categoria) {
        banco.withTransaction {
            transacaoDao.moverPorCategoria(categoria.id, destino.id)
            despesaRecorrenteDao.moverPorCategoria(categoria.id, destino.id)
            estabelecimentoDao.moverPorCategoria(categoria.id, destino.id)
            categoriaDao.excluir(categoria)
        }
    }

    /** Categoria usada da última vez para este estabelecimento detectado (null se nunca vista ou já excluída). */
    suspend fun sugerirCategoria(estabelecimento: String, tipo: TipoTransacao): Categoria? {
        val chave = chaveDoEstabelecimento(estabelecimento)
        if (chave.isEmpty()) return null
        val id = estabelecimentoDao.buscarCategoria(chave, tipo) ?: return null
        return categoriaDao.listarTodasSync().firstOrNull { it.id == id && it.tipo == tipo }
    }

    /** Guarda, sem mostrar a ninguém, a categoria escolhida para o estabelecimento detectado. */
    suspend fun lembrarCategoria(estabelecimento: String, tipo: TipoTransacao, categoriaId: Long) {
        val chave = chaveDoEstabelecimento(estabelecimento)
        if (chave.isNotEmpty()) estabelecimentoDao.definir(EstabelecimentoCategoria(chave, tipo, categoriaId))
    }
}
