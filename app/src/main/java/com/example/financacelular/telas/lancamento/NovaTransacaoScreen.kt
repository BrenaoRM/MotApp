package com.example.financacelular.telas.lancamento

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.financacelular.conteiner.PreenchimentoPendente
import com.example.financacelular.design.componentes.CampoApp
import com.example.financacelular.design.componentes.CampoValor
import com.example.financacelular.design.componentes.LocalMensagem
import com.example.financacelular.design.componentes.rememberFecharTeclado
import com.example.financacelular.design.tema.Tamanho
import com.example.financacelular.design.tema.dimens
import com.example.financacelular.dominio.modelo.FormaPagamento
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.telas.categorias.CategoriasViewModel

@Composable
fun NovaTransacaoScreen(
    viewModel: NovaTransacaoViewModel = viewModel(factory = NovaTransacaoViewModel.Fabrica),
    tipoInicial: TipoTransacao = TipoTransacao.DESPESA,
    isParceladoInicial: Boolean = false,
    isRecorrenteInicial: Boolean = false,
    aoSalvar: () -> Unit = {},
    aoFechar: () -> Unit = {}
) {
    // Declarado antes dos outros efeitos: eles rodam em ordem, então os argumentos valem antes da detecção
    LaunchedEffect(Unit) { viewModel.aplicarArgumentos(tipoInicial, isParceladoInicial, isRecorrenteInicial) }

    // Transação detectada numa notificação de banco: preenche o que o banco informou
    val transacaoDetectada by PreenchimentoPendente.atual.collectAsStateWithLifecycle()
    LaunchedEffect(transacaoDetectada) {
        transacaoDetectada?.let {
            viewModel.aplicarDetectada(it)
            PreenchimentoPendente.consumir()
        }
    }

    val categorias by viewModel.categorias.collectAsStateWithLifecycle()
    val listaCartoes by viewModel.listaCartoes.collectAsStateWithLifecycle()
    val categoriasViewModel: CategoriasViewModel = viewModel(factory = CategoriasViewModel.Fabrica)
    val itensCategoria by categoriasViewModel.itens.collectAsStateWithLifecycle()

    val folhas = rememberFolhasAbertas()
    // Abrir a data com o teclado aberto: espera o teclado fechar antes de subir o calendário
    var pedindoData by remember { mutableStateOf(false) }
    val fecharTeclado = rememberFecharTeclado()
    LaunchedEffect(pedindoData) {
        if (pedindoData) {
            fecharTeclado()
            folhas.data = true
            pedindoData = false
        }
    }

    LaunchedEffect(listaCartoes) {
        if (viewModel.cartaoIdSelecionado == null && listaCartoes.isNotEmpty()) {
            viewModel.onCartaoSelecionado(listaCartoes.first().id)
        }
    }
    LaunchedEffect(categorias, folhas.escolherPorNome) {
        val nome = folhas.escolherPorNome ?: return@LaunchedEffect
        categorias.find { it.tipo == viewModel.tipo && it.nome.equals(nome, ignoreCase = true) }?.let {
            viewModel.onCategoriaChange(it)
            folhas.escolherPorNome = null
        }
    }

    val ehGasto = viewModel.tipo == TipoTransacao.DESPESA
    val ehCredito = ehGasto && viewModel.formaPagamento == FormaPagamento.CARTAO_CREDITO
    val categoriasDoTipo = categorias.filter { it.tipo == viewModel.tipo }.sortedBy { it.nome.lowercase() }

    // Grade: as mais usadas (sem a "Fatura", que é do sistema); a escolhida sempre aparece
    val usoPorCategoria = itensCategoria.orEmpty().associate { it.categoria.id to it.lancamentos }
    val rankingIa = viewModel.rankingIa
    val naGrade = remember(categoriasDoTipo, usoPorCategoria, viewModel.categoriaSelecionada, rankingIa) {
        categoriasDaGrade(categoriasDoTipo, usoPorCategoria, viewModel.categoriaSelecionada, rankingIa)
    }

    val mensagem = LocalMensagem.current
    val avisarErro: (String) -> Unit = { mensagem(it, erro = true) }
    val hapticFeedback = LocalHapticFeedback.current

    // Pelo estado, e não pelo retorno de `salvar`: se a tela girar no meio da gravação, quem fecha é a tela nova
    LaunchedEffect(viewModel.concluido) {
        if (viewModel.concluido) {
            hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
            mensagem("Transação salva")
            aoSalvar()
        }
    }

    BackHandler(enabled = viewModel.salvando) {}

    val focoValor = remember { FocusRequester() }
    val teclado = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        focoValor.requestFocus()
        teclado?.show()
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .imePadding()
            ) {
                // Salvando ou salvo, a tela já vai sair: fechar também voltaria duas telas
                CabecalhoDaNovaTransacao(aoFechar = { if (!viewModel.salvando && !viewModel.concluido) aoFechar() })
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = MaterialTheme.dimens.paddingScreen)
                        .padding(top = 8.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SeletorGastoGanho(
                        ehGasto = ehGasto,
                        aoSelecionar = { gasto ->
                            val novoTipo = if (gasto) TipoTransacao.DESPESA else TipoTransacao.RECEITA
                            if (viewModel.tipo != novoTipo) {
                                viewModel.definirTipoInicial(novoTipo)
                                viewModel.onCategoriaChange(null)
                                folhas.escolherPorNome = null
                            }
                        }
                    )
                    ValorEDescricao(viewModel, ehGasto, focoValor)
                    SecaoDeCategorias(
                        categorias = naGrade,
                        escolhidaId = viewModel.categoriaSelecionada?.id,
                        sugeridaPelaIaId = viewModel.sugeridaPelaIaId,
                        aoEscolher = viewModel::onCategoriaChange,
                        aoVerTodas = { folhas.todas = true }
                    )
                    SecaoDeData(viewModel.data, aoEscolher = viewModel::onDataChange, aoAbrirCalendario = { pedindoData = true })
                    if (ehGasto) SecaoDePagamento(viewModel, listaCartoes, ehCredito)
                    SecaoDeRecorrencia(
                        viewModel = viewModel,
                        ehGasto = ehGasto,
                        ehCredito = ehCredito,
                        cartaoNome = listaCartoes.find { it.id == viewModel.cartaoIdSelecionado }?.nome
                    )
                }
                BotaoSalvarLancamento(viewModel, avisarErro)
            }
        }

        FolhasDaNovaTransacao(folhas, viewModel, categoriasViewModel, categoriasDoTipo, itensCategoria)
    }
}

@Composable
private fun CabecalhoDaNovaTransacao(aoFechar: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = MaterialTheme.dimens.paddingScreen)
            .padding(top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // X solto, sem círculo (como nos sheets)
        IconButton(onClick = aoFechar, modifier = Modifier.size(Tamanho.toque)) {
            Icon(
                Icons.Outlined.Close,
                contentDescription = "Fechar",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(Tamanho.iconeGrande)
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = "Nova transação",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
    }
}

/** A pergunta com o valor grande no centro e, embaixo, o campo da descrição. */
@Composable
private fun ValorEDescricao(viewModel: NovaTransacaoViewModel, ehGasto: Boolean, foco: FocusRequester) {
    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = if (ehGasto) "Quanto você gastou?" else "Quanto você recebeu?",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        CampoValor(
            valor = viewModel.valor,
            aoMudar = viewModel::onValorChange,
            foco = foco
        )
    }

    CampoApp(
        valor = viewModel.descricao,
        aoMudar = viewModel::onDescricaoChange,
        rotulo = if (viewModel.ehRecorrente || viewModel.ehParcelado) "Nome (ex.: Salário, Netflix)" else "Descrição",
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done)
    )
}
