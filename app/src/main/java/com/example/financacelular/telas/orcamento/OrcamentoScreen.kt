package com.example.financacelular.telas.orcamento

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyListState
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
import com.example.financacelular.design.componentes.ListaDePagina
import com.example.financacelular.design.componentes.LocalMensagem
import com.example.financacelular.dominio.formato.LocalePtBr
import com.example.financacelular.dominio.formato.valorDoTexto
import java.text.NumberFormat

@Composable
fun OrcamentoScreen(
    viewModel: OrcamentoViewModel = viewModel(factory = OrcamentoViewModel.Fabrica),
    acionarNovoLimiteExterno: Boolean = false,
    aoNovoLimiteAcionado: () -> Unit = {},
    estadoLista: LazyListState
) {
    val mensagem = LocalMensagem.current
    val itens by viewModel.itens.collectAsStateWithLifecycle(initialValue = emptyList())
    val mesSelecionado by viewModel.mesSelecionado.collectAsStateWithLifecycle()
    val formatoMoeda = remember { NumberFormat.getCurrencyInstance(LocalePtBr) }
    val nomeMes = remember(mesSelecionado) { nomeDoMes(mesSelecionado) }

    var categoriaEmEdicaoId by rememberSaveable { mutableStateOf<Long?>(null) }
    val categoriaEmEdicao: ItemOrcamento? = itens.firstOrNull { it.categoria.id == categoriaEmEdicaoId }
    var mostrarSheet by rememberSaveable { mutableStateOf(false) }
    var modoNovoLimite by rememberSaveable { mutableStateOf(false) }
    var valorInput by rememberSaveable { mutableStateOf("") }

    fun abrirLimite(item: ItemOrcamento) {
        categoriaEmEdicaoId = item.categoria.id
        valorInput = limiteParaTexto(item.limite)
    }

    // Botão "Definir Limite" da barra inferior: abre o sheet com seletor de categoria
    LaunchedEffect(acionarNovoLimiteExterno) {
        if (acionarNovoLimiteExterno) {
            val sugerida = categoriaSugerida(itens)
            if (sugerida != null) {
                modoNovoLimite = true
                abrirLimite(sugerida)
                mostrarSheet = true
            }
            aoNovoLimiteAcionado()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        ListaDePagina(estadoLista) {
            item {
                CartaoDoGastoNoMes(itens, formatoMoeda)
                Spacer(modifier = Modifier.height(24.dp))
                Text("Categorias", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
            }

            if (itens.isEmpty()) {
                item { SemCategoriasDeDespesa() }
            } else {
                item {
                    ListaDeLimites(
                        itens = itens,
                        formatoMoeda = formatoMoeda,
                        aoAbrir = {
                            modoNovoLimite = false
                            abrirLimite(it)
                            mostrarSheet = true
                        }
                    )
                }
            }
        }

        if (mostrarSheet) {
            FolhaDoLimite(
                itens = itens,
                item = categoriaEmEdicao,
                escolherCategoria = modoNovoLimite,
                nomeMes = nomeMes,
                valor = valorInput,
                aoMudarValor = { valorInput = it },
                aoEscolher = { abrirLimite(it) },
                aoDefinir = {
                    categoriaEmEdicao?.let { item ->
                        viewModel.definirLimite(item.categoria, valorDoTexto(valorInput), aoErro = { texto -> mensagem(texto, erro = true) })
                    }
                    mostrarSheet = false
                },
                aoFechar = { mostrarSheet = false }
            )
        }
    }
}
