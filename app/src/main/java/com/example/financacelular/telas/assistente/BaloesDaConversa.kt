package com.example.financacelular.telas.assistente

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.financacelular.design.tema.RoxoHero
import com.example.financacelular.design.tema.Tamanho
import com.example.financacelular.ia.conversa.Mensagem

/** Discreto, embaixo da última resposta; depois de salvo vira "Anotado". */
@Composable
internal fun NaoEraIsso(marcada: Boolean, aoTocar: () -> Unit) {
    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = Modifier
            .offset(y = (-10).dp)
            .heightIn(min = Tamanho.toque)
            .then(if (marcada) Modifier else Modifier.clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClick = aoTocar))
            .padding(horizontal = 6.dp)
    ) {
        Text(
            if (marcada) "Anotado" else "Não era isso",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** Sugestão ou resposta pronta que a pessoa toca para enviar. */
@Composable
internal fun Pilula(texto: String, modifier: Modifier = Modifier, aoTocar: () -> Unit) {
    Surface(
        onClick = aoTocar,
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier.heightIn(min = Tamanho.toque)
    ) {
        Box(contentAlignment = Alignment.CenterStart, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(texto, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** O que o app está calculando para a resposta. */
@Composable
internal fun AvisoDeConsulta(texto: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(horizontal = 4.dp).semantics { liveRegion = LiveRegionMode.Polite }
    ) {
        Box(Modifier.size(8.dp).background(RoxoHero, CircleShape))
        Text(texto, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** O texto da resposta com a frase em andamento no fim: os números escondidos ganham fundo e vem o cursor. */
@Composable
private fun comParcial(texto: String, parcial: String): AnnotatedString {
    val fundo = MaterialTheme.colorScheme.surfaceVariant
    val apagado = MaterialTheme.colorScheme.onSurfaceVariant
    return buildAnnotatedString {
        append(texto)
        if (parcial.isEmpty()) return@buildAnnotatedString
        if (texto.isNotEmpty()) append(' ')
        val inicio = length
        append(parcial)
        var i = parcial.indexOf(ESCONDIDO)
        while (i >= 0) {
            addStyle(SpanStyle(color = apagado, background = fundo), inicio + i, inicio + i + ESCONDIDO.length)
            i = parcial.indexOf(ESCONDIDO, i + ESCONDIDO.length)
        }
        withStyle(SpanStyle(color = RoxoHero)) { append('▍') }
    }
}

private const val ESCONDIDO = "R$ …"

/** [aoTocar] = a resposta tem de onde vieram os números. */
@Composable
internal fun Balao(m: Mensagem, parcial: String = "", aoTocar: (() -> Unit)? = null) {
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = if (m.deUsuario) Alignment.CenterEnd else Alignment.CenterStart) {
        val forma = if (m.deUsuario) RoundedCornerShape(18.dp, 18.dp, 6.dp, 18.dp) else RoundedCornerShape(18.dp, 18.dp, 18.dp, 6.dp)
        Surface(
            shape = forma,
            color = if (m.deUsuario) RoxoHero else MaterialTheme.colorScheme.surface,
            border = if (m.deUsuario) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.widthIn(max = 300.dp)
                .then(if (aoTocar == null) Modifier else Modifier.clip(forma).clickable(onClickLabel = "De onde veio", onClick = aoTocar))
        ) {
            Text(
                if (m.deUsuario) AnnotatedString(m.texto) else comParcial(protegido(m.texto), protegido(parcial)),
                style = MaterialTheme.typography.bodyMedium,
                color = if (m.deUsuario) CorSobreRoxo else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
            )
        }
    }
}

/** "pensando…" no lugar da resposta, até a primeira frase chegar (ou a resposta do sistema atual). */
@Composable
internal fun BalaoPensando() {
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
        Surface(
            shape = RoundedCornerShape(18.dp, 18.dp, 18.dp, 6.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.widthIn(max = 300.dp)
        ) {
            Text(
                "pensando…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
            )
        }
    }
}
