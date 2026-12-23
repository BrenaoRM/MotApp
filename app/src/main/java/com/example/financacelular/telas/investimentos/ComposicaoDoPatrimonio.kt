package com.example.financacelular.telas.investimentos

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.financacelular.design.componentes.CartaoHeroDePagina
import com.example.financacelular.design.componentes.PilulaDePagina
import com.example.financacelular.design.componentes.ValorDoHero
import com.example.financacelular.design.tema.AmareloInvestimento
import com.example.financacelular.dominio.regras.TipoDeAporte
import com.example.financacelular.dominio.regras.montarTipos
import com.example.financacelular.telas.graficos.PaletaComposicao
import java.text.NumberFormat

/** Uma faixa da barra: um tipo de ativo, ou os menores juntos em "Outros". */
internal data class FaixaDaComposicao(val tipo: TipoDeAporte, val cor: Color)

internal fun faixasDaComposicao(totaisPorTipo: List<Pair<String, Double>>, corOutros: Color): List<FaixaDaComposicao> =
    montarTipos(totaisPorTipo).mapIndexed { i, tipo -> FaixaDaComposicao(tipo, if (tipo.ehOutros) corOutros else PaletaComposicao[i]) }

/** Patrimônio total, quantos ativos e a composição por tipo. */
@Composable
internal fun CartaoDoPatrimonio(
    quantidadeDeAtivos: Int,
    patrimonioTotal: Double,
    faixas: List<FaixaDaComposicao>,
    filtro: String,
    formatoMoeda: NumberFormat
) {
    CartaoHeroDePagina(AmareloInvestimento) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "PATRIMÔNIO TOTAL",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )
            PilulaDePagina(if (quantidadeDeAtivos == 1) "1 ativo" else "$quantidadeDeAtivos ativos")
        }

        Spacer(modifier = Modifier.height(6.dp))

        ValorDoHero(formatoMoeda.format(patrimonioTotal))

        if (faixas.isNotEmpty()) {
            Spacer(modifier = Modifier.height(16.dp))
            Column(
                modifier = Modifier.semantics(mergeDescendants = true) {
                    contentDescription = "Composição do patrimônio: " +
                        faixas.joinToString(", ") { "${it.tipo.nome} ${percentualInteiro(it.tipo.total, patrimonioTotal)}%" }
                }
            ) {
                BarraComposicao(faixas, filtro)
                Spacer(modifier = Modifier.height(10.dp))
                LegendaComposicao(faixas, filtro, patrimonioTotal)
            }
        }
    }
}

/** Barra fina de composição do patrimônio; com filtro ativo, os outros tipos esmaecem. */
@Composable
private fun BarraComposicao(faixas: List<FaixaDaComposicao>, filtro: String) {
    Row(
        modifier = Modifier.fillMaxWidth().height(8.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        faixas.forEach { faixa ->
            val alfa by animateFloatAsState(
                targetValue = if (faixa.tipo.casa(filtro)) 1f else 0.25f,
                animationSpec = tween(200),
                label = "alfaSegmento"
            )
            Box(
                modifier = Modifier
                    .weight(faixa.tipo.total.toFloat())
                    .fillMaxHeight()
                    .alpha(alfa)
                    .background(faixa.cor, RoundedCornerShape(4.dp))
            )
        }
    }
}

/** Legenda em texto da barra: bolinha, tipo e percentual. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LegendaComposicao(faixas: List<FaixaDaComposicao>, filtro: String, total: Double) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        faixas.forEach { faixa ->
            Row(
                modifier = Modifier.alpha(if (faixa.tipo.casa(filtro)) 1f else 0.4f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(8.dp).background(faixa.cor, CircleShape))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    faixa.tipo.nome,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    "${percentualInteiro(faixa.tipo.total, total)}%",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
            }
        }
    }
}
