package com.example.financacelular.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.financacelular.data.AppDatabase
import com.example.financacelular.data.FinancaRepository
import com.example.financacelular.dominio.modelo.Transacao
import com.example.financacelular.dominio.regras.CompraParceladaAgrupada
import com.example.financacelular.dominio.regras.agruparComprasParceladas
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

class ParceladosViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = FinancaRepository.getInstance(AppDatabase.getInstance(application))

    // null enquanto carrega
    val comprasAgrupadas: StateFlow<List<CompraParceladaAgrupada>?> = combine(
        repository.listarTransacoes(),
        repository.listarTodosCartoes()
    ) { transacoes, cartoes ->
        agruparComprasParceladas(transacoes) { id -> cartoes.find { it.id == id }?.nome }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    // Exclui todas as parcelas futuras que ainda não foram pagas (tudo ou nada)
    fun cancelarParcelasRestantes(transacoes: List<Transacao>, aoErro: (String) -> Unit) {
        gravar("Não foi possível cancelar as parcelas. Tente de novo", aoErro) {
            repository.excluirTransacoes(transacoes)
        }
    }
}
