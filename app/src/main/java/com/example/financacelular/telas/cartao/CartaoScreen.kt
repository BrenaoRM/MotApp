package com.example.financacelular.telas.cartao

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.financacelular.design.componentes.EstadoVazio
import com.example.financacelular.design.componentes.ListaDePagina
import com.example.financacelular.dominio.formato.LocalePtBr
import java.text.NumberFormat

@Composable
fun CartaoScreen(
    viewModel: CartaoViewModel = viewModel(factory = CartaoViewModel.Fabrica),
    estadoLista: LazyListState
) {
    val listaCartoesCarregada by viewModel.listaCartoes.collectAsStateWithLifecycle()
    val listaCartoes = listaCartoesCarregada.orEmpty()
    val categorias by viewModel.categorias.collectAsStateWithLifecycle()
    val categoriaPorId = remember(categorias) { categorias.associateBy { it.id } }
    val mesSelecionado by viewModel.mesSelecionado.collectAsStateWithLifecycle()
    val fatura by viewModel.fatura.collectAsStateWithLifecycle()
    val lancamentos = fatura?.lancamentos.orEmpty()

    val pagerState = rememberPagerState(pageCount = { listaCartoes.size + 1 })

    // Sincroniza a página do Pager com o ViewModel
    LaunchedEffect(pagerState.currentPage, listaCartoes) {
        if (listaCartoes.isNotEmpty() && pagerState.currentPage < listaCartoes.size) {
            viewModel.selecionarCartao(listaCartoes[pagerState.currentPage].id)
        }
    }

    val formatoMoeda = remember { NumberFormat.getCurrencyInstance(LocalePtBr) }

    var mostrarConfig by rememberSaveable { mutableStateOf(false) }
    var cartaoParaEditarId by rememberSaveable { mutableStateOf<Long?>(null) }
    val cartaoParaEditar = listaCartoes.firstOrNull { it.id == cartaoParaEditarId }
    var confirmandoExclusao by rememberSaveable { mutableStateOf(false) }

    val naPaginaAdicionar = listaCartoes.isEmpty() || pagerState.currentPage >= listaCartoes.size

    // Avisa o ViewModel quando o carrossel está na página "Adicionar cartão" (a barra inferior troca o botão)
    LaunchedEffect(naPaginaAdicionar, listaCartoesCarregada != null) {
        if (listaCartoesCarregada != null) viewModel.definirNaPaginaAdicionar(naPaginaAdicionar)
    }

    // Ao criar um cartão, o carrossel vai para ele (a página "Adicionar" tem key própria e não acompanha o índice)
    var qtdCartoesAnterior by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(listaCartoes.size, listaCartoesCarregada != null) {
        if (listaCartoesCarregada != null) {
            val anterior = qtdCartoesAnterior
            if (anterior != null && listaCartoes.size > anterior) pagerState.animateScrollToPage(anterior)
            qtdCartoesAnterior = listaCartoes.size
        }
    }

    fun abrirConfig(cartaoId: Long?) {
        cartaoParaEditarId = cartaoId
        confirmandoExclusao = false
        mostrarConfig = true
    }

    // Botão "Adicionar cartão" da barra inferior pede para abrir o formulário de novo cartão
    LaunchedEffect(Unit) {
        viewModel.pedidoAdicionarCartao.collect { abrirConfig(null) }
    }

    ListaDePagina(estadoLista) {
        item {
            if (listaCartoesCarregada != null) {
                CarrosselDeCartoes(pagerState, listaCartoes, fatura, mesSelecionado, formatoMoeda, aoConfigurar = { abrirConfig(it) })
            }

            if (listaCartoes.isNotEmpty()) {
                Spacer(modifier = Modifier.height(14.dp))
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    IndicadorDePaginas(pagerState = pagerState)
                }
            }

            if (!naPaginaAdicionar) {
                Spacer(modifier = Modifier.height(24.dp))
                TituloDosLancamentos(lancamentos.size)
            }
        }

        if (!naPaginaAdicionar) {
            if (fatura?.lancamentos?.isEmpty() == true) {
                item(key = "vazio") {
                    EstadoVazio(
                        icone = Icons.AutoMirrored.Outlined.ReceiptLong,
                        mensagem = "Não há compras na fatura deste mês para este cartão.",
                        modifier = Modifier.animateItem()
                    )
                }
            }

            if (lancamentos.isNotEmpty()) {
                item(key = "lancamentos") {
                    LancamentosDaFatura(lancamentos, categoriaPorId, formatoMoeda)
                }
            }
        }
    }

    if (mostrarConfig) {
        FolhaDoCartao(
            viewModel = viewModel,
            cartaoParaEditarId = cartaoParaEditarId,
            cartaoParaEditar = cartaoParaEditar,
            confirmandoExclusao = confirmandoExclusao,
            aoConfirmarExclusao = { confirmandoExclusao = it },
            aoExcluir = { cartaoParaEditarId = null },
            aoFechar = {
                mostrarConfig = false
                confirmandoExclusao = false
            }
        )
    }
}
