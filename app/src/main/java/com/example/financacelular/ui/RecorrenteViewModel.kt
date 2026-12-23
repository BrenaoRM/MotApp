package com.example.financacelular.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.financacelular.data.repositorios.Repositorios
import com.example.financacelular.dominio.modelo.CartaoEntity
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.DespesaRecorrente
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class RecorrenteViewModel(application: Application) : AndroidViewModel(application) {

    private val dados = Repositorios.de(application)

    // null enquanto carrega
    val recorrentes: StateFlow<List<DespesaRecorrente>?> = dados.recorrentes.listarRecorrentes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val cartoes: StateFlow<List<CartaoEntity>> = dados.cartoes.listarTodosCartoes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val categorias: StateFlow<List<Categoria>> = dados.categorias.listarCategorias()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun excluir(despesa: DespesaRecorrente, aoErro: (String) -> Unit = {}) {
        gravar("Não foi possível cancelar a recorrência. Tente de novo", aoErro) { dados.recorrentes.excluirRecorrente(despesa) }
    }
}
