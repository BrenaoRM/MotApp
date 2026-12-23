package com.example.financacelular.telas.deteccao

import androidx.lifecycle.ViewModel
import com.example.financacelular.conteiner.fabrica
import com.example.financacelular.data.preferencias.PreferenciasDoApp
import kotlinx.coroutines.flow.StateFlow

/** Bancos acompanhados e a dica do Início. O passo depois das boas-vindas é uma etapa de `BoasVindasViewModel`. */
class DeteccaoViewModel(private val preferencias: PreferenciasDoApp) : ViewModel() {
    val bancosAtivos: StateFlow<Set<String>> = preferencias.bancosAtivos
    val dicaDispensada: StateFlow<Boolean> = preferencias.dicaDeteccaoDispensada

    fun alternarBanco(pacote: String, ativo: Boolean) = preferencias.definirBancoAtivo(pacote, ativo)

    /** Também conclui o passo da detecção, que só existe enquanto a dica não foi dispensada. */
    fun dispensarDica() = preferencias.dispensarDicaDeteccao()

    companion object {
        val Fabrica = fabrica { DeteccaoViewModel(it.preferencias) }
    }
}
