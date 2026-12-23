package com.example.financacelular.navegacao

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hierarchy
import com.example.financacelular.design.componentes.BotaoIlha
import com.example.financacelular.design.componentes.BotaoIlhaSuave
import com.example.financacelular.design.componentes.CampoBuscaIlha
import com.example.financacelular.design.componentes.IlhaDeAcao
import com.example.financacelular.design.componentes.LocalMensagem
import com.example.financacelular.design.tema.Coral
import com.example.financacelular.design.tema.Verde
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.telas.cartao.CartaoViewModel

private enum class ModoBarraInferior {
    PADRAO, EXTRATO, CARTAO, PARCELADOS, RECORRENTES, INVESTIMENTO, META, ORCAMENTO, CATEGORIAS
}

private fun modoDaBarra(rota: String?): ModoBarraInferior = when (rota) {
    ROTA_EXTRATO -> ModoBarraInferior.EXTRATO
    ROTA_CARTAO -> ModoBarraInferior.CARTAO
    ROTA_PARCELADOS -> ModoBarraInferior.PARCELADOS
    ROTA_RECORRENTES -> ModoBarraInferior.RECORRENTES
    ROTA_INVESTIMENTO -> ModoBarraInferior.INVESTIMENTO
    ROTA_METAS -> ModoBarraInferior.META
    ROTA_ORCAMENTO -> ModoBarraInferior.ORCAMENTO
    ROTA_CATEGORIAS -> ModoBarraInferior.CATEGORIAS
    else -> ModoBarraInferior.PADRAO
}

/** Barra flutuante: a navegação nas abas e a ação própria de cada tela interna, sobre um degradê que esconde o fim da lista. */
@Composable
internal fun BarraDoApp(
    destinoAtual: NavDestination?,
    navController: NavController,
    pedidos: PedidosDaBarra,
    expandido: Boolean,
    aoExpandir: (Boolean) -> Unit
) {
    val corFundoTema = MaterialTheme.colorScheme.background
    val corDoDegrade by animateColorAsState(
        targetValue = if (expandido) lerp(corFundoTema, Color.Black, 0.4f) else corFundoTema,
        animationSpec = tween(300),
        label = "corBaseDegrade"
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .imePadding(),
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(
                    brush = Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.25f to corDoDegrade,
                        1.0f to corDoDegrade
                    )
                )
                .navigationBarsPadding()
                .height(90.dp)
        )

        AnimatedContent(
            targetState = modoDaBarra(destinoAtual?.route),
            transitionSpec = {
                (fadeIn(tween(300)) + slideInVertically { it / 2 })
                    .togetherWith(fadeOut(tween(200)) + slideOutVertically { it / 2 })
            },
            label = "bottomBarTransform"
        ) { modo ->
            when (modo) {
                ModoBarraInferior.PADRAO -> BarraDasAbas(destinoAtual, navController, pedidos, expandido, aoExpandir)
                else -> IlhaDaTela(modo, navController, pedidos)
            }
        }
    }
}

@Composable
private fun BarraDasAbas(
    destinoAtual: NavDestination?,
    navController: NavController,
    pedidos: PedidosDaBarra,
    expandido: Boolean,
    aoExpandir: (Boolean) -> Unit
) {
    BarraInferiorPrincipal(
        estaSelecionado = { destino ->
            destinoAtual?.hierarchy?.any { it.route == destino.rota } == true
        },
        expandido = expandido,
        emAgenda = destinoAtual?.route == DestinoPrincipal.CALENDARIO.rota,
        aoSelecionar = { destino ->
            aoExpandir(false)
            val jaSelecionado = destinoAtual?.hierarchy?.any { it.route == destino.rota } == true
            if (!jaSelecionado) {
                navController.trocarAba(destino)
            }
        },
        aoAlternarAcoes = { aoExpandir(!expandido) },
        aoGasto = {
            aoExpandir(false)
            navController.abrir(rotaNovaTransacao(TipoTransacao.DESPESA))
        },
        aoGanho = {
            aoExpandir(false)
            navController.abrir(rotaNovaTransacao(TipoTransacao.RECEITA))
        },
        aoNovaAgenda = {
            aoExpandir(false)
            pedidos.novaAgenda = true
        }
    )
}

