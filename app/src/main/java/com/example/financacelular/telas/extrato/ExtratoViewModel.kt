package com.example.financacelular.telas.extrato

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.financacelular.conteiner.fabrica
import com.example.financacelular.data.repositorios.Repositorios
import com.example.financacelular.dominio.modelo.CartaoEntity
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.Transacao
import com.example.financacelular.telas.comum.ERRO_AO_EXCLUIR
import com.example.financacelular.telas.comum.ERRO_AO_SALVAR
import com.example.financacelular.telas.comum.gravar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

class ExtratoViewModel(private val dados: Repositorios) : ViewModel() {
    val categorias: StateFlow<List<Categoria>> = dados.categorias.listarCategorias()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Cartões cadastrados (para mostrar o nome do cartão em cada lançamento)
    val cartoes: StateFlow<List<CartaoEntity>> = dados.cartoes.listarTodosCartoes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** null = ainda carregando (a tela não mostra o estado vazio enquanto isso). */
    val lancamentos: StateFlow<LancamentosDoExtrato?> = combine(
        dados.lancamentos.listarTransacoes(),
        dados.recorrentes.listarRecorrentes(),
        dados.cartoes.listarTodosCartoes()
    ) { transacoes, recorrentes, cartoes -> lancamentosDoExtrato(transacoes, recorrentes, cartoes, LocalDate.now()) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun atualizar(transacao: Transacao, aoErro: (String) -> Unit) {
        if (transacao.id < 0) return
        gravar(ERRO_AO_SALVAR, aoErro) { dados.lancamentos.atualizarTransacao(transacao) }
    }

    fun excluir(transacao: Transacao, aoErro: (String) -> Unit) {
        if (transacao.id < 0) return
        gravar(ERRO_AO_EXCLUIR, aoErro) { dados.lancamentos.excluirTransacao(transacao) }
    }

    companion object {
        val Fabrica = fabrica { ExtratoViewModel(it.dados) }
    }
}
