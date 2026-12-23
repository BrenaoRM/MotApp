package com.example.financacelular.navegacao

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.financacelular.conteiner.Conteiner
import com.example.financacelular.conteiner.PreenchimentoPendente
import com.example.financacelular.data.atualizacao.AtualizacaoDisponivel
import com.example.financacelular.data.atualizacao.AtualizacaoService
import com.example.financacelular.design.componentes.AvisoNoTopo
import com.example.financacelular.design.componentes.EstadoAviso
import com.example.financacelular.design.componentes.FolhaPeriodo
import com.example.financacelular.design.componentes.LocalEspacoCabecalho
import com.example.financacelular.design.componentes.LocalMensagem
import com.example.financacelular.design.componentes.Mensageiro
import com.example.financacelular.telas.analise.AnaliseViewModel
import com.example.financacelular.telas.assistente.AssistenteViewModel
import com.example.financacelular.telas.boasvindas.BoasVindasViewModel
import com.example.financacelular.telas.boasvindas.EtapaInicial
import com.example.financacelular.telas.boasvindas.WelcomeScreen
import com.example.financacelular.telas.configuracoes.AtualizacaoSheet
import com.example.financacelular.telas.configuracoes.ContaDriveViewModel
import com.example.financacelular.telas.deteccao.DeteccaoViewModel
import com.example.financacelular.telas.deteccao.FolhaBancosMonitorados
import com.example.financacelular.telas.deteccao.PassoDeteccaoScreen
import com.example.financacelular.telas.deteccao.rememberAcessoNotificacoes
import kotlinx.coroutines.launch

@Composable
fun AppNavigation() {
    // No escopo da Activity: as boas-vindas e as Configurações dividem a mesma conexão em andamento
    val contaDrive: ContaDriveViewModel = viewModel(factory = ContaDriveViewModel.Fabrica)
    val boasVindas: BoasVindasViewModel = viewModel(factory = BoasVindasViewModel.Fabrica)
    val deteccao: DeteccaoViewModel = viewModel(factory = DeteccaoViewModel.Fabrica)
    val etapa by boasVindas.etapa.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val estadoAviso = remember { EstadoAviso() }
    val mensagem = remember(estadoAviso) { Mensageiro(estadoAviso::mostrar) }

    if (etapa == EtapaInicial.BOAS_VINDAS) {
        CompositionLocalProvider(LocalMensagem provides mensagem) {
            WelcomeScreen(boasVindas, contaDrive)
            AvisoNoTopo(estadoAviso)
        }
        return
    }

    if (etapa == EtapaInicial.DETECCAO) {
        PassoDeteccaoScreen(deteccao)
        return
    }

    CompositionLocalProvider(LocalMensagem provides mensagem) {
        TelaPrincipal(contaDrive, deteccao, navController, estadoAviso)
    }
}

