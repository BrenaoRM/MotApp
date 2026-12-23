package com.example.financacelular.telas.graficos

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp

internal class RotuloDeBarra(val texto: String, val subtexto: String?, val mostrar: Boolean)

/** Linha de rótulos sob as barras (dia, semana ou mês); o da barra focada fica em destaque. */
@Composable
internal fun RotulosDasBarras(rotulos: List<RotuloDeBarra>, foco: Int?, espaco: Dp) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(espaco)) {
        rotulos.forEachIndexed { indice, rotulo ->
            val cor = if (foco == indice) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    if (rotulo.mostrar) rotulo.texto else "",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (foco == indice) FontWeight.Bold else FontWeight.Medium,
                    color = cor,
                    maxLines = 1,
                    softWrap = false
                )
                if (rotulo.subtexto != null) {
                    Text(
                        rotulo.subtexto,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 9.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}
