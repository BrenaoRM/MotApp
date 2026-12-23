package com.example.financacelular.telas.configuracoes

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.financacelular.bloqueio.BloqueioApp
import com.example.financacelular.design.componentes.CabecalhoPadrao
import com.example.financacelular.design.componentes.ConfirmarAcaoSheet
import com.example.financacelular.design.componentes.LocalMensagem
import com.example.financacelular.design.tema.dimens
import com.example.financacelular.ia.llm.GerenciadorDeModelo
import com.example.financacelular.permissoes.encontrarActivity
import com.example.financacelular.telas.assistente.FolhaIaAvancada
import com.example.financacelular.telas.assistente.iaAvancadaSuportada
import com.example.financacelular.telas.assistente.textoDoEstadoIa
import com.example.financacelular.telas.deteccao.DeteccaoViewModel
import com.example.financacelular.telas.deteccao.FolhaBancosMonitorados
import com.example.financacelular.telas.deteccao.abrirAcessoAsNotificacoes
import com.example.financacelular.telas.deteccao.rememberAcessoNotificacoes

@Composable
fun ConfiguracoesScreen(
    viewModel: ContaDriveViewModel,
    aparencia: AparenciaViewModel = viewModel(factory = AparenciaViewModel.Fabrica),
    deteccao: DeteccaoViewModel = viewModel(factory = DeteccaoViewModel.Fabrica),
    aoAbrirCategorias: () -> Unit = {},
    aoAbrirPermissoes: () -> Unit = {},
    aoAbrirErrosDaIa: () -> Unit = {},
    aoImportarExtrato: (Uri) -> Unit = {},
    aoVoltar: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val activity = remember(context) { context.encontrarActivity() }
    val mensagem = LocalMensagem.current
    val tema by aparencia.tema.collectAsStateWithLifecycle()
    val bancosAtivos by deteccao.bancosAtivos.collectAsStateWithLifecycle()

    val acessoLiberado = rememberAcessoNotificacoes()

    // Resultado do backup também vira aviso no topo (mensagens de progresso terminam em "...")
    LaunchedEffect(viewModel.statusBackupMessage) {
        val texto = viewModel.statusBackupMessage
        if (texto.isNotEmpty() && !texto.endsWith("...")) mensagem(texto, erro = viewModel.statusBackupErro)
    }
    var confirmarRestauracao by remember { mutableStateOf(false) }
    var confirmarDesconexao by remember { mutableStateOf(false) }
    var mostrarBancos by remember { mutableStateOf(false) }
    var mostrarIa by remember { mutableStateOf(false) }
    val iaSuportada = remember { iaAvancadaSuportada(context) }
    val estadoIa by GerenciadorDeModelo.estado.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { GerenciadorDeModelo.restaurar(context) }
    var mostrarExportar by remember { mutableStateOf(false) }
    val seletorDeExtrato = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) aoImportarExtrato(uri)
    }
    var bloquearApp by remember { mutableStateOf(BloqueioApp.ativo(context)) }
    if (mostrarExportar) FolhaExportar { mostrarExportar = false }
    if (confirmarDesconexao) {
        ConfirmarAcaoSheet(
            titulo = "Desconectar o Google Drive?",
            texto = "Seus dados continuam neste aparelho e o backup fica no seu Drive. O app para de enviar backups e perde a permissão dessa conta.",
            textoConfirmar = "Desconectar",
            onConfirmar = { viewModel.desconectarGoogle() },
            onDismiss = { confirmarDesconexao = false },
            icone = Icons.Outlined.CloudOff
        )
    }
    EscolhaBackupSheet(viewModel)
    if (confirmarRestauracao) {
        ConfirmarAcaoSheet(
            titulo = "Restaurar backup?",
            texto = "Os dados do backup do Google Drive substituem os dados atuais deste aparelho. Essa ação não pode ser desfeita.",
            textoConfirmar = "Restaurar",
            onConfirmar = { viewModel.restaurarBackupDaNuvem(activity) },
            onDismiss = { confirmarRestauracao = false }
        )
    }

    if (mostrarBancos) FolhaBancosMonitorados(deteccao) { mostrarBancos = false }
    if (mostrarIa) FolhaIaAvancada { mostrarIa = false }

    val authorizationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { resultado ->
        viewModel.aoReceberResultadoAutorizacaoDrive(activity, resultado.data)
    }

    LaunchedEffect(viewModel.pedidoAutorizacaoDrive) {
        viewModel.pedidoAutorizacaoDrive?.let {
            authorizationLauncher.launch(it)
            viewModel.limparPedidoAutorizacao()
        }
    }

    val alternarBloqueio: (Boolean) -> Unit = { ligar ->
        val atividade = activity as? FragmentActivity
        when {
            atividade == null -> Unit
            ligar && !BloqueioApp.suportado() ->
                mensagem("Disponível a partir do Android 9", erro = true)
            ligar && !BloqueioApp.disponivel(context) ->
                mensagem("Defina uma senha de tela no celular primeiro", erro = true)
            // Confirma a digital antes de ligar ou desligar, para ninguém trocar sem ser o dono
            else -> BloqueioApp.confirmar(atividade, if (ligar) "Ligar o bloqueio" else "Desligar o bloqueio") {
                BloqueioApp.definirAtivo(context, ligar)
                BloqueioApp.protegerTela(atividade)
                bloquearApp = ligar
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = MaterialTheme.dimens.paddingScreen),
        contentPadding = PaddingValues(top = 16.dp, bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 16.dp)
    ) {
        item {
            CabecalhoPadrao("Configurações", aoVoltar = aoVoltar)
            Spacer(modifier = Modifier.height(16.dp))
            Spacer(modifier = Modifier.height(24.dp))
        }

        item { SecaoGeral(aoAbrirCategorias = aoAbrirCategorias, aoAbrirPermissoes = aoAbrirPermissoes) }
        item {
            SecaoDeteccao(acessoLiberado, bancosAtivos) {
                if (acessoLiberado) mostrarBancos = true
                else abrirAcessoAsNotificacoes(context)
            }
        }
        if (iaSuportada) item {
            SecaoIa(textoDoEstadoIa(estadoIa), aoAbrirIa = { mostrarIa = true }, aoAbrirErrosDaIa = aoAbrirErrosDaIa)
        }
        item { SecaoAparencia(tema, aoDefinirTema = aparencia::definirTema) }
        item { SecaoSeguranca(bloquearApp, alternarBloqueio) }
        item {
            Text("Dados e nuvem", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            CartaoDoDrive(
                viewModel,
                aoEntrarOuTrocar = { viewModel.sincronizarOuEntrarGoogle(activity) },
                aoFazerBackup = { viewModel.realizarBackupNaNuvem(activity) },
                aoRestaurar = { confirmarRestauracao = true },
                aoDesconectar = { confirmarDesconexao = true }
            )
            LinhasDaPlanilha(
                aoExportar = { mostrarExportar = true },
                aoImportar = {
                    seletorDeExtrato.launch(
                        arrayOf(
                            "text/csv", "text/comma-separated-values", "text/plain",
                            "application/vnd.ms-excel", "application/octet-stream"
                        )
                    )
                }
            )
        }
    }
}
