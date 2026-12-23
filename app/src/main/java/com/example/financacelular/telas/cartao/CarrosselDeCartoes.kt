package com.example.financacelular.telas.cartao

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.financacelular.design.componentes.CartaoHeroDePagina
import com.example.financacelular.design.componentes.ValorDoHero
import com.example.financacelular.design.tema.AzulCartao
import com.example.financacelular.design.tema.Tamanho
import com.example.financacelular.design.tema.Verde
import com.example.financacelular.design.tema.cores
import com.example.financacelular.dominio.modelo.CartaoEntity
import com.example.financacelular.dominio.regras.calcularVencimentoFatura
import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth

/**
 * Cartão centralizado, na largura das demais seções; a última página é "Adicionar cartão".
 * [aoConfigurar] recebe o cartão, ou null para criar um novo.
 */
@Composable
internal fun CarrosselDeCartoes(
    pagerState: PagerState,
    cartoes: List<CartaoEntity>,
    fatura: FaturaDoCartao?,
    mesSelecionado: YearMonth,
    formatoMoeda: NumberFormat,
    aoConfigurar: (Long?) -> Unit
) {
    HorizontalPager(
        state = pagerState,
        pageSpacing = 10.dp,
        key = { page -> cartoes.getOrNull(page)?.id ?: -1L }
    ) { page ->
        if (page < cartoes.size) {
            val cartao = cartoes[page]
            // Total, situação e vencimento saem da mesma fatura; os cartões ao lado ficam zerados até serem escolhidos
            val faturaDele = fatura?.takeIf { it.cartaoId == cartao.id }
            val mes = faturaDele?.mes ?: mesSelecionado
            val vencimento = remember(mes, cartao) {
                calcularVencimentoFatura(
                    anoMes = mes,
                    diaVencimento = cartao.diaVencimento,
                    diaFechamento = cartao.diaFechamento
                )
            }

            CartaoFatura(
                cartao = cartao,
                valorTotal = faturaDele?.total ?: 0.0,
                faturaPaga = faturaDele?.paga ?: false,
                vencimento = vencimento,
                formatoMoeda = formatoMoeda,
                onAbrirConfig = { aoConfigurar(cartao.id) }
            )
        } else {
            CardAdicionarCartao(onClick = { aoConfigurar(null) })
        }
    }
}

/** Altura mínima do cartão da fatura; o cartão "Adicionar" usa a mesma para o carrossel ficar alinhado. */
private val AlturaCartaoFatura = 168.dp

/**
 * Cartão da fatura no estilo do app: superfície com borda fina e brilho na cor do cartão (azul, verde
 * quando paga). A cor do banco aparece só na bolinha e no brilho; a engrenagem é um ícone solto.
 */
@Composable
private fun CartaoFatura(
    cartao: CartaoEntity,
    valorTotal: Double,
    faturaPaga: Boolean,
    vencimento: LocalDate,
    formatoMoeda: NumberFormat,
    modifier: Modifier = Modifier,
    onAbrirConfig: () -> Unit
) {
    val cor by animateColorAsState(
        targetValue = if (faturaPaga) Verde else AzulCartao,
        animationSpec = tween(300),
        label = "corFatura"
    )

    // Margem interna menor que a padrão: nome, valor e vencimento ficam perto dos cantos
    CartaoHeroDePagina(
        cor = cor,
        modifier = modifier.heightIn(min = AlturaCartaoFatura),
        padding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).background(cor, CircleShape))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                cartao.nome,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            // Toque de 48dp com efeito circular; o ícone fica solto, sem moldura. O deslocamento
            // leva o ícone (não o toque) à mesma distância da borda que a bolinha à esquerda.
            Box(
                modifier = Modifier
                    .offset(x = 12.dp)
                    .size(Tamanho.toque)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onAbrirConfig),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = "Configurar cartão",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(Tamanho.icone)
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            "Total da fatura",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(2.dp))
        ValorDoHero(formatoMoeda.format(valorTotal))
        Spacer(modifier = Modifier.height(10.dp))
        EstadoFatura(faturaPaga = faturaPaga, vencimento = vencimento)
    }
}

/** Linha de estado da fatura: cinza longe do vencimento, âmbar perto, coral se vencida, verde se paga. */
@Composable
private fun EstadoFatura(faturaPaga: Boolean, vencimento: LocalDate) {
    val situacao = situacaoDaFatura(faturaPaga, vencimento, LocalDate.now())
    val cor = when (situacao.urgencia) {
        UrgenciaDaFatura.PAGA -> MaterialTheme.cores.textoGanho
        UrgenciaDaFatura.VENCIDA -> MaterialTheme.cores.textoGasto
        UrgenciaDaFatura.PERTO -> MaterialTheme.cores.alerta
        UrgenciaDaFatura.LONGE -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val icone = when (situacao.urgencia) {
        UrgenciaDaFatura.PAGA -> Icons.Outlined.Check
        UrgenciaDaFatura.VENCIDA, UrgenciaDaFatura.PERTO -> Icons.Outlined.Warning
        UrgenciaDaFatura.LONGE -> Icons.Outlined.CalendarToday
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icone, contentDescription = null, tint = cor, modifier = Modifier.size(Tamanho.iconePequeno))
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            situacao.texto,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = cor
        )
    }
}

@Composable
private fun CardAdicionarCartao(modifier: Modifier = Modifier, onClick: () -> Unit) {
    val forma = RoundedCornerShape(20.dp)
    val corTraco = MaterialTheme.colorScheme.outline
    Column(
        modifier = modifier
            .fillMaxWidth()
            .height(AlturaCartaoFatura)
            .clip(forma)
            .drawBehind {
                drawRoundRect(
                    color = corTraco,
                    cornerRadius = CornerRadius(20.dp.toPx()),
                    style = Stroke(width = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f)))
                )
            }
            .clickable(role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            Icons.Outlined.Add,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(Tamanho.iconeGrande)
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            "Adicionar cartão",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** Pontos do carrossel: o ponto da página atual se alarga (movimento curto, sem mola). */
@Composable
internal fun IndicadorDePaginas(pagerState: PagerState, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(pagerState.pageCount) { index ->
            val selecionado = pagerState.currentPage == index
            val largura by animateDpAsState(if (selecionado) 16.dp else 6.dp, tween(200), label = "larguraDot")
            val cor by animateColorAsState(
                if (selecionado) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f),
                tween(200),
                label = "corDot"
            )
            Box(
                modifier = Modifier
                    .height(6.dp)
                    .width(largura)
                    .clip(CircleShape)
                    .background(cor)
            )
        }
    }
}
