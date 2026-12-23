package com.example.financacelular.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.financacelular.data.AppDatabase
import com.example.financacelular.data.FinancaRepository
import com.example.financacelular.dominio.formato.reaisEmCentavos
import com.example.financacelular.dominio.modelo.Meta
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class MetaViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: FinancaRepository = FinancaRepository.getInstance(AppDatabase.getInstance(application))

    /** null = carregando. */
    val metas: StateFlow<List<Meta>?> = repository.listarMetas()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun criar(nome: String, valorAlvo: Double, aoErro: (String) -> Unit) {
        if (nome.isBlank() || valorAlvo <= 0) return
        gravar(ERRO_AO_SALVAR, aoErro) {
            repository.salvarMeta(Meta(nome = nome, valorAlvoCentavos = reaisEmCentavos(valorAlvo)))
        }
    }

    fun atualizar(meta: Meta, aoErro: (String) -> Unit) {
        if (meta.nome.isBlank() || meta.valorAlvo <= 0) return
        gravar(ERRO_AO_SALVAR, aoErro) {
            repository.atualizarMeta(meta)
        }
    }

    fun adicionarValor(meta: Meta, valor: Double, aoErro: (String) -> Unit) {
        gravar(ERRO_AO_SALVAR, aoErro) {
            repository.atualizarMeta(meta.copy(valorAtualCentavos = meta.valorAtualCentavos + reaisEmCentavos(valor)))
        }
    }

    fun excluir(meta: Meta, aoErro: (String) -> Unit) {
        gravar(ERRO_AO_EXCLUIR, aoErro) { repository.excluirMeta(meta) }
    }
}
