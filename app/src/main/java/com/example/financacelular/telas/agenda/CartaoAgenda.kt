package com.example.financacelular.telas.agenda

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.financacelular.design.tema.RoxoHero
import com.example.financacelular.design.tema.Tamanho
import com.example.financacelular.design.tema.Verde
import com.example.financacelular.dominio.modelo.EventoGoogleAgenda
import java.time.format.DateTimeFormatter

/** Cartão da aba Agenda no estilo do Google Agenda: usado por afazeres e eventos. */
@Composable
internal fun CartaoAgenda(
    titulo: String,
    horario: String,
    descricao: String?,
    onClick: () -> Unit,
    concluido: Boolean = false,
    onClickIcone: (() -> Unit)? = null
) {
    val formaCartao = RoundedCornerShape(20.dp)
    val corIcone = if (concluido) Verde else RoxoHero

    Card(
        shape = formaCartao,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(formaCartao)
            .clickable(role = Role.Button, onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(Tamanho.toque)
                    .clip(CircleShape)
                    .background(corIcone.copy(alpha = 0.15f))
                    .then(if (onClickIcone != null) Modifier.clickable(role = Role.Button, onClick = onClickIcone) else Modifier),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (concluido) Icons.Outlined.Check else Icons.Outlined.Event,
                    contentDescription = if (onClickIcone != null) {
                        if (concluido) "Marcar como pendente" else "Concluir"
                    } else null,
                    tint = corIcone,
                    modifier = Modifier.size(Tamanho.icone)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = titulo,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    textDecoration = if (concluido) TextDecoration.LineThrough else TextDecoration.None,
                    color = if (concluido) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = horario,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (descricao != null) {
                    Text(
                        text = descricao,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/** "Dia inteiro" ou o intervalo de horário (HH:mm – HH:mm) de um evento do Google Agenda. */
internal fun textoHorarioEvento(evento: EventoGoogleAgenda): String {
    if (evento.diaInteiro) return "Dia inteiro"
    val formato = DateTimeFormatter.ofPattern("HH:mm")
    val inicio = horaDeMillis(evento.horaInicioMillis).format(formato)
    return if (evento.horaFimMillis > evento.horaInicioMillis) {
        inicio + " – " + horaDeMillis(evento.horaFimMillis).format(formato)
    } else {
        inicio
    }
}
