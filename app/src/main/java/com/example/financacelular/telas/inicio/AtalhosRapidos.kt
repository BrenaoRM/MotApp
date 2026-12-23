package com.example.financacelular.telas.inicio

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.financacelular.design.tema.AzulCartao
import com.example.financacelular.design.tema.LilasRecorrente
import com.example.financacelular.design.tema.RoxoMeta
import com.example.financacelular.design.tema.Tamanho
import com.example.financacelular.design.tema.TealParcelados
import com.example.financacelular.design.tema.VerdeOrcamento

/** Fileira de atalhos abaixo do saldo. */
@Composable
internal fun AtalhosRapidos(
    aoAbrirCartao: () -> Unit,
    aoAbrirAssinaturas: () -> Unit,
    aoAbrirParcelados: () -> Unit,
    aoAbrirMetas: () -> Unit,
    aoAbrirOrcamento: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        AtalhoRapidoCard("Fatura", Icons.Outlined.CreditCard, AzulCartao, aoAbrirCartao)
        AtalhoRapidoCard("Assinaturas", Icons.Outlined.Repeat, LilasRecorrente, aoAbrirAssinaturas)
        AtalhoRapidoCard("Parcelados", Icons.AutoMirrored.Outlined.ReceiptLong, TealParcelados, aoAbrirParcelados)
        AtalhoRapidoCard("Metas", Icons.Outlined.Flag, RoxoMeta, aoAbrirMetas)
        AtalhoRapidoCard("Orçamento", Icons.Outlined.PieChart, VerdeOrcamento, aoAbrirOrcamento)
    }
}

@Composable
private fun AtalhoRapidoCard(titulo: String, icone: ImageVector, cor: Color, onClick: () -> Unit) {
    val forma = RoundedCornerShape(16.dp)
    // Atalho compacto: ícone e nome na mesma linha
    Row(
        modifier = Modifier
            .height(Tamanho.controle)
            .clip(forma)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, forma)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 10.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Ícone na cor do atalho sobre um fundo suave da própria cor
        Box(
            modifier = Modifier
                .size(36.dp)
                .background(cor.copy(alpha = 0.16f), RoundedCornerShape(11.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icone, contentDescription = null, tint = cor, modifier = Modifier.size(Tamanho.icone))
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            titulo,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}
