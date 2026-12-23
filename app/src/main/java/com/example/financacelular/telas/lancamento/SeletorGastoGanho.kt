package com.example.financacelular.telas.lancamento

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.financacelular.design.tema.Coral
import com.example.financacelular.design.tema.Tamanho
import com.example.financacelular.design.tema.Verde
import com.example.financacelular.design.tema.cores

/** Gasto/Ganho: o único lugar com cor da tela (coral e verde). Blocos de raio 12, como o SeletorQuadrado. */
@Composable
internal fun SeletorGastoGanho(
    ehGasto: Boolean,
    aoSelecionar: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
            .padding(4.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        OpcaoGastoGanho("Gasto", ehGasto, Coral, MaterialTheme.cores.textoGasto, Modifier.weight(1f)) { aoSelecionar(true) }
        OpcaoGastoGanho("Ganho", !ehGasto, Verde, MaterialTheme.cores.textoGanho, Modifier.weight(1f)) { aoSelecionar(false) }
    }
}

@Composable
private fun OpcaoGastoGanho(
    texto: String,
    ativo: Boolean,
    corFundo: Color,
    corTexto: Color,
    modifier: Modifier,
    aoClicar: () -> Unit
) {
    val fundo by animateColorAsState(
        targetValue = if (ativo) corFundo.copy(alpha = 0.16f) else Color.Transparent,
        animationSpec = tween(200),
        label = "fundoGastoGanho"
    )
    val borda by animateColorAsState(
        targetValue = if (ativo) corFundo else Color.Transparent,
        animationSpec = tween(200),
        label = "bordaGastoGanho"
    )
    val forma = RoundedCornerShape(10.dp)
    Box(
        modifier = modifier
            .height(Tamanho.toque - 4.dp)
            .clip(forma)
            .background(fundo)
            .border(1.dp, borda, forma)
            .selectable(selected = ativo, role = Role.Tab, onClick = aoClicar),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = texto,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = if (ativo) FontWeight.Bold else FontWeight.SemiBold,
            color = if (ativo) corTexto else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
