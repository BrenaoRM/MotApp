package com.example.financacelular.navegacao

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import com.example.financacelular.conteiner.MesSelecionado
import com.example.financacelular.design.componentes.CabecalhoPadrao
import com.example.financacelular.design.tema.dimens
import com.example.financacelular.dominio.formato.nomeDoMes
import com.example.financacelular.dominio.regras.subtituloCurto
import com.example.financacelular.dominio.regras.tituloCurto
import com.example.financacelular.telas.analise.AnaliseViewModel

/**
 * Cabeçalho das telas com cabeçalho fixo: fica fora do NavHost, então não transita com a tela; o conteúdo troca com um
 * fade curto e ele desliza até a posição da [lista] da tela nova e depois acompanha a rolagem dela.
 */
@Composable
internal fun CabecalhoFixo(
    visivel: Boolean,
    lista: LazyListState?,
    alturaPx: Float,
    aoMedir: (Float) -> Unit,
    conteudo: @Composable () -> Unit
) {
    val alturaAtual by rememberUpdatedState(alturaPx)
    val deslocamento = remember { Animatable(0f) }
    LaunchedEffect(lista) {
        fun alvo(): Float {
            if (lista == null) return 0f
            return if (lista.firstVisibleItemIndex == 0) {
                lista.firstVisibleItemScrollOffset.toFloat().coerceAtMost(alturaAtual)
            } else {
                alturaAtual
            }
        }
        // Troca de aba: o cabeçalho desliza até a posição da lista nova, no ritmo do fade/scale do NavHost
        deslocamento.animateTo(alvo(), tween(TEMPO_ENTRADA, TEMPO_SAIDA, FastOutSlowInEasing))
        // Depois acompanha a rolagem real, quadro a quadro
        snapshotFlow { alvo() }.collect { deslocamento.snapTo(it) }
    }

    AnimatedVisibility(
        visible = visivel,
        enter = fadeIn(tween(TEMPO_ENTRADA, TEMPO_SAIDA, FastOutSlowInEasing)),
        exit = fadeOut(tween(TEMPO_SAIDA))
    ) {
        Box(
            modifier = Modifier
                .graphicsLayer {
                    translationY = -deslocamento.value
                    // Esmaece enquanto sobe, para não cortar o texto de repente nem encostar nos cards
                    alpha = if (alturaPx > 0f) (1f - deslocamento.value / alturaPx * 1.4f).coerceIn(0f, 1f) else 1f
                }
                .onSizeChanged { if (it.height > alturaPx) aoMedir(it.height.toFloat()) }
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .padding(horizontal = MaterialTheme.dimens.paddingScreen)
                .padding(top = 16.dp, bottom = 16.dp)
        ) {
            conteudo()
        }
    }
}

@Composable
internal fun ConteudoDoCabecalho(
    rotaAtual: String,
    mes: MesSelecionado,
    analise: AnaliseViewModel,
    aoAbrirConfiguracoes: () -> Unit,
    aoVoltar: () -> Unit,
    aoEscolherPeriodo: () -> Unit
) {
    val mesAtual by mes.mes.collectAsStateWithLifecycle()
    val periodo by analise.periodo.collectAsStateWithLifecycle()
    Crossfade(targetState = rotaAtual, animationSpec = tween(TEMPO_SAIDA + 60)) { rota ->
        when (rota) {
            DestinoPrincipal.ANALISE.rota -> CabecalhoPadrao(
                titulo = periodo.tituloCurto(),
                subtitulo = periodo.subtituloCurto(),
                aoAbrirConfiguracoes = aoAbrirConfiguracoes,
                aoAnterior = { analise.periodoAnterior() },
                aoSeguinte = { analise.periodoSeguinte() },
                aoTocarTitulo = { aoEscolherPeriodo() }
            )
            DestinoPrincipal.ASSISTENTE.rota -> CabecalhoPadrao(
                titulo = mesAtual.nomeDoMes(),
                subtitulo = "Assistente · ${mesAtual.year}",
                aoAbrirConfiguracoes = aoAbrirConfiguracoes,
                aoAnterior = { mes.anterior() },
                aoSeguinte = { mes.seguinte() }
            )
            ROTA_CARTAO -> CabecalhoPadrao(
                titulo = mesAtual.nomeDoMes(),
                subtitulo = "Cartões · ${mesAtual.year}",
                aoVoltar = aoVoltar,
                aoAnterior = { mes.anterior() },
                aoSeguinte = { mes.seguinte() }
            )
            ROTA_ORCAMENTO -> CabecalhoPadrao(
                titulo = mesAtual.nomeDoMes(),
                subtitulo = "Orçamento · ${mesAtual.year}",
                aoVoltar = aoVoltar,
                aoAnterior = { mes.anterior() },
                aoSeguinte = { mes.seguinte() }
            )
            ROTA_RECORRENTES -> CabecalhoPadrao("Recorrentes", aoVoltar = aoVoltar)
            ROTA_PARCELADOS -> CabecalhoPadrao("Parcelamentos", aoVoltar = aoVoltar)
            ROTA_METAS -> CabecalhoPadrao("Metas", aoVoltar = aoVoltar)
            else -> CabecalhoPadrao(
                titulo = mesAtual.nomeDoMes(),
                subtitulo = mesAtual.year.toString(),
                aoAbrirConfiguracoes = aoAbrirConfiguracoes,
                aoAnterior = { mes.anterior() },
                aoSeguinte = { mes.seguinte() }
            )
        }
    }
}
