package com.example.financacelular.telas.metas

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.financacelular.conteiner.fabrica
import com.example.financacelular.data.repositorios.Repositorios
import com.example.financacelular.dominio.formato.reaisEmCentavos
import com.example.financacelular.dominio.modelo.Meta
import com.example.financacelular.telas.comum.ERRO_AO_EXCLUIR
import com.example.financacelular.telas.comum.ERRO_AO_SALVAR
import com.example.financacelular.telas.comum.gravar
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class MetaViewModel(private val dados: Repositorios) : ViewModel() {

    /** null = carregando. */
    val metas: StateFlow<List<Meta>?> = dados.planejamento.listarMetas()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun criar(nome: String, valorAlvo: Double, aoErro: (String) -> Unit) {
        if (nome.isBlank() || valorAlvo <= 0) return
        gravar(ERRO_AO_SALVAR, aoErro) {
            dados.planejamento.salvarMeta(Meta(nome = nome, valorAlvoCentavos = reaisEmCentavos(valorAlvo)))
        }
    }

    fun atualizar(meta: Meta, aoErro: (String) -> Unit) {
        if (meta.nome.isBlank() || meta.valorAlvo <= 0) return
        gravar(ERRO_AO_SALVAR, aoErro) {
            dados.planejamento.atualizarMeta(meta)
        }
    }

    fun adicionarValor(meta: Meta, valor: Double, aoErro: (String) -> Unit) {
        gravar(ERRO_AO_SALVAR, aoErro) {
            dados.planejamento.guardarNaMeta(meta.id, reaisEmCentavos(valor))
        }
    }

    fun excluir(meta: Meta, aoErro: (String) -> Unit) {
        gravar(ERRO_AO_EXCLUIR, aoErro) { dados.planejamento.excluirMeta(meta) }
    }

    companion object {
        val Fabrica = fabrica { MetaViewModel(it.dados) }
    }
}
