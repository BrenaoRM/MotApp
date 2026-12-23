package com.example.financacelular.telas.recorrentes

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.financacelular.design.componentes.ConfirmarAcaoConteudo
import com.example.financacelular.design.componentes.EstadoVazio
import com.example.financacelular.design.componentes.FolhaApp
import com.example.financacelular.design.componentes.ListaDePagina
import com.example.financacelular.design.componentes.LocalMensagem
import com.example.financacelular.design.componentes.OpcaoDeIcone
import com.example.financacelular.design.componentes.SeletorQuadradoIcones
import com.example.financacelular.design.componentes.porNome
import com.example.financacelular.design.tema.Tamanho
import com.example.financacelular.design.tema.cores
import com.example.financacelular.dominio.formato.LocalePtBr
import com.example.financacelular.dominio.modelo.TipoTransacao
import java.text.NumberFormat

@Composable
fun RecorrenteScreen(
    viewModel: RecorrenteViewModel = viewModel(factory = RecorrenteViewModel.Fabrica),
    estadoLista: LazyListState
) {
    val mensagem = LocalMensagem.current
    val recorrentesCarregados by viewModel.recorrentes.collectAsStateWithLifecycle()
    val recorrentes = recorrentesCarregados.orEmpty()
    val cartoes by viewModel.cartoes.collectAsStateWithLifecycle()
    val formatoMoeda = remember { NumberFormat.getCurrencyInstance(LocalePtBr) }

    // A lista mostra um tipo por vez, como as Categorias da Início; o padrão é Cobranças
    var tipoLista by rememberSaveable(stateSaver = porNome(TipoTransacao.DESPESA)) { mutableStateOf(TipoTransacao.DESPESA) }

    // Detalhe em sheet; guarda só o id e busca na lista atual
    var detalheId by remember { mutableStateOf<Long?>(null) }
    var confirmandoCancelamento by remember { mutableStateOf(false) }
    val itemDetalhe = detalheId?.let { id -> recorrentes.find { it.id == id } }

    ListaDePagina(estadoLista) {
        item {
            CartaoDasCobrancas(recorrentes, formatoMoeda)
            Spacer(modifier = Modifier.height(24.dp))

            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = Tamanho.toque),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Recorrências",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                if (recorrentes.isNotEmpty()) {
                    SeletorQuadradoIcones(
                        opcoes = listOf(
                            OpcaoDeIcone(Icons.Outlined.ArrowDownward, "Cobranças", MaterialTheme.cores.textoGasto),
                            OpcaoDeIcone(Icons.Outlined.ArrowUpward, "Ganhos", MaterialTheme.cores.textoGanho)
                        ),
                        indiceSelecionado = if (tipoLista == TipoTransacao.DESPESA) 0 else 1,
                        aoSelecionar = { tipoLista = if (it == 0) TipoTransacao.DESPESA else TipoTransacao.RECEITA }
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        if (recorrentesCarregados?.isEmpty() == true) {
            item(key = "vazio") {
                EstadoVazio(
                    icone = Icons.Outlined.Repeat,
                    mensagem = "Nenhum item recorrente cadastrado.",
                    modifier = Modifier.animateItem()
                )
            }
        } else if (recorrentes.isNotEmpty()) {
            item(key = "recorrencias") {
                ListaDeRecorrentes(
                    tipo = tipoLista,
                    recorrentes = recorrentes.filter { it.tipo == tipoLista },
                    cartoes = cartoes,
                    formatoMoeda = formatoMoeda,
                    aoAbrir = {
                        confirmandoCancelamento = false
                        detalheId = it.id
                    }
                )
            }
        }
    }

    // ---------------- SHEET: DETALHE DA RECORRÊNCIA (a confirmação troca o conteúdo do mesmo sheet) ----------------
    itemDetalhe?.let { item ->
        val fechar = { detalheId = null; confirmandoCancelamento = false }
        FolhaApp(onDismiss = fechar) {
            AnimatedContent(
                targetState = confirmandoCancelamento,
                transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) using SizeTransform() },
                label = "confirmarCancelamentoRecorrencia"
            ) { confirmando ->
                if (confirmando) {
                    ConfirmarAcaoConteudo(
                        titulo = "Cancelar recorrência?",
                        texto = "\"${item.nome}\" deixará de ser lançado nos próximos meses.",
                        textoConfirmar = "Cancelar recorrência",
                        onConfirmar = {
                            viewModel.excluir(item, aoErro = { mensagem(it, erro = true) })
                            fechar()
                        },
                        onCancelar = { confirmandoCancelamento = false }
                    )
                } else {
                    DetalheDaRecorrencia(
                        item = item,
                        cartaoNome = ondeECobrada(item, cartoes),
                        formatoMoeda = formatoMoeda,
                        aoFechar = fechar,
                        aoCancelar = { confirmandoCancelamento = true }
                    )
                }
            }
        }
    }
}
