package com.example.financacelular.telas.comum

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal const val ERRO_AO_SALVAR = "Não foi possível salvar. Tente de novo"
internal const val ERRO_AO_EXCLUIR = "Não foi possível excluir. Tente de novo"

/**
 * Roda a [gravacao]. Se o banco recusar, chama [aoErro] com [textoDoErro] (o detalhe vai só para o log) e devolve
 * false, em vez de derrubar o app. Cancelamento (tela fechada) não é erro e segue adiante.
 */
internal suspend fun tentarGravar(textoDoErro: String, aoErro: (String) -> Unit, gravacao: suspend () -> Unit): Boolean =
    try {
        gravacao()
        true
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e("Gravacao", textoDoErro, e)
        aoErro(textoDoErro)
        false
    }

/** [tentarGravar] no escopo da tela; [aoConcluir] só é chamado depois de gravar. */
internal fun ViewModel.gravar(
    textoDoErro: String,
    aoErro: (String) -> Unit,
    aoConcluir: () -> Unit = {},
    gravacao: suspend () -> Unit
): Job = viewModelScope.launch {
    if (tentarGravar(textoDoErro, aoErro, gravacao)) aoConcluir()
}
