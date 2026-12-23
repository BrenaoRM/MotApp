package com.example.financacelular.telas.configuracoes

import androidx.lifecycle.ViewModel
import com.example.financacelular.conteiner.fabrica
import com.example.financacelular.data.preferencias.PreferenciasDoApp
import com.example.financacelular.dominio.modelo.TemaPreferencia
import kotlinx.coroutines.flow.StateFlow

/** Tema do app: a MainActivity pinta com ele e as Configurações o trocam. */
class AparenciaViewModel(private val preferencias: PreferenciasDoApp) : ViewModel() {
    val tema: StateFlow<TemaPreferencia> = preferencias.tema

    fun definirTema(tema: TemaPreferencia) = preferencias.definirTema(tema)

    companion object {
        val Fabrica = fabrica { AparenciaViewModel(it.preferencias) }
    }
}
