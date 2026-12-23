package com.example.financacelular.telas.parcelados

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.financacelular.conteiner.fabrica
import com.example.financacelular.data.repositorios.Repositorios
import com.example.financacelular.dominio.regras.CompraParceladaAgrupada
import com.example.financacelular.dominio.regras.agruparComprasParceladas
import com.example.financacelular.telas.comum.gravar
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

class ParceladosViewModel(private val dados: Repositorios) : ViewModel() {
    // null enquanto carrega
    val comprasAgrupadas: StateFlow<List<CompraParceladaAgrupada>?> = combine(
        dados.lancamentos.listarTransacoes(),
        dados.cartoes.listarTodosCartoes()
    ) { transacoes, cartoes ->
        agruparComprasParceladas(transacoes) { id -> cartoes.find { it.id == id }?.nome }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** Exclui as parcelas ainda não pagas da compra [chave] (tudo ou nada). */
    fun cancelarParcelasRestantes(chave: String, aoErro: (String) -> Unit) {
        gravar("Não foi possível cancelar as parcelas. Tente de novo", aoErro) {
            dados.lancamentos.excluirParcelasPendentes(chave)
        }
    }

    companion object {
        val Fabrica = fabrica { ParceladosViewModel(it.dados) }
    }
}
