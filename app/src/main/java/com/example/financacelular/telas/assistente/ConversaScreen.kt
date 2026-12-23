package com.example.financacelular.telas.assistente

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.financacelular.design.componentes.LocalMensagem
import com.example.financacelular.design.tema.Tamanho
import com.example.financacelular.design.tema.dimens
import com.example.financacelular.dominio.formato.LocalePtBr
import com.example.financacelular.dominio.modelo.Transacao
import com.example.financacelular.ia.calculos.Fato
import com.example.financacelular.ia.llm.EstadoModelo
import com.example.financacelular.ia.llm.GerenciadorDeModelo
import com.example.financacelular.telas.comum.ValoresVisiveis
import com.example.financacelular.telas.lancamento.BottomSheetEditarTransacao
import java.text.NumberFormat

/** Gasto do chat aberto na folha de edição; [indice] é a posição da mensagem na conversa. */
private class Rascunho(val indice: Int, val transacao: Transacao)

/** Conversa em tela inteira, sem a barra de navegação: só sai pela seta ou pelo voltar do sistema. */
@Composable
fun ConversaScreen(viewModel: AssistenteViewModel, aoVoltar: () -> Unit, aoVerLancamentos: () -> Unit) {
    // Coletar o estado mantém os dados que o chat lê atualizados enquanto a tela está aberta
    val estadoDosDados by viewModel.estado.collectAsStateWithLifecycle()
    val conversa by viewModel.conversa.collectAsStateWithLifecycle()
    val pensando by viewModel.pensando.collectAsStateWithLifecycle()
    val andamento by viewModel.andamento.collectAsStateWithLifecycle()
    val opcoes by viewModel.opcoes.collectAsStateWithLifecycle()
    val categorias by viewModel.categorias.collectAsStateWithLifecycle()
    val cartoes by viewModel.cartoes.collectAsStateWithLifecycle()
    val estadoIa by GerenciadorDeModelo.estado.collectAsStateWithLifecycle()
    val iaNoChat = rememberIaNoChat(estadoIa)
    LaunchedEffect(estadoIa) { if (estadoIa is EstadoModelo.Pronto) viewModel.prepararModelo() }
    val mensagem = LocalMensagem.current
    val registrarGasto: (Int, Transacao) -> Unit = { i, transacao ->
        viewModel.registrarGasto(i, transacao, aoErro = { mensagem(it, erro = true) })
    }
    val formato = ValoresVisiveis.formato(remember { NumberFormat.getCurrencyInstance(LocalePtBr) })
    var mostrarIa by rememberSaveable { mutableStateOf(false) }
    var rascunho by remember { mutableStateOf<Rascunho?>(null) }
    var texto by rememberSaveable { mutableStateOf("") }
    var fontes by remember { mutableStateOf<List<Fato>?>(null) }
    var respostaErrada by remember { mutableStateOf<Int?>(null) }
    val lista = rememberLazyListState()
    val fim = FimDaConversa(conversa, pensando, andamento, opcoes)
    LaunchedEffect(fim.itensDaLista, conversa.lastOrNull()?.texto, fim.parcial) {
        if (fim.itensDaLista > 0) lista.animateScrollToItem(fim.itensDaLista - 1)
    }
    val podeEnviar = texto.isNotBlank() && !pensando
    fun enviar() {
        if (!podeEnviar) return
        viewModel.perguntar(texto)
        texto = ""
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = MaterialTheme.dimens.paddingScreen)
    ) {
        CabecalhoDaConversa(
            temConversa = conversa.isNotEmpty(),
            aoVoltar = aoVoltar,
            aoRecomecar = viewModel::novaConversa,
            pilula = { if (iaNoChat?.suportada == true) PilulaIaAvancada(estadoIa) { mostrarIa = true } }
        )

        if (conversa.isEmpty()) {
            val nome = remember { viewModel.nomeDaPessoa().trim() }
            // as sugestões saem dos dados: refeitas quando eles chegam
            val sugestoes = remember(estadoDosDados) { viewModel.sugestoesIniciais() }
            ConversaVazia(nome, sugestoes, iaNoChat, estadoIa, aoAbrirIa = { mostrarIa = true }, aoPerguntar = viewModel::perguntar)
        } else {
            ListaDaConversa(
                conversa = conversa,
                fim = fim,
                pensando = pensando,
                categorias = categorias,
                formato = formato,
                estadoLista = lista,
                sugerirCategoria = viewModel::categoriaDoGasto,
                aoRegistrar = registrarGasto,
                aoEditar = { i, transacao -> rascunho = Rascunho(i, transacao) },
                aoNaoEraIsso = { respostaErrada = it },
                aoVerFontes = { fontes = it },
                aoPerguntar = viewModel::perguntar,
                modifier = Modifier.weight(1f).fillMaxWidth()
            )
        }

        CampoDaMensagem(
            texto = texto,
            aoMudar = { texto = it },
            pensando = pensando,
            podeEnviar = podeEnviar,
            aoEnviar = ::enviar,
            aoParar = viewModel::parar
        )
    }

    rascunho?.let { r ->
        BottomSheetEditarTransacao(
            transacao = r.transacao,
            categorias = categorias,
            cartoes = cartoes,
            nova = true,
            onDismiss = { rascunho = null },
            onSalvar = {
                registrarGasto(r.indice, it)
                rascunho = null
            },
            onExcluir = { rascunho = null },
        )
    }
    if (mostrarIa) FolhaIaAvancada { mostrarIa = false }
    respostaErrada?.let { i ->
        FolhaNaoEraIsso(
            aoFechar = { respostaErrada = null },
            aoSalvar = {
                viewModel.naoEraIsso(i, it)
                respostaErrada = null
            },
        )
    }
    fontes?.let { f ->
        FolhaDeOndeVeio(
            fatos = f,
            aoFechar = { fontes = null },
            aoVerLancamentos = {
                fontes = null
                aoVerLancamentos()
            },
        )
    }
}

@Composable
private fun CabecalhoDaConversa(temConversa: Boolean, aoVoltar: () -> Unit, aoRecomecar: () -> Unit, pilula: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        IconButton(onClick = aoVoltar, modifier = Modifier.size(Tamanho.toque).offset(x = (-12).dp)) {
            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Voltar")
        }
        Text(
            "Conversar",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f).semantics { heading() }
        )
        if (temConversa) {
            IconButton(onClick = aoRecomecar, modifier = Modifier.size(Tamanho.toque)) {
                Icon(
                    Icons.Outlined.Add, contentDescription = "Nova conversa",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        pilula()
    }
}
