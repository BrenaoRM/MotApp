package com.example.financacelular.navegacao

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.example.financacelular.telas.cartao.CartaoViewModel

/** O que a barra inferior pede para a tela aberta fazer: a barra fica fora das telas, então liga o pedido e a tela o consome. */
@Stable
internal class PedidosDaBarra(
    novoInvestimento: MutableState<Boolean>,
    novaAgenda: MutableState<Boolean>,
    novaMeta: MutableState<Boolean>,
    guardarNaMeta: MutableState<Boolean>,
    novoLimite: MutableState<Boolean>,
    novaCategoria: MutableState<Boolean>,
    pesquisaDoExtrato: MutableState<String>,
    filtrosDoExtrato: MutableState<Boolean>
) {
    var novoInvestimento by novoInvestimento
    var novaAgenda by novaAgenda
    var novaMeta by novaMeta
    var guardarNaMeta by guardarNaMeta
    var novoLimite by novoLimite
    var novaCategoria by novaCategoria
    var pesquisaDoExtrato by pesquisaDoExtrato
    var filtrosDoExtrato by filtrosDoExtrato

    /** ViewModel do Cartão exposto à barra (evita buscá-lo na entrada atual, que pode ser outra durante a transição). */
    var cartao by mutableStateOf<CartaoViewModel?>(null)
}

@Composable
internal fun rememberPedidosDaBarra(): PedidosDaBarra {
    val novoInvestimento = rememberSaveable { mutableStateOf(false) }
    val novaAgenda = rememberSaveable { mutableStateOf(false) }
    val novaMeta = rememberSaveable { mutableStateOf(false) }
    val guardarNaMeta = rememberSaveable { mutableStateOf(false) }
    val novoLimite = rememberSaveable { mutableStateOf(false) }
    val novaCategoria = rememberSaveable { mutableStateOf(false) }
    val pesquisaDoExtrato = rememberSaveable { mutableStateOf("") }
    val filtrosDoExtrato = rememberSaveable { mutableStateOf(false) }
    return remember {
        PedidosDaBarra(novoInvestimento, novaAgenda, novaMeta, guardarNaMeta, novoLimite, novaCategoria, pesquisaDoExtrato, filtrosDoExtrato)
    }
}

/** Uma lista por tela de cabeçalho fixo: o cabeçalho é derivado da rolagem real da lista da tela atual. */
@Stable
internal class ListasDasTelas(
    val inicio: LazyListState,
    val analise: LazyListState,
    val agenda: LazyListState,
    val cartao: LazyListState,
    val recorrentes: LazyListState,
    val parcelados: LazyListState,
    val metas: LazyListState,
    val orcamento: LazyListState
) {
    fun da(rota: String): LazyListState? = when (rota) {
        DestinoPrincipal.INICIO.rota -> inicio
        DestinoPrincipal.ANALISE.rota -> analise
        DestinoPrincipal.CALENDARIO.rota -> agenda
        ROTA_CARTAO -> cartao
        ROTA_RECORRENTES -> recorrentes
        ROTA_PARCELADOS -> parcelados
        ROTA_METAS -> metas
        ROTA_ORCAMENTO -> orcamento
        else -> null // Assistente não rola
    }
}

@Composable
internal fun rememberListasDasTelas(): ListasDasTelas {
    val inicio = rememberLazyListState()
    val analise = rememberLazyListState()
    val agenda = rememberLazyListState()
    val cartao = rememberLazyListState()
    val recorrentes = rememberLazyListState()
    val parcelados = rememberLazyListState()
    val metas = rememberLazyListState()
    val orcamento = rememberLazyListState()
    return remember(inicio, analise, agenda, cartao, recorrentes, parcelados, metas, orcamento) {
        ListasDasTelas(inicio, analise, agenda, cartao, recorrentes, parcelados, metas, orcamento)
    }
}
