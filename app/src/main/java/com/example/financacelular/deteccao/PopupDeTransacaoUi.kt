package com.example.financacelular.deteccao

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.financacelular.conteiner.Conteiner
import com.example.financacelular.dominio.deteccao.TransacaoDetectada
import com.example.financacelular.dominio.deteccao.cartaoDoBanco
import com.example.financacelular.dominio.modelo.CartaoEntity
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.FormaPagamento
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.telas.lancamento.NovaTransacaoViewModel
import com.example.financacelular.telas.lancamento.categoriasDaGrade
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Sem nenhum toque nesse tempo, o popup some e a transação vira notificação. */
private const val TEMPO_SEM_RESPOSTA_MS = 30_000L

/**
 * Conteúdo do popup de transação detectada (janela flutuante, ver `PopupDeTransacao`).
 * Etapas no mesmo cartão: valor, descrição, categoria, cartão (só no crédito com mais de um cartão) e confirmação;
 * depois um "Salvo" rápido.
 * Reaproveita a [NovaTransacaoViewModel] da tela Nova Transação, então salvar, a sugestão de categoria
 * e a memória "esta loja = esta categoria" funcionam igual.
 */
@Composable
fun PopupDeTransacaoConteudo(
    detectada: TransacaoDetectada,
    nomeBanco: String,
    aoPrecisarTeclado: (Boolean) -> Unit,
    aoResolver: () -> Unit,
    aoRemover: () -> Unit,
    aoExpirar: () -> Unit,
    aoMudarVoltar: ((() -> Unit)?) -> Unit
) {
    val context = LocalContext.current
    val viewModel = remember {
        Conteiner.de(context).let { NovaTransacaoViewModel(it.dados, it::classificador) }.also { it.aplicarDetectada(detectada) }
    }
    val categorias by viewModel.categorias.collectAsStateWithLifecycle()
    val cartoes by viewModel.listaCartoes.collectAsStateWithLifecycle()
    val dados = remember { Conteiner.de(context).dados }
    val contagens by remember { dados.lancamentos.contarTransacoesPorCategoria() }.collectAsStateWithLifecycle(initialValue = emptyList())
    val usoPorCategoria = remember(contagens) { contagens.associate { it.categoriaId to it.total } }

    val etapas = remember { EtapasDoPopup() }
    var visivel by remember { mutableStateOf(false) }
    val escopo = rememberCoroutineScope()

    val ehCredito = viewModel.tipo == TipoTransacao.DESPESA && viewModel.formaPagamento == FormaPagamento.CARTAO_CREDITO
    // Com um só cartão (ou nenhum) não há o que escolher: a etapa do cartão some
    val temEtapaCartao = ehCredito && cartoes.size > 1

    fun fechar() {
        aoResolver()
        escopo.launch {
            aoPrecisarTeclado(false)
            visivel = false
            delay(300)
            aoRemover()
        }
    }

    // Voltar uma etapa (seta do cabeçalho e botão voltar do sistema)
    val voltarEtapa: (() -> Unit)? = if (etapas.podeVoltar) ({ etapas.voltar(temEtapaCartao) }) else null

    // O voltar do sistema só chega à janela nas etapas com teclado (só nelas a janela tem foco)
    val acaoDoVoltar: (() -> Unit)? = voltarEtapa ?: if (etapas.corrigindoValor) etapas::pararDeCorrigir else null
    SideEffect { aoMudarVoltar(acaoDoVoltar) }

    LaunchedEffect(Unit) { visivel = true }
    // Ninguém tocou no popup: some sozinho e a transação fica na notificação, para não se perder
    var tocou by remember { mutableStateOf(false) }
    LaunchedEffect(tocou) {
        if (!tocou) {
            delay(TEMPO_SEM_RESPOSTA_MS)
            aoExpirar()
            fechar()
        }
    }
    // Só pede o foco da janela (e o teclado) enquanto há um campo de texto na tela
    LaunchedEffect(etapas.atual, etapas.corrigindoValor) { aoPrecisarTeclado(etapas.precisaDoTeclado) }
    LaunchedEffect(etapas.atual) {
        if (etapas.atual == EtapaDoPopup.SALVO) {
            delay(1100)
            fechar()
        }
    }

    // Crédito sem nenhum cartão cadastrado não teria como salvar (e a transação se perderia): lança no débito
    LaunchedEffect(Unit) {
        if (detectada.formaPagamento == FormaPagamento.CARTAO_CREDITO && dados.cartoes.listarTodosCartoesSync().isEmpty()) {
            viewModel.onFormaPagamentoChange(FormaPagamento.DEBITO)
        }
    }
    LaunchedEffect(ehCredito, cartoes) {
        if (ehCredito && viewModel.cartaoIdSelecionado == null) {
            (cartaoDoBanco(cartoes.map { it.id to it.nome }, nomeBanco) ?: cartoes.firstOrNull()?.id)
                ?.let { viewModel.onCartaoSelecionado(it) }
        }
    }

    MolduraDoPopup(visivel = visivel, aoTocar = { tocou = true }) {
        CabecalhoDoPopup(
            nomeBanco = nomeBanco,
            posicao = etapas.posicao(temEtapaCartao),
            total = etapas.total(temEtapaCartao),
            aoVoltar = voltarEtapa,
            aoFechar = ::fechar
        )
        Spacer(Modifier.height(4.dp))
        AnimatedContent(
            targetState = etapas.atual,
            transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) using SizeTransform() },
            label = "etapaDoPopup"
        ) { etapa ->
            ConteudoDaEtapa(
                etapa = etapa,
                etapas = etapas,
                detectada = detectada,
                viewModel = viewModel,
                categorias = categorias,
                usoPorCategoria = usoPorCategoria,
                cartoes = cartoes,
                temEtapaCartao = temEtapaCartao,
                aoFechar = ::fechar,
                aoResolver = aoResolver
            )
        }
    }
}

