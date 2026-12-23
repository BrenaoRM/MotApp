package com.example.financacelular.telas.inicio

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.financacelular.design.tema.CorHeroAlerta
import com.example.financacelular.design.tema.Coral
import com.example.financacelular.design.tema.RoxoHero
import com.example.financacelular.design.tema.Tamanho
import com.example.financacelular.design.tema.Verde
import com.example.financacelular.design.tema.dimens
import com.example.financacelular.dominio.formato.arredondadoACentavos
import com.example.financacelular.telas.comum.ValoresVisiveis
import com.example.financacelular.telas.graficos.BotaoExtratoHero
import com.example.financacelular.telas.graficos.ColunaFluxo
import java.text.NumberFormat

/** Cartão principal do Início: saldo do mês, entradas e saídas. O brilho muda de cor quando o saldo fica negativo. */
@Composable
internal fun CartaoDoSaldo(
    totalReceitas: Double,
    totalDespesas: Double,
    serie: DashboardViewModel.SerieDoMes,
    nomeMes: String,
    formatoMoeda: NumberFormat,
    aoAbrirExtrato: () -> Unit
) {
    val saldo = (totalReceitas - totalDespesas).arredondadoACentavos()
    val saldoVisivel = ValoresVisiveis.visivel
    val corHero1 by animateColorAsState(
        targetValue = if (saldo >= 0) RoxoHero else CorHeroAlerta,
        animationSpec = tween(600),
        label = "corHero1"
    )

    // Mesmo layout em todos os temas; só as cores mudam.
    val formaHero = RoundedCornerShape(MaterialTheme.dimens.cardCornerRadius)
    val temaClaro = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val intensidadeBrilho = if (temaClaro) 0.45f else 0.75f
    val corTexto = MaterialTheme.colorScheme.onSurface
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(formaHero)
            .background(MaterialTheme.colorScheme.surface)
            .drawBehind {
                // Brilho violeta vindo do canto inferior direito
                drawRect(
                    Brush.radialGradient(
                        colors = listOf(
                            corHero1.copy(alpha = intensidadeBrilho),
                            corHero1.copy(alpha = intensidadeBrilho / 3),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.92f, size.height * 1.05f),
                        radius = size.width * 0.95f
                    )
                )
            }
            .border(1.dp, MaterialTheme.colorScheme.outline, formaHero)
    ) {
        Column(modifier = Modifier.padding(MaterialTheme.dimens.paddingMedium)) {
            val textoSaldo = if (saldoVisivel) formatoMoeda.format(saldo) else "R$ ••••••"
            val posVirgula = textoSaldo.lastIndexOf(',')
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                // Valor + olho ocupam o espaço que sobra; o botão Extrato fica fixo à direita
                Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        // Os centavos ficam menores e esmaecidos
                        if (posVirgula > 0) buildAnnotatedString {
                            append(textoSaldo.substring(0, posVirgula))
                            withStyle(SpanStyle(color = corTexto.copy(alpha = 0.55f), fontSize = 20.sp)) {
                                append(textoSaldo.substring(posVirgula))
                            }
                        } else AnnotatedString(textoSaldo),
                        style = MaterialTheme.typography.displayMedium,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = corTexto,
                        maxLines = 1,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    IconButton(
                        onClick = { ValoresVisiveis.alternar() },
                        modifier = Modifier.size(Tamanho.toque)
                    ) {
                        Icon(
                            if (saldoVisivel) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                            contentDescription = if (saldoVisivel) "Ocultar valores" else "Mostrar valores",
                            tint = corTexto.copy(alpha = 0.8f),
                            modifier = Modifier.size(Tamanho.icone)
                        )
                    }
                }
                BotaoExtratoHero(onClick = aoAbrirExtrato)
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
            ) {
                ColunaFluxo(
                    icone = Icons.Outlined.ArrowUpward,
                    corMarca = Verde,
                    valorFormatado = formatoMoeda.format(totalReceitas),
                    pontos = serie.entradas,
                    visivel = saldoVisivel,
                    descricao = "Entradas em $nomeMes: ${formatoMoeda.format(totalReceitas)}",
                    modifier = Modifier.weight(1f).padding(end = 14.dp)
                )
                Box(
                    Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.outline)
                )
                ColunaFluxo(
                    icone = Icons.Outlined.ArrowDownward,
                    corMarca = Coral,
                    valorFormatado = formatoMoeda.format(totalDespesas),
                    pontos = serie.saidas,
                    visivel = saldoVisivel,
                    descricao = "Saídas em $nomeMes: ${formatoMoeda.format(totalDespesas)}",
                    modifier = Modifier.weight(1f).padding(start = 14.dp)
                )
            }
        }
    }
}
