package com.example.financacelular.deteccao

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.financacelular.design.R
import com.example.financacelular.design.tema.RoxoHero
import com.example.financacelular.design.tema.Tamanho

/** Banco de onde veio o aviso, a etapa em que está e os botões de voltar e fechar. */
@Composable
internal fun CabecalhoDoPopup(nomeBanco: String, posicao: Int, total: Int, aoVoltar: (() -> Unit)?, aoFechar: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 36.dp)) {
        // Espaço fixo à esquerda: a logo dá lugar à seta nas etapas 2 a 4, sem empurrar o resto do cabeçalho
        if (aoVoltar != null) {
            Box(
                modifier = Modifier
                    .size(Tamanho.toque)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = aoVoltar),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "Voltar",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(Tamanho.icone)
                )
            }
        } else {
            Box(modifier = Modifier.size(Tamanho.toque), contentAlignment = Alignment.Center) {
                val forma = RoundedCornerShape(7.dp)
                Box(modifier = Modifier.size(22.dp).clip(forma).semantics { contentDescription = "MotApp" }) {
                    Image(painterResource(R.drawable.ic_launcher_background), contentDescription = null, modifier = Modifier.size(22.dp))
                    Image(painterResource(R.drawable.ic_launcher_foreground), contentDescription = null, modifier = Modifier.size(22.dp))
                }
            }
        }
        Text(
            nomeBanco,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.semantics { contentDescription = "Etapa ${posicao + 1} de $total" }
        ) {
            repeat(total) { i ->
                Box(
                    Modifier
                        .size(width = 14.dp, height = 3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (i <= posicao) RoxoHero else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f))
                )
            }
        }
        Box(
            modifier = Modifier
                .size(Tamanho.toque)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = aoFechar),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Outlined.Close,
                contentDescription = "Fechar",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(Tamanho.icone)
            )
        }
    }
}
