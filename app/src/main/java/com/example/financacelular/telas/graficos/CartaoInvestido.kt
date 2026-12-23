package com.example.financacelular.telas.graficos

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.financacelular.design.tema.AmareloInvestimento
import com.example.financacelular.design.tema.Tamanho
import com.example.financacelular.design.tema.cores
import com.example.financacelular.dominio.formato.LocalePtBr
import java.time.YearMonth
import java.time.format.TextStyle
import kotlin.math.abs
import kotlin.math.roundToInt

/** Quanto o aporte do mês mudou sobre o do mês anterior, em %; nulo se não houve aporte no anterior. */
internal fun variacaoDoInvestido(atual: Double, anterior: Double): Int? =
    if (anterior > 0.0) ((atual - anterior) / anterior * 100).roundToInt() else null

/**
 * Card Investido: valor do mês com o botão "Investimentos ›", variação sobre o mês anterior sob o valor
 * e barras dos 6 meses que terminam no mês selecionado (último item de [aportes]). Só o botão
 * "Investimentos ›" leva à tela de investimentos ([onClick]); o resto do card não é tocável.
 */
@Composable
fun CartaoInvestido(
    aportes: List<TotalMensalInvestimento>,
    valorFormatado: String,
    visivel: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (aportes.size < 2) return
    val forma = RoundedCornerShape(20.dp)
    val corTexto = MaterialTheme.colorScheme.onSurface
    val corNeutra = corTexto.copy(alpha = 0.13f)

    val meses = aportes.map { YearMonth.parse(it.anoMes) }
    val rotulos = meses.map { it.month.getDisplayName(TextStyle.SHORT, LocalePtBr).take(3).lowercase() }
    val nomeMes = meses.last().month.getDisplayName(TextStyle.FULL, LocalePtBr)
    val atual = aportes.last().total
    val anterior = aportes[aportes.size - 2].total
    val variacao = variacaoDoInvestido(atual, anterior)
    val maximo = aportes.maxOf { it.total }

    val textoValor = if (visivel) valorFormatado.replace("R$", "").trim() else "••••"
    val posVirgula = textoValor.lastIndexOf(',')
    val descricao = if (!visivel) "Investido em $nomeMes, valor oculto" else buildString {
        append("Investido em $nomeMes: $valorFormatado")
        if (variacao != null) append(", ${if (variacao >= 0) "mais" else "menos"} ${abs(variacao)}% que ${rotulos[rotulos.size - 2]}")
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(forma)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, forma)
            .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(fontSize = 12.sp, color = corTexto.copy(alpha = 0.6f))) { append("R$ ") }
                    if (posVirgula > 0) {
                        append(textoValor.substring(0, posVirgula))
                        withStyle(SpanStyle(color = corTexto.copy(alpha = 0.55f), fontSize = 15.sp)) {
                            append(textoValor.substring(posVirgula))
                        }
                    } else {
                        append(textoValor)
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .semantics { contentDescription = descricao },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = corTexto,
                maxLines = 1,
                softWrap = false
            )
            BotaoExtratoHero(onClick = onClick, texto = "Investimentos")
        }
        if (visivel && variacao != null) {
            val cor = if (variacao >= 0) MaterialTheme.cores.textoGanho else MaterialTheme.cores.textoGasto
            // A variação já está na descrição do valor; evita ler duas vezes
            Row(modifier = Modifier.clearAndSetSemantics { }, verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (variacao >= 0) Icons.Outlined.ArrowUpward else Icons.Outlined.ArrowDownward,
                    contentDescription = null,
                    tint = cor,
                    modifier = Modifier.size(Tamanho.iconePequeno)
                )
                Spacer(Modifier.width(3.dp))
                Text(
                    "${abs(variacao)}% vs. ${rotulos[rotulos.size - 2]}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = cor,
                    maxLines = 1
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth().height(48.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            aportes.forEachIndexed { indice, aporte ->
                // Valores ocultos: barras de altura igual, para não revelar a proporção
                val altura = when {
                    !visivel -> 16.dp
                    maximo > 0.0 -> (48.dp * (aporte.total / maximo).toFloat()).coerceAtLeast(4.dp)
                    else -> 4.dp
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(altura)
                        .background(
                            if (visivel && indice == aportes.lastIndex) AmareloInvestimento else corNeutra,
                            RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp, bottomStart = 3.dp, bottomEnd = 3.dp)
                        )
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            rotulos.forEachIndexed { indice, rotulo ->
                val ehAtual = indice == rotulos.lastIndex
                Text(
                    rotulo,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (ehAtual) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (ehAtual) corTexto else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
