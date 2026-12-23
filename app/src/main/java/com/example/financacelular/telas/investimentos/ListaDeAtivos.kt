package com.example.financacelular.telas.investimentos

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.financacelular.design.tema.AmareloInvestimento
import com.example.financacelular.design.tema.Tamanho
import java.text.NumberFormat

@Composable
internal fun TituloDosAtivos(comFiltro: Boolean, filtrando: Boolean, aoFiltrar: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = Tamanho.toque),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "Seus ativos",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f)
        )
        if (comFiltro) {
            BotaoFiltroTipo(ativo = filtrando, onClick = aoFiltrar)
        }
    }
}

/** Um único cartão com todos os ativos, como as Categorias da Início. */
@Composable
internal fun ListaDeAtivos(ativos: List<InvestimentoAgrupado>, formatoMoeda: NumberFormat, aoAbrir: (InvestimentoAgrupado) -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            ativos.forEachIndexed { indice, ativo ->
                if (indice > 0) {
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 70.dp, end = 14.dp),
                        color = MaterialTheme.colorScheme.outline
                    )
                }
                LinhaAtivo(
                    ativo = ativo,
                    valor = formatoMoeda.format(ativo.valorTotal),
                    onClick = { aoAbrir(ativo) }
                )
            }
        }
    }
}

/** Linha do cartão de ativos: ícone, nome, valor, tipo e aportes, barra fina e percentual da carteira. */
@Composable
private fun LinhaAtivo(ativo: InvestimentoAgrupado, valor: String, onClick: () -> Unit) {
    val fracao = ativo.percentualDoTotal.coerceIn(0f, 1f)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .background(AmareloInvestimento.copy(alpha = 0.14f), RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Outlined.Savings, contentDescription = null, tint = AmareloInvestimento, modifier = Modifier.size(Tamanho.icone))
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    ativo.nome,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    valor,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
            Text(
                "${ativo.categoria} · " + if (ativo.aportes.size == 1) "1 aporte" else "${ativo.aportes.size} aportes",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fracao)
                            .fillMaxHeight()
                            .background(AmareloInvestimento)
                    )
                }
                Text(
                    "${(fracao * 100).toInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    modifier = Modifier.widthIn(min = 38.dp)
                )
            }
        }
    }
}
