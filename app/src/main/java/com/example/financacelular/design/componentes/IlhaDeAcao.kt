package com.example.financacelular.design.componentes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.financacelular.design.tema.RoxoHero
import com.example.financacelular.design.tema.Tamanho
import com.example.financacelular.design.tema.dimens

/** Altura da ilha; mantenha em sincronia com `ALTURA_BARRA_FLUTUANTE` em InsetsPadrao.kt. */
internal val AlturaIlha = 66.dp

/**
 * Barra de ação das telas internas: a mesma ilha da navegação (largura, 66dp, cantos 20dp, borda e sombra),
 * com o botão da tela dentro. A região de baixo nunca muda de tamanho nem de posição entre as telas.
 */
@Composable
internal fun IlhaDeAcao(conteudo: @Composable RowScope.() -> Unit) {
    val forma = RoundedCornerShape(20.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = MaterialTheme.dimens.paddingScreen, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(AlturaIlha)
                .shadow(elevation = 12.dp, shape = forma)
                .clip(forma)
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline, forma)
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            content = conteudo
        )
    }
}

private val FormaBotaoIlha = RoundedCornerShape(14.dp)

/** Botão cheio dentro da ilha de ação (46dp, cantos 14dp, como o botão + da navegação). */
@Composable
internal fun BotaoIlha(
    texto: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    cor: Color = RoxoHero,
    icone: ImageVector? = null,
    enabled: Boolean = true
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(46.dp),
        shape = FormaBotaoIlha,
        colors = ButtonDefaults.buttonColors(containerColor = cor, contentColor = Color.White),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
        contentPadding = PaddingValues(horizontal = 12.dp)
    ) {
        if (icone != null) {
            Icon(icone, contentDescription = null, modifier = Modifier.size(Tamanho.icone))
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(texto, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Botão secundário dentro da ilha: contorno e fundo suaves na mesma cor. */
@Composable
internal fun BotaoIlhaSuave(
    texto: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    cor: Color = RoxoHero,
    icone: ImageVector? = null
) {
    Button(
        onClick = onClick,
        modifier = modifier.height(46.dp),
        shape = FormaBotaoIlha,
        colors = ButtonDefaults.buttonColors(containerColor = cor.copy(alpha = 0.16f), contentColor = cor),
        border = androidx.compose.foundation.BorderStroke(1.dp, cor.copy(alpha = 0.4f)),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
        contentPadding = PaddingValues(horizontal = 12.dp)
    ) {
        if (icone != null) {
            Icon(icone, contentDescription = null, modifier = Modifier.size(Tamanho.icone))
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(texto, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Campo de busca para dentro da ilha de ação (sem sombra nem borda próprias). */
@Composable
internal fun CampoBuscaIlha(
    valor: String,
    aoMudar: (String) -> Unit,
    placeholder: String,
    aoBuscar: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .height(46.dp)
            .clip(FormaBotaoIlha)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
            .padding(start = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Outlined.Search, contentDescription = "Pesquisar", tint = RoxoHero, modifier = Modifier.size(Tamanho.icone))
        Spacer(modifier = Modifier.width(10.dp))
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (valor.isEmpty()) {
                Text(placeholder, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            BasicTextField(
                value = valor,
                onValueChange = aoMudar,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(RoxoHero),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { aoBuscar() }),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (valor.isNotEmpty()) {
            IconButton(onClick = { aoMudar("") }) {
                Icon(Icons.Outlined.Clear, contentDescription = "Limpar", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(Tamanho.icone))
            }
        }
    }
}
