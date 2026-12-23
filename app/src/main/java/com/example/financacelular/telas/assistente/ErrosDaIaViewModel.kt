package com.example.financacelular.telas.assistente

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import com.example.financacelular.conteiner.fabrica
import com.example.financacelular.ia.conversa.ErroDaIa
import com.example.financacelular.ia.conversa.ErrosDaIa
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** As respostas marcadas com "Não era isso", guardadas num arquivo do aparelho. */
class ErrosDaIaViewModel(
    private val ler: () -> List<ErroDaIa>,
    private val apagar: () -> Unit
) : ViewModel() {
    /** null = ainda lendo. */
    var erros by mutableStateOf<List<ErroDaIa>?>(null)
        private set

    fun carregar() {
        viewModelScope.launch { erros = withContext(Dispatchers.IO) { ler() } }
    }

    fun apagarTudo() {
        apagar()
        erros = emptyList()
    }

    companion object {
        val Fabrica = fabrica {
            val app = checkNotNull(this[APPLICATION_KEY])
            ErrosDaIaViewModel(ler = { ErrosDaIa.doApp(app).listar() }, apagar = { ErrosDaIa.apagarTudo(app) })
        }
    }
}
