package com.example.financacelular.telas.agenda

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.financacelular.design.componentes.CartaoHeroDePagina
import com.example.financacelular.design.componentes.PilulaDePagina
import com.example.financacelular.design.componentes.ValorDoHero
import com.example.financacelular.design.tema.Coral
import com.example.financacelular.design.tema.RoxoHero
import com.example.financacelular.design.tema.Tamanho
import com.example.financacelular.design.tema.Verde

/** Resumo do dia selecionado: no mesmo desenho do cartão principal da Análise, só o essencial. */
@Composable
internal fun ResumoDiaCompacto(
    titulo: String,
    pendentes: Int,
    saldo: String,
    ganhos: String,
    gastos: String
) {
    CartaoHeroDePagina(cor = RoxoHero) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                titulo,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (pendentes > 0) {
                Spacer(modifier = Modifier.width(8.dp))
                PilulaDePagina(if (pendentes == 1) "1 pendente" else "$pendentes pendentes")
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        ValorDoHero(saldo)
        Spacer(modifier = Modifier.height(12.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        Spacer(modifier = Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            ValorDoDia(Icons.Outlined.ArrowUpward, Verde, ganhos, Modifier.weight(1f).padding(end = 14.dp))
            Box(
                Modifier
                    .width(1.dp)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.outline)
            )
            ValorDoDia(Icons.Outlined.ArrowDownward, Coral, gastos, Modifier.weight(1f).padding(start = 14.dp))
        }
    }
}

@Composable
private fun ValorDoDia(
    icone: ImageVector,
    cor: Color,
    valor: String,
    modifier: Modifier = Modifier
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier.size(24.dp).background(cor.copy(alpha = 0.16f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(icone, contentDescription = null, tint = cor, modifier = Modifier.size(Tamanho.iconePequeno))
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            valor,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false
        )
    }
}
