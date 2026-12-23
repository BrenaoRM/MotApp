package com.example.financacelular.telas.metas

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.financacelular.design.componentes.EstadoVazio
import com.example.financacelular.design.componentes.ListaDePagina
import com.example.financacelular.design.componentes.LocalMensagem
import com.example.financacelular.dominio.formato.LocalePtBr
import com.example.financacelular.dominio.formato.reaisEmCentavos
import com.example.financacelular.dominio.modelo.Meta
import java.text.NumberFormat

@Composable
fun MetaScreen(
    viewModel: MetaViewModel = viewModel(factory = MetaViewModel.Fabrica),
    acionarNovaMetaExterna: Boolean = false,
    aoMetaAcionada: () -> Unit = {},
    acionarGuardarValorExterno: Boolean = false,
    aoGuardarValorAcionado: () -> Unit = {},
    estadoLista: LazyListState
) {
    val mensagem = LocalMensagem.current
    val avisarErro: (String) -> Unit = { mensagem(it, erro = true) }
    val metasCarregadas by viewModel.metas.collectAsStateWithLifecycle()
    val metas = metasCarregadas ?: emptyList()
    val formato = remember { NumberFormat.getCurrencyInstance(LocalePtBr) }

    var mostrarSheetNovaMeta by rememberSaveable { mutableStateOf(false) }
    var metaParaEditarId by rememberSaveable { mutableStateOf<Long?>(null) }
    var metaParaAdicionarValorId by rememberSaveable { mutableStateOf<Long?>(null) }
    var mostrarSheetGuardarValor by rememberSaveable { mutableStateOf(false) }
    val metaParaEditar: Meta? = metas.firstOrNull { it.id == metaParaEditarId }
    val metaParaAdicionarValor: Meta? = metas.firstOrNull { it.id == metaParaAdicionarValorId }

    var novoNome by rememberSaveable { mutableStateOf("") }
    var novoValorAlvo by rememberSaveable { mutableStateOf("") }

    fun abrirMeta(meta: Meta?) {
        metaParaEditarId = meta?.id
        novoNome = meta?.nome.orEmpty()
        novoValorAlvo = meta?.valorAlvo?.toString().orEmpty()
        mostrarSheetNovaMeta = true
    }

    LaunchedEffect(acionarNovaMetaExterna) {
        if (acionarNovaMetaExterna) {
            abrirMeta(null)
            aoMetaAcionada()
        }
    }

    LaunchedEffect(acionarGuardarValorExterno, metasCarregadas != null) {
        if (acionarGuardarValorExterno && metasCarregadas != null) {
            val sugerida = metaSugerida(metas)
            if (sugerida == null) {
                // Sem metas ainda: leva direto para criar a primeira
                abrirMeta(null)
            } else {
                metaParaAdicionarValorId = sugerida.id
                mostrarSheetGuardarValor = true
            }
            aoGuardarValorAcionado()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        ListaDePagina(estadoLista) {
            item {
                CartaoDoTotalGuardado(metas, formato)

                Spacer(modifier = Modifier.height(24.dp))
                Text("Seus objetivos", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
            }

            if (metasCarregadas != null && metas.isEmpty()) {
                item {
                    EstadoVazio(
                        icone = Icons.Outlined.Flag,
                        mensagem = "Nenhuma meta cadastrada ainda. Crie o seu primeiro objetivo.",
                        textoAcao = "Nova meta",
                        aoAcao = { abrirMeta(null) }
                    )
                }
            } else if (metas.isNotEmpty()) {
                item {
                    ListaDeMetas(metas, formato, aoAbrir = { abrirMeta(it) })
                }
            }
        }

        if (mostrarSheetNovaMeta) {
            FolhaDaMeta(
                meta = metaParaEditar,
                nome = novoNome,
                aoMudarNome = { novoNome = it },
                valorAlvo = novoValorAlvo,
                aoMudarValorAlvo = { novoValorAlvo = it },
                aoSalvar = { valor ->
                    if (mostrarSheetNovaMeta) { // o segundo toque, antes de a folha sumir, criaria outra igual
                        if (metaParaEditar == null) {
                            viewModel.criar(novoNome, valor, avisarErro)
                        } else {
                            viewModel.atualizar(
                                metaParaEditar.copy(nome = novoNome, valorAlvoCentavos = reaisEmCentavos(valor)),
                                avisarErro
                            )
                        }
                        mostrarSheetNovaMeta = false
                    }
                },
                aoExcluir = { meta ->
                    viewModel.excluir(meta, avisarErro)
                    mostrarSheetNovaMeta = false
                },
                aoFechar = { mostrarSheetNovaMeta = false }
            )
        }

        if (mostrarSheetGuardarValor) {
            FolhaGuardarValor(
                metas = metas,
                metaAtual = metaParaAdicionarValor,
                formato = formato,
                aoEscolher = { metaParaAdicionarValorId = it.id },
                aoGuardar = { meta, valor ->
                    if (mostrarSheetGuardarValor) { // o segundo toque, antes de a folha sumir, guardaria em dobro
                        viewModel.adicionarValor(meta, valor, avisarErro)
                        mostrarSheetGuardarValor = false
                    }
                },
                aoFechar = { mostrarSheetGuardarValor = false }
            )
        }
    }
}
