package com.example.financacelular.design.componentes

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp

// ---------------------------------------------------------------------------
// Componentes locais
// ---------------------------------------------------------------------------

/** Título de seção em texto simples, como na Home; [lateral] é um complemento discreto à direita. */
/** Alternador preto e branco de cantos quase retos: a opção ativa vira a cor do texto (preto no claro, branco no escuro). */
@Composable
internal fun SeletorQuadrado(
    opcoes: List<String>,
    indiceSelecionado: Int,
    aoSelecionar: (Int) -> Unit
) {
    val forma = RoundedCornerShape(12.dp)
    val formaAtiva = RoundedCornerShape(10.dp)
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(forma)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
            .padding(4.dp)
    ) {
        // A pílula ativa desliza de uma opção para a outra
        val larguraOpcao = maxWidth / opcoes.size
        val deslocamento by animateDpAsState(larguraOpcao * indiceSelecionado, tween(280, easing = FastOutSlowInEasing), label = "deslizeSeletor")
        Box(
            modifier = Modifier
                .offset { IntOffset(deslocamento.roundToPx(), 0) }
                .width(larguraOpcao)
                .fillMaxHeight()
                .clip(formaAtiva)
                .background(MaterialTheme.colorScheme.background)
                .border(1.dp, MaterialTheme.colorScheme.outline, formaAtiva)
        )
        Row(modifier = Modifier.fillMaxSize()) {
            opcoes.forEachIndexed { indice, texto ->
                val ativo = indice == indiceSelecionado
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(formaAtiva)
                        .clickable(role = Role.Tab, onClick = { aoSelecionar(indice) }),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        texto,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (ativo) FontWeight.Bold else FontWeight.Medium,
                        color = if (ativo) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