@Composable
private fun IlhaDaTela(modo: ModoBarraInferior, navController: NavController, pedidos: PedidosDaBarra) {
    val teclado = LocalSoftwareKeyboardController.current
    when (modo) {
        ModoBarraInferior.INVESTIMENTO -> IlhaDeAcao {
            BotaoIlha(
                texto = "Novo Aporte",
                onClick = { pedidos.novoInvestimento = true },
                modifier = Modifier.weight(1f),
            )
        }
        ModoBarraInferior.EXTRATO -> IlhaDeAcao {
            CampoBuscaIlha(
                valor = pedidos.pesquisaDoExtrato,
                aoMudar = { pedidos.pesquisaDoExtrato = it },
                placeholder = "Pesquisar no extrato...",
                aoBuscar = { teclado?.hide() },
                modifier = Modifier.weight(1f)
            )
            BotaoIlhaSuave(
                texto = "Filtros",
                onClick = { pedidos.filtrosDoExtrato = true },
            )
        }
        ModoBarraInferior.CARTAO -> IlhaDoCartao(pedidos.cartao)
        ModoBarraInferior.PARCELADOS -> IlhaDeAcao {
            BotaoIlha(
                texto = "Novo Parcelamento",
                onClick = { navController.abrir(rotaNovaTransacao(TipoTransacao.DESPESA, parcelado = true)) },
                modifier = Modifier.weight(1f),
            )
        }
        ModoBarraInferior.RECORRENTES -> IlhaDeAcao {
            BotaoIlha(
                texto = "Nova Recorrência",
                onClick = { navController.abrir(rotaNovaTransacao(TipoTransacao.DESPESA, recorrente = true)) },
                modifier = Modifier.weight(1f),
            )
        }
        ModoBarraInferior.META -> IlhaDeAcao {
            BotaoIlha(
                texto = "Nova Meta",
                onClick = { pedidos.novaMeta = true },
                modifier = Modifier.weight(1f),
            )
            BotaoIlhaSuave(
                texto = "Guardar valor",
                onClick = { pedidos.guardarNaMeta = true },
                modifier = Modifier.weight(1f),
            )
        }
        ModoBarraInferior.ORCAMENTO -> IlhaDeAcao {
            BotaoIlha(
                texto = "Definir Limite",
                onClick = { pedidos.novoLimite = true },
                modifier = Modifier.weight(1f),
            )
        }
        ModoBarraInferior.CATEGORIAS -> IlhaDeAcao {
            BotaoIlha(
                texto = "Nova Categoria",
                onClick = { pedidos.novaCategoria = true },
                modifier = Modifier.weight(1f),
            )
        }
        ModoBarraInferior.PADRAO -> Unit
    }
}

/**
 * A ilha é desenhada já com o botão desabilitado enquanto o ViewModel não chega, para entrar com a mesma animação das
 * outras (e não surgir de repente depois).
 */
@Composable
private fun IlhaDoCartao(cartaoViewModel: CartaoViewModel?) {
    val mensagem = LocalMensagem.current
    IlhaDeAcao {
        if (cartaoViewModel == null) {
            BotaoIlha(
                texto = "Pagar Fatura",
                onClick = {},
                modifier = Modifier.weight(1f),
                cor = Verde,
                enabled = false
            )
        } else {
            val faturaPaga by cartaoViewModel.faturaPaga.collectAsStateWithLifecycle()
            val podePagar by cartaoViewModel.podePagarFatura.collectAsStateWithLifecycle()
            val naPaginaAdicionar by cartaoViewModel.naPaginaAdicionar.collectAsStateWithLifecycle()

            if (naPaginaAdicionar) {
                BotaoIlha(
                    texto = "Adicionar Cartão",
                    onClick = { cartaoViewModel.solicitarAdicionarCartao() },
                    modifier = Modifier.weight(1f),
                )
            } else {
                BotaoIlha(
                    texto = if (!faturaPaga) "Pagar Fatura" else "Cancelar Pagamento",
                    onClick = {
                        cartaoViewModel.tocarBotaoDaFatura(
                            paga = faturaPaga,
                            aoErro = { mensagem(it, erro = true) },
                            aoPagar = { mensagem("Fatura paga") },
                            aoCancelar = { mensagem("Pagamento cancelado") }
                        )
                    },
                    modifier = Modifier.weight(1f),
                    cor = if (!faturaPaga) Verde else Coral,
                    enabled = podePagar
                )
            }
        }
    }
}
