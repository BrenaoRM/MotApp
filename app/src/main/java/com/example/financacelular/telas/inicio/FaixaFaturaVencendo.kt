package com.example.financacelular.telas.inicio

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.financacelular.design.tema.Espaco
import com.example.financacelular.design.tema.Tamanho
import com.example.financacelular.design.tema.cores

/** Faixa no topo do Dashboard avisando que a fatura do cartão vence nos próximos dias. */
@Composable
internal fun FaixaFaturaVencendo(aoVerFatura: () -> Unit, aoDispensar: () -> Unit) {
    val cor = MaterialTheme.cores.alerta
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = cor.copy(alpha = 0.10f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(start = Espaco.lg, top = Espaco.sm, bottom = Espaco.sm, end = Espaco.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(cor.copy(alpha = 0.18f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Outlined.Warning, contentDescription = null, tint = cor, modifier = Modifier.size(Tamanho.icone))
            }
            Spacer(modifier = Modifier.width(Espaco.md))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Fatura vencendo",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Pague nos próximos dias para evitar juros.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(
                onClick = aoVerFatura,
                modifier = Modifier.heightIn(min = Tamanho.toque)
            ) {
                Text("Ver fatura", fontWeight = FontWeight.Bold, color = cor)
            }
            IconButton(onClick = aoDispensar, modifier = Modifier.size(Tamanho.toque)) {
                Icon(
                    Icons.Outlined.Close,
                    contentDescription = "Dispensar",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(Tamanho.icone)
                )
            }
        }
    }
}
