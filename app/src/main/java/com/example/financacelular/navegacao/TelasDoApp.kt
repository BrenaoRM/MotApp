package com.example.financacelular.navegacao

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.telas.agenda.CalendarioScreen
import com.example.financacelular.telas.analise.AnaliseScreen
import com.example.financacelular.telas.analise.AnaliseViewModel
import com.example.financacelular.telas.assistente.AssistenteScreen
import com.example.financacelular.telas.assistente.AssistenteViewModel
import com.example.financacelular.telas.assistente.ConversaScreen
import com.example.financacelular.telas.assistente.ErrosDaIaScreen
import com.example.financacelular.telas.cartao.CartaoScreen
import com.example.financacelular.telas.cartao.CartaoViewModel
import com.example.financacelular.telas.categorias.CategoriasScreen
import com.example.financacelular.telas.configuracoes.ConfiguracoesScreen
import com.example.financacelular.telas.configuracoes.ContaDriveViewModel
import com.example.financacelular.telas.configuracoes.PermissoesScreen
import com.example.financacelular.telas.deteccao.DeteccaoViewModel
import com.example.financacelular.telas.deteccao.abrirAcessoAsNotificacoes
import com.example.financacelular.telas.extrato.ExtratoScreen
import com.example.financacelular.telas.importar.ImportarExtratoScreen
import com.example.financacelular.telas.inicio.DashboardScreen
import com.example.financacelular.telas.investimentos.InvestimentoScreen
import com.example.financacelular.telas.lancamento.NovaTransacaoScreen
import com.example.financacelular.telas.metas.MetaScreen
import com.example.financacelular.telas.orcamento.OrcamentoScreen
import com.example.financacelular.telas.parcelados.ParceladosScreen
import com.example.financacelular.telas.recorrentes.RecorrenteScreen

/** As quatro abas e a conversa do Assistente, que divide o ViewModel com a aba dele. */
internal fun NavGraphBuilder.telasPrincipais(
    navController: NavController,
    listas: ListasDasTelas,
    pedidos: PedidosDaBarra,
    deteccao: DeteccaoViewModel,
    analise: AnaliseViewModel,
    assistente: AssistenteViewModel,
    acessoNotificacoes: () -> Boolean,
    abrirInterna: (String, LazyListState) -> Unit,
    aoEscolherBancos: () -> Unit
) {
    composable(DestinoPrincipal.INICIO.rota) {
        val contexto = LocalContext.current
        val bancosAtivos by deteccao.bancosAtivos.collectAsStateWithLifecycle()
        val dicaDispensada by deteccao.dicaDispensada.collectAsStateWithLifecycle()
        DashboardScreen(
            estadoLista = listas.inicio,
            aoAbrirExtrato = { navController.abrir(ROTA_EXTRATO) },
            aoAbrirInvestimento = { navController.abrir(ROTA_INVESTIMENTO) },
            aoAbrirCartao = { abrirInterna(ROTA_CARTAO, listas.cartao) },
            aoAbrirAssinaturas = { abrirInterna(ROTA_RECORRENTES, listas.recorrentes) },
            aoAbrirParcelados = { abrirInterna(ROTA_PARCELADOS, listas.parcelados) },
            aoAbrirOrcamento = { abrirInterna(ROTA_ORCAMENTO, listas.orcamento) },
            aoAbrirMetas = { abrirInterna(ROTA_METAS, listas.metas) },
            mostrarDicaDeteccao = !dicaDispensada && (!acessoNotificacoes() || bancosAtivos.isEmpty()),
            aoLigarDeteccao = {
                if (acessoNotificacoes()) aoEscolherBancos()
                else abrirAcessoAsNotificacoes(contexto)
            },
            aoDispensarDeteccao = { deteccao.dispensarDica() }
        )
    }
    composable(DestinoPrincipal.ANALISE.rota) {
        AnaliseScreen(viewModel = analise, estadoLista = listas.analise)
    }
    composable(DestinoPrincipal.CALENDARIO.rota) {
        CalendarioScreen(
            estadoLista = listas.agenda,
            acionarNovaAgendaExterno = pedidos.novaAgenda,
            aoNovaAgendaAcionada = { pedidos.novaAgenda = false }
        )
    }
    composable(DestinoPrincipal.ASSISTENTE.rota) {
        AssistenteScreen(
            viewModel = assistente,
            aoConversar = { navController.abrir(ROTA_CONVERSA) }
        )
    }
    composable(ROTA_CONVERSA) {
        ConversaScreen(
            viewModel = assistente,
            aoVoltar = { navController.navigateUp() },
            aoVerLancamentos = { navController.abrir(ROTA_EXTRATO) },
        )
    }
}