@Composable
private fun TelaPrincipal(
    contaDrive: ContaDriveViewModel,
    deteccao: DeteccaoViewModel,
    navController: NavHostController,
    estadoAviso: EstadoAviso
) {
    val mensagem = LocalMensagem.current
    var acoesAbertas by rememberSaveable { mutableStateOf(false) }
    val acessoNotificacoes by rememberUpdatedState(rememberAcessoNotificacoes())
    var mostrarBancosDeteccao by remember { mutableStateOf(false) }
    if (mostrarBancosDeteccao) FolhaBancosMonitorados(deteccao) { mostrarBancosDeteccao = false }
    val pedidos = rememberPedidosDaBarra()
    val listas = rememberListasDasTelas()
    // Ficam aqui porque o cabeçalho fixo e a conversa, fora da tela de cada um, usam o mesmo ViewModel
    val analise: AnaliseViewModel = viewModel(factory = AnaliseViewModel.Fabrica)
    val assistente: AssistenteViewModel = viewModel(factory = AssistenteViewModel.Fabrica)
    val mes = Conteiner.de(LocalContext.current).mes
    var folhaPeriodoAberta by rememberSaveable { mutableStateOf(false) }
    var alturaCabecalhoPx by remember { mutableFloatStateOf(0f) }
    val escopoLista = rememberCoroutineScope()
    // Abre uma tela interna sempre no topo (a lista fica aqui, então guardaria a rolagem da visita anterior)
    fun abrirInterna(rota: String, lista: LazyListState) {
        escopoLista.launch { lista.scrollToItem(0) }
        navController.abrir(rota)
    }

    BackHandler(enabled = acoesAbertas) { acoesAbertas = false }

    val entradaAtual by navController.currentBackStackEntryAsState()
    val destinoAtual = entradaAtual?.destination
    val rotaAtual = destinoAtual?.route

    LaunchedEffect(rotaAtual) {
        acoesAbertas = false
        if (rotaAtual != ROTA_EXTRATO) pedidos.pesquisaDoExtrato = ""
    }

    // Transação detectada numa notificação de banco: abre Nova Transação, que preenche os campos
    val transacaoDetectada by PreenchimentoPendente.atual.collectAsStateWithLifecycle()
    LaunchedEffect(transacaoDetectada) {
        transacaoDetectada?.let { navController.abrir(rotaNovaTransacao(it.tipo)) }
    }

    LaunchedEffect(contaDrive.bancoDanificado) {
        if (contaDrive.deveAvisarBancoDanificado()) {
            mensagem("Arquivo de dados danificado. Abra Configurações", erro = true)
        }
    }

    val comCabecalhoFixo = temCabecalhoFixo(rotaAtual)
    // Última rota com cabeçalho: mantém o conteúdo certo enquanto ele some indo para Configurações etc.
    var rotaDoCabecalho by remember { mutableStateOf(DestinoPrincipal.INICIO.rota) }
    if (comCabecalhoFixo && rotaAtual != null) rotaDoCabecalho = rotaAtual

    AvisoNoTopo(estadoAviso)
    @Suppress("UnusedMaterial3ScaffoldPaddingParameter")
    Scaffold(
        bottomBar = {
            if (temBarraInferior(rotaAtual)) {
                BarraDoApp(destinoAtual, navController, pedidos, acoesAbertas) { acoesAbertas = it }
            }
        }
    ) { _ ->
        Box(modifier = Modifier.fillMaxSize()) {
            CompositionLocalProvider(LocalEspacoCabecalho provides with(LocalDensity.current) { alturaCabecalhoPx.toDp() }) {
                Box(modifier = Modifier.fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = DestinoPrincipal.INICIO.rota,
                        modifier = Modifier.fillMaxSize(),
                        // Em sequência: a tela antiga some e só então a nova aparece, para os textos nunca ficarem um sobre o outro
                        enterTransition = { fadeIn(tween(TEMPO_ENTRADA, TEMPO_SAIDA, FastOutSlowInEasing)) + scaleIn(initialScale = 0.97f, animationSpec = tween(TEMPO_ENTRADA, TEMPO_SAIDA, FastOutSlowInEasing)) },
                        exitTransition = { fadeOut(tween(TEMPO_SAIDA)) },
                        popEnterTransition = { fadeIn(tween(TEMPO_ENTRADA, TEMPO_SAIDA, FastOutSlowInEasing)) + scaleIn(initialScale = 0.97f, animationSpec = tween(TEMPO_ENTRADA, TEMPO_SAIDA, FastOutSlowInEasing)) },
                        popExitTransition = { fadeOut(tween(TEMPO_SAIDA)) }
                    ) {
                        telasPrincipais(
                            navController = navController,
                            listas = listas,
                            pedidos = pedidos,
                            deteccao = deteccao,
                            analise = analise,
                            assistente = assistente,
                            acessoNotificacoes = { acessoNotificacoes },
                            abrirInterna = ::abrirInterna,
                            aoEscolherBancos = { mostrarBancosDeteccao = true }
                        )
                        telasDeConfiguracao(navController, contaDrive)
                        telaNovaTransacao(navController)
                        telasInternas(navController, listas, pedidos)
                    }
                    CabecalhoFixo(
                        visivel = comCabecalhoFixo,
                        lista = listas.da(rotaDoCabecalho),
                        alturaPx = alturaCabecalhoPx,
                        aoMedir = { alturaCabecalhoPx = it }
                    ) {
                        ConteudoDoCabecalho(
                            rotaAtual = rotaDoCabecalho,
                            mes = mes,
                            analise = analise,
                            aoAbrirConfiguracoes = { navController.abrir(ROTA_CONFIGURACOES) },
                            aoVoltar = { navController.navigateUp() },
                            aoEscolherPeriodo = { folhaPeriodoAberta = true }
                        )
                    }
                    // Tampa a faixa da barra de status para o conteúdo não passar por baixo dela
                    Box(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(MaterialTheme.colorScheme.background))
                }
            }
            AnimatedVisibility(
                visible = acoesAbertas,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.4f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { acoesAbertas = false }
                )
            }
        }
    }

    if (folhaPeriodoAberta) {
        val periodo by analise.periodo.collectAsStateWithLifecycle()
        FolhaPeriodo(
            periodo = periodo,
            aoEscolher = {
                analise.definirPeriodo(it)
                folhaPeriodoAberta = false
            },
            aoFechar = { folhaPeriodoAberta = false }
        )
    }

    AvisoDeAtualizacao()
}

/** Procura uma versão nova ao abrir o app; depois de dispensada, a folha não volta quando a Activity é recriada. */
@Composable
private fun AvisoDeAtualizacao() {
    val context = LocalContext.current
    var atualizacaoDisponivel by remember { mutableStateOf<AtualizacaoDisponivel?>(null) }
    var atualizacaoDispensada by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (atualizacaoDispensada) return@LaunchedEffect
        val versaoAtual = try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0"
        } catch (_: Exception) {
            "1.0"
        }
        atualizacaoDisponivel = AtualizacaoService.verificarAtualizacao(context, versaoAtual)
    }

    atualizacaoDisponivel?.let { atualizacao ->
        AtualizacaoSheet(
            atualizacao = atualizacao,
            aoAbrirNavegador = {
                val urlParaAbrir = atualizacao.urlApk.ifBlank { atualizacao.urlPagina }
                context.startActivity(Intent(Intent.ACTION_VIEW, urlParaAbrir.toUri()))
                atualizacaoDispensada = true
                atualizacaoDisponivel = null
            },
            aoFechar = {
                atualizacaoDispensada = true
                atualizacaoDisponivel = null
            }
        )
    }
}
