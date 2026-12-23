package com.example.financacelular.telas.graficos

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.financacelular.design.tema.Tamanho

/** Botão pequeno "Extrato ›" do hero (área de toque de 48dp, visual de 32dp); [texto] troca o rótulo. */
@Composable
fun BotaoExtratoHero(onClick: () -> Unit, modifier: Modifier = Modifier, texto: String = "Extrato") {
    val corTexto = MaterialTheme.colorScheme.onSurface
    val forma = RoundedCornerShape(50)
    // O efeito de toque fica só na pílula (clip antes do clickable); o toque continua com 48dp de altura.
    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .height(32.dp)
            .clip(forma)
            .background(corTexto.copy(alpha = 0.08f))
            .border(1.dp, MaterialTheme.colorScheme.outline, forma)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 12.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(texto, color = corTexto, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.width(2.dp))
        Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = corTexto, modifier = Modifier.size(Tamanho.iconePequeno))
    }
}
