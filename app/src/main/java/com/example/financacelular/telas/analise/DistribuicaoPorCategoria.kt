package com.example.financacelular.telas.analise

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.financacelular.design.componentes.EstadoVazio
import com.example.financacelular.design.componentes.SeletorQuadrado
import com.example.financacelular.design.tema.CoresCategoria
import com.example.financacelular.design.tema.CoresCategoriaGanhos
import com.example.financacelular.dominio.regras.fracaoDaCategoria
import com.example.financacelular.telas.graficos.CartaoAnalise
import java.text.NumberFormat

/** Gastos ou ganhos ([aba] 0 ou 1) por categoria: rosca com o total ao lado e uma linha por categoria. */
@Composable
internal fun DistribuicaoPorCategoria(
    aba: Int,
    aoMudarAba: (Int) -> Unit,
    despesasPorCategoria: List<ItemGastoCategoria>,
    receitasPorCategoria: List<ItemGastoCategoria>,
    totalDespesas: Double,
    totalReceitas: Double,
    formato: NumberFormat
) {
    CartaoAnalise(
        modifier = Modifier.animateContentSize(
            animationSpec = spring(dampingRatio = 0.9f, stiffness = 150f)
        )
    ) {
        SeletorQuadrado(
            opcoes = listOf("Gastos", "Ganhos"),
            indiceSelecionado = aba,
            aoSelecionar = aoMudarAba
        )
        Spacer(modifier = Modifier.height(18.dp))
        val gastos = aba == 0
        val dados = if (gastos) despesasPorCategoria else receitasPorCategoria
        val total = if (gastos) totalDespesas else totalReceitas
        val paletaCores = if (gastos) CoresCategoria else CoresCategoriaGanhos

        if (dados.isEmpty()) {
            EstadoVazio(Icons.Outlined.PieChart, "Nenhum registro para este gráfico no período.")
        } else {
            val maiorFatia = dados.maxByOrNull { it.total }
            val descricaoRosca = (if (gastos) "Distribuição de gastos" else "Distribuição de ganhos") +
                ": total ${formato.format(total)}" +
                (maiorFatia?.let { ", maior categoria ${it.nomeCategoria}, ${formato.format(it.total)}" } ?: "")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Rosca(
                    dados = dados,
                    total = total,
                    paleta = paletaCores,
                    modifier = Modifier
                        .size(132.dp)
                        .semantics(mergeDescendants = true) { contentDescription = descricaoRosca }
                )
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        if (gastos) "Total gasto" else "Total ganho",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        formato.format(total),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        if (dados.size == 1) "1 categoria" else "${dados.size} categorias",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            dados.forEachIndexed { index, item ->
                    LinhaDeCategoria(
                    nome = item.nomeCategoria,
                    valor = formato.format(item.total),
                    fracao = fracaoDaCategoria(item.total, total),
                    cor = paletaCores[index % paletaCores.size]
                )
            }
        }
    }
}

/** Rosca fina com as categorias; o total aparece ao lado. */
@Composable
private fun Rosca(
    dados: List<ItemGastoCategoria>,
    total: Double,
    paleta: List<Color>,
    modifier: Modifier = Modifier
) {
    val corTrilha = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
    Canvas(modifier = modifier) {
        val larguraTraco = 14.dp.toPx()
        val raio = (size.minDimension - larguraTraco) / 2
        val topLeft = Offset((size.width - raio * 2) / 2, (size.height - raio * 2) / 2)
        val tamanho = Size(raio * 2, raio * 2)
        drawArc(
            color = corTrilha,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            style = Stroke(width = larguraTraco),
            topLeft = topLeft,
            size = tamanho
        )
        val folga = if (dados.size > 1) 2f else 0f
        var anguloInicial = -90f
        dados.forEachIndexed { index, item ->
            val fracao = fracaoDaCategoria(item.total, total)
            val varredura = fracao * 360f
            drawArc(
                color = paleta[index % paleta.size],
                startAngle = anguloInicial + folga / 2,
                sweepAngle = (varredura - folga).coerceAtLeast(0.5f),
                useCenter = false,
                style = Stroke(width = larguraTraco),
                topLeft = topLeft,
                size = tamanho
            )
            anguloInicial += varredura
        }
    }
}

/** Categoria com ponto de cor, valor, percentual e uma barra fina proporcional. */
@Composable
private fun LinhaDeCategoria(
    nome: String,
    valor: String,
    fracao: Float,
    cor: Color
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.size(8.dp).background(cor, CircleShape))
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                nome,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                valor,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                "${(fracao * 100).toInt()}%",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fracao.coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .background(cor)
            )
        }
    }
}
