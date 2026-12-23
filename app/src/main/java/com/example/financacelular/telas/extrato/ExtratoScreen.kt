package com.example.financacelular.telas.extrato

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.financacelular.design.componentes.CabecalhoPadrao
import com.example.financacelular.design.componentes.FolhaPeriodo
import com.example.financacelular.design.componentes.LocalMensagem
import com.example.financacelular.design.componentes.porNomeOuNulo
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.regras.Periodo
import com.example.financacelular.dominio.regras.subtituloCurto
import com.example.financacelular.dominio.regras.tituloCurto
import com.example.financacelular.telas.lancamento.BottomSheetEditarTransacao
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun ExtratoScreen(
    viewModel: ExtratoViewModel = viewModel(factory = ExtratoViewModel.Fabrica),
    textoPesquisa: String = "",
    acionarFiltrosExterno: Boolean = false,
    aoFiltrosAcionado: () -> Unit = {},
    aoVoltar: (() -> Unit)? = null
) {
    val mensagem = LocalMensagem.current
    val avisarErro: (String) -> Unit = { mensagem(it, erro = true) }
    val lancamentos by viewModel.lancamentos.collectAsStateWithLifecycle()
    val categorias by viewModel.categorias.collectAsStateWithLifecycle()
    val cartoes by viewModel.cartoes.collectAsStateWithLifecycle()

    var filtroTipo by rememberSaveable(stateSaver = porNomeOuNulo()) { mutableStateOf<TipoTransacao?>(null) }
    var filtroCategoriaId by rememberSaveable { mutableStateOf<Long?>(null) }
    val filtroCategoria = categorias.find { it.id == filtroCategoriaId }
    var transacaoEmEdicaoId by rememberSaveable { mutableStateOf<Long?>(null) }
    val transacaoEmEdicao = transacaoEmEdicaoId?.let { id ->
        lancamentos?.let { l -> l.realizados.find { it.id == id } ?: l.pendentes.find { it.id == id } }
    }

    var mostrarFiltros by rememberSaveable { mutableStateOf(false) }
    // Período do extrato: abre no mês atual
    var periodoInicio by rememberSaveable { mutableStateOf(YearMonth.now().atDay(1)) }
    var periodoFim by rememberSaveable { mutableStateOf(YearMonth.now().atEndOfMonth()) }
    val periodo = Periodo(periodoInicio, periodoFim)
    var mostrarFolhaPeriodo by rememberSaveable { mutableStateOf(false) }

    // O botão "Filtros" fica na ilha de ação (AppNavigation)
    LaunchedEffect(acionarFiltrosExterno) {
        if (acionarFiltrosExterno) {
            mostrarFiltros = true
            aoFiltrosAcionado()
        }
    }

    val filtro = FiltroDoExtrato(periodo, filtroTipo, filtroCategoriaId, textoPesquisa)
    val hoje = LocalDate.now()
    val secoes = remember(lancamentos, filtro, categorias, hoje) { lancamentos?.emSecoes(filtro, categorias, hoje) }

    ListaDoExtrato(
        secoes = secoes,
        categorias = categorias,
        cartoes = cartoes,
        textoPesquisa = textoPesquisa,
        cabecalho = {
            // O período fica no próprio cabeçalho; tocar nele abre a folha de escolha
            CabecalhoPadrao(
                titulo = periodo.tituloCurto(),
                subtitulo = "Extrato · " + periodo.subtituloCurto(),
                aoVoltar = aoVoltar,
                aoAnterior = { periodo.deslocar(-1).let { periodoInicio = it.inicio; periodoFim = it.fim } },
                aoSeguinte = { periodo.deslocar(1).let { periodoInicio = it.inicio; periodoFim = it.fim } },
                aoTocarTitulo = { mostrarFolhaPeriodo = true }
            )
        },
        filtrosAtivos = if (filtroTipo == null && filtroCategoriaId == null) null else {
            {
                ChipsDeFiltro(
                    tipo = filtroTipo,
                    categoria = filtroCategoria,
                    aoTirarTipo = { filtroTipo = null },
                    aoTirarCategoria = { filtroCategoriaId = null }
                )
            }
        },
        aoTocar = { transacaoEmEdicaoId = it.id }
    )

    transacaoEmEdicao?.let { transacao ->
        BottomSheetEditarTransacao(
            transacao = transacao,
            categorias = categorias,
            cartoes = cartoes,
            onDismiss = { transacaoEmEdicaoId = null },
            onSalvar = {
                viewModel.atualizar(it, avisarErro)
                transacaoEmEdicaoId = null
            },
            onExcluir = {
                viewModel.excluir(transacao, avisarErro)
                transacaoEmEdicaoId = null
            }
        )
    }

    if (mostrarFiltros) {
        FolhaDeFiltros(
            tipo = filtroTipo,
            aoMudarTipo = { filtroTipo = it },
            categorias = categorias,
            categoria = filtroCategoria,
            aoMudarCategoria = { filtroCategoriaId = it },
            aoFechar = { mostrarFiltros = false }
        )
    }

    if (mostrarFolhaPeriodo) {
        FolhaPeriodo(
            periodo = periodo,
            aoEscolher = {
                periodoInicio = it.inicio
                periodoFim = it.fim
                mostrarFolhaPeriodo = false
            },
            aoFechar = { mostrarFolhaPeriodo = false }
        )
    }
}
