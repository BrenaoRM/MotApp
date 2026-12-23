package com.example.financacelular.telas.boasvindas

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import com.example.financacelular.conteiner.fabrica
import com.example.financacelular.data.AppDatabase
import com.example.financacelular.data.preferencias.ContaDrive
import com.example.financacelular.data.preferencias.PreferenciasDoApp
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** O que o app mostra ao abrir. */
enum class EtapaInicial {
    BOAS_VINDAS,
    /** Mostrada uma vez, logo depois das boas-vindas (não é gravada: ao reabrir o app vale o cartão do Início). */
    DETECCAO,
    APP
}

/** As boas-vindas também terminam por fora daqui, quando a conta do Drive conecta ou o backup volta. */
class BoasVindasViewModel(
    private val preferencias: PreferenciasDoApp,
    temConta: Boolean,
    temBanco: Boolean
) : ViewModel() {
    init {
        preferencias.conferirBoasVindas(temConta, temBanco)
    }

    private val comecouNasBoasVindas = !preferencias.boasVindasConcluidas.value

    val nome: StateFlow<String> = preferencias.nome

    /** Um valor só: com "concluiu" e "falta a detecção" separados, o Início poderia aparecer entre os dois. */
    val etapa: StateFlow<EtapaInicial> =
        combine(preferencias.boasVindasConcluidas, preferencias.dicaDeteccaoDispensada, ::etapaCom).stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            etapaCom(preferencias.boasVindasConcluidas.value, preferencias.dicaDeteccaoDispensada.value)
        )

    private fun etapaCom(concluidas: Boolean, dicaDispensada: Boolean): EtapaInicial = when {
        !concluidas -> EtapaInicial.BOAS_VINDAS
        comecouNasBoasVindas && !dicaDispensada -> EtapaInicial.DETECCAO
        else -> EtapaInicial.APP
    }

    fun definirNome(nome: String) = preferencias.definirNome(nome)

    fun concluir() = preferencias.concluirBoasVindas()

    companion object {
        val Fabrica = fabrica {
            val app = checkNotNull(this[APPLICATION_KEY])
            BoasVindasViewModel(it.preferencias, temConta = ContaDrive.email(app).isNotBlank(), temBanco = AppDatabase.existe(app))
        }
    }
}