@Composable
private fun ConteudoDaEtapa(
    etapa: EtapaDoPopup,
    etapas: EtapasDoPopup,
    detectada: TransacaoDetectada,
    viewModel: NovaTransacaoViewModel,
    categorias: List<Categoria>,
    usoPorCategoria: Map<Long, Int>,
    cartoes: List<CartaoEntity>,
    temEtapaCartao: Boolean,
    aoFechar: () -> Unit,
    aoResolver: () -> Unit
) {
    val nomeDoCartao = cartoes.firstOrNull { it.id == viewModel.cartaoIdSelecionado }?.nome
    val doTipo = remember(categorias, viewModel.tipo) {
        categorias.filter { it.tipo == viewModel.tipo && !it.nome.equals("Fatura", ignoreCase = true) }
    }
    val naGrade = remember(doTipo, usoPorCategoria, viewModel.categoriaSelecionada) {
        categoriasDaGrade(doTipo, usoPorCategoria, viewModel.categoriaSelecionada)
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when (etapa) {
            EtapaDoPopup.VALOR -> EtapaValor(
                detectada = detectada,
                valor = viewModel.valor,
                corrigindo = etapas.corrigindoValor,
                aoCorrigir = etapas::corrigirValor,
                aoMudarValor = viewModel::onValorChange,
                aoConfirmar = { etapas.confirmarValor(viewModel.valor, temEtapaCartao) },
                erro = etapas.erro
            )
            EtapaDoPopup.CATEGORIA -> EtapaCategoria(
                categorias = if (etapas.verTodas) doTipo.sortedBy { it.nome.lowercase() } else naGrade,
                selecionada = viewModel.categoriaSelecionada,
                mostrandoTodas = etapas.verTodas,
                aoVerTodas = etapas::mostrarTodas,
                aoEscolher = {
                    viewModel.onCategoriaChange(it)
                    etapas.erro = null
                },
                aoConfirmar = { etapas.avancar(etapa, temEtapaCartao) }
            )
            EtapaDoPopup.DESCRICAO -> EtapaDescricao(
                descricao = viewModel.descricao,
                aoMudar = viewModel::onDescricaoChange,
                aoContinuar = { etapas.avancar(etapa, temEtapaCartao) }
            )
            EtapaDoPopup.CARTAO -> EtapaCartao(
                cartoes = cartoes.map { it.id to it.nome },
                selecionado = viewModel.cartaoIdSelecionado,
                aoEscolher = viewModel::onCartaoSelecionado,
                aoConfirmar = { etapas.avancar(etapa, temEtapaCartao) }
            )
            EtapaDoPopup.CONFIRMAR -> EtapaConfirmar(
                viewModel = viewModel,
                cartao = nomeDoCartao,
                escolheuCartao = temEtapaCartao,
                erro = etapas.erro,
                salvando = viewModel.salvando,
                aoEditar = {
                    // O resumo ainda aparece por um instante depois de salvar
                    if (!viewModel.concluido) {
                        etapas.editar(it)
                    }
                },
                aoCancelar = aoFechar,
                aoSalvar = {
                    viewModel.salvar(
                        nomeCategoriaDigitada = "",
                        aoErro = { etapas.erro = it },
                        aoSalvarComSucesso = {
                            aoResolver()
                            etapas.salvo()
                        }
                    )
                }
            )
            EtapaDoPopup.SALVO -> EtapaSalvo(viewModel.tipo, viewModel.valor)
        }
    }
}
