package com.example.financacelular.telas.categorias

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.financacelular.conteiner.fabrica
import com.example.financacelular.data.repositorios.Repositorios
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.telas.comum.ERRO_AO_EXCLUIR
import com.example.financacelular.telas.comum.ERRO_AO_SALVAR
import com.example.financacelular.telas.comum.gravar
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

class CategoriasViewModel(private val dados: Repositorios) : ViewModel() {
    /** Em ordem alfabética; null = carregando. */
    val itens: StateFlow<List<ItemCategoria>?> = combine(
        dados.categorias.listarCategorias(),
        dados.lancamentos.contarTransacoesPorCategoria(),
        dados.recorrentes.contarRecorrentesPorCategoria()
    ) { categorias, transacoes, recorrentes ->
        val lancamentosPorCategoria = transacoes.associate { it.categoriaId to it.total }
        val recorrenciasPorCategoria = recorrentes.associate { it.categoriaId to it.total }
        categorias
            .sortedBy { it.nome.lowercase() }
            .map { ItemCategoria(it, lancamentosPorCategoria[it.id] ?: 0, recorrenciasPorCategoria[it.id] ?: 0) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** Cria a categoria ([id] nulo) ou atualiza nome e ícone da que já existe. */
    fun salvar(
        id: Long?,
        nome: String,
        tipo: TipoTransacao,
        icone: String?,
        aoErro: (String) -> Unit,
        aoConcluir: () -> Unit
    ) {
        val nomeTratado = nome.trim()
        if (nomeTratado.isEmpty()) return
        gravar(ERRO_AO_SALVAR, aoErro, aoConcluir) {
            if (id == null) {
                dados.categorias.salvarCategoria(Categoria(nome = nomeTratado, tipo = tipo, icone = icone))
            } else {
                dados.categorias.atualizarCategoria(Categoria(id = id, nome = nomeTratado, tipo = tipo, icone = icone))
            }
        }
    }

    /** Exclui a categoria e tudo que depende dela (lançamentos, recorrências e limites de orçamento). */
    fun excluir(categoria: Categoria, aoErro: (String) -> Unit, aoConcluir: () -> Unit) {
        gravar(ERRO_AO_EXCLUIR, aoErro, aoConcluir) { dados.categorias.excluirCategoriaComDados(categoria) }
    }

    /** Move os lançamentos e as recorrências para [destino] (mesmo tipo) e exclui a categoria. */
    fun moverEExcluir(categoria: Categoria, destino: Categoria, aoErro: (String) -> Unit, aoConcluir: () -> Unit) {
        if (destino.id == categoria.id || destino.tipo != categoria.tipo) return
        gravar("Não foi possível mover os lançamentos. Tente de novo", aoErro, aoConcluir) {
            dados.categorias.moverEExcluirCategoria(categoria, destino)
        }
    }

    companion object {
        val Fabrica = fabrica { CategoriasViewModel(it.dados) }
    }
}