internal fun NavGraphBuilder.telasDeConfiguracao(navController: NavController, contaDrive: ContaDriveViewModel) {
    composable(ROTA_CONFIGURACOES) {
        ConfiguracoesScreen(
            viewModel = contaDrive,
            aoAbrirCategorias = { navController.abrir(ROTA_CATEGORIAS) },
            aoAbrirPermissoes = { navController.abrir(ROTA_PERMISSOES) },
            aoAbrirErrosDaIa = { navController.abrir(ROTA_ERROS_DA_IA) },
            aoImportarExtrato = { uri -> navController.abrir(rotaImportarExtrato(uri)) },
            aoVoltar = { navController.navigateUp() }
        )
    }
    composable(
        route = ROTA_IMPORTAR_EXTRATO,
        arguments = listOf(navArgument("uri") { type = NavType.StringType; defaultValue = "" })
    ) {
        ImportarExtratoScreen(aoVoltar = { navController.navigateUp() })
    }
    composable(ROTA_ERROS_DA_IA) {
        ErrosDaIaScreen(aoVoltar = { navController.navigateUp() })
    }
    composable(ROTA_PERMISSOES) {
        PermissoesScreen(aoVoltar = { navController.navigateUp() })
    }
}

internal fun NavGraphBuilder.telaNovaTransacao(navController: NavController) {
    composable(
        route = ROTA_NOVA_TRANSACAO,
        arguments = listOf(
            navArgument("tipo") { type = NavType.StringType; defaultValue = "DESPESA" },
            navArgument("parcelado") { type = NavType.BoolType; defaultValue = false },
            navArgument("recorrente") { type = NavType.BoolType; defaultValue = false }
        )
    ) { backStackEntry ->
        val tipoTexto = backStackEntry.arguments?.getString("tipo") ?: "DESPESA"
        val isParcelado = backStackEntry.arguments?.getBoolean("parcelado") ?: false
        val isRecorrente = backStackEntry.arguments?.getBoolean("recorrente") ?: false
        NovaTransacaoScreen(
            tipoInicial = TipoTransacao.valueOf(tipoTexto),
            isParceladoInicial = isParcelado,
            isRecorrenteInicial = isRecorrente,
            aoSalvar = { navController.navigateUp() },
            aoFechar = { navController.navigateUp() }
        )
    }
}

/** Telas abertas a partir do Início (e Categorias, a partir de Configurações). */
internal fun NavGraphBuilder.telasInternas(navController: NavController, listas: ListasDasTelas, pedidos: PedidosDaBarra) {
    composable(ROTA_ORCAMENTO) {
        OrcamentoScreen(
            acionarNovoLimiteExterno = pedidos.novoLimite,
            aoNovoLimiteAcionado = { pedidos.novoLimite = false },
            estadoLista = listas.orcamento
        )
    }
    composable(ROTA_METAS) {
        MetaScreen(
            acionarNovaMetaExterna = pedidos.novaMeta,
            aoMetaAcionada = { pedidos.novaMeta = false },
            acionarGuardarValorExterno = pedidos.guardarNaMeta,
            aoGuardarValorAcionado = { pedidos.guardarNaMeta = false },
            estadoLista = listas.metas
        )
    }
    composable(ROTA_RECORRENTES) {
        RecorrenteScreen(estadoLista = listas.recorrentes)
    }
    composable(ROTA_CARTAO) { backStackEntry ->
        val cartaoViewModel: CartaoViewModel = viewModel(backStackEntry, factory = CartaoViewModel.Fabrica)
        SideEffect { pedidos.cartao = cartaoViewModel }
        DisposableEffect(cartaoViewModel) {
            onDispose { if (pedidos.cartao === cartaoViewModel) pedidos.cartao = null }
        }
        CartaoScreen(
            viewModel = cartaoViewModel,
            estadoLista = listas.cartao
        )
    }
    composable(ROTA_EXTRATO) {
        ExtratoScreen(
            textoPesquisa = pedidos.pesquisaDoExtrato,
            acionarFiltrosExterno = pedidos.filtrosDoExtrato,
            aoFiltrosAcionado = { pedidos.filtrosDoExtrato = false },
            aoVoltar = { navController.navigateUp() }
        )
    }
    composable(ROTA_INVESTIMENTO) {
        InvestimentoScreen(
            acionarNovoAporteExterno = pedidos.novoInvestimento,
            aoAporteAcionado = { pedidos.novoInvestimento = false },
            aoVoltar = { navController.navigateUp() }
        )
    }
    composable(ROTA_PARCELADOS) {
        ParceladosScreen(estadoLista = listas.parcelados)
    }
    composable(ROTA_CATEGORIAS) {
        CategoriasScreen(
            acionarNovaExterna = pedidos.novaCategoria,
            aoNovaAcionada = { pedidos.novaCategoria = false },
            aoVoltar = { navController.navigateUp() }
        )
    }
}
