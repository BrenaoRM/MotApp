package com.example.financacelular.telas.recorrentes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.financacelular.conteiner.fabrica
import com.example.financacelular.data.repositorios.Repositorios
import com.example.financacelular.dominio.modelo.CartaoEntity
import com.example.financacelular.dominio.modelo.DespesaRecorrente
import com.example.financacelular.telas.comum.gravar
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class RecorrenteViewModel(private val dados: Repositorios) : ViewModel() {

    // null enquanto carrega
    val recorrentes: StateFlow<List<DespesaRecorrente>?> = dados.recorrentes.listarRecorrentes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val cartoes: StateFlow<List<CartaoEntity>> = dados.cartoes.listarTodosCartoes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun excluir(despesa: DespesaRecorrente, aoErro: (String) -> Unit = {}) {
        gravar("Não foi possível cancelar a recorrência. Tente de novo", aoErro) { dados.recorrentes.excluirRecorrente(despesa) }
    }

    companion object {
        val Fabrica = fabrica { RecorrenteViewModel(it.dados) }
    }
}
