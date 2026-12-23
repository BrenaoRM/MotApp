package com.example.financacelular.telas.assistente

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.example.financacelular.design.tema.RoxoHero

/** Campo de texto da conversa com o botão de enviar, que vira "Parar" enquanto a resposta não termina. */
@Composable
internal fun CampoDaMensagem(
    texto: String,
    aoMudar: (String) -> Unit,
    pensando: Boolean,
    podeEnviar: Boolean,
    aoEnviar: () -> Unit,
    aoParar: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.weight(1f).heightIn(min = 52.dp)
        ) {
            BasicTextField(
                value = texto,
                onValueChange = aoMudar,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(RoxoHero),
                maxLines = 4,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { aoEnviar() }),
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Mensagem" },
                decorationBox = { campo ->
                    Box(contentAlignment = Alignment.CenterStart, modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                        if (texto.isEmpty()) {
                            Text(
                                "Mensagem",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        campo()
                    }
                }
            )
        }
        Spacer(Modifier.width(8.dp))
        if (pensando) {
            IconButton(
                onClick = aoParar,
                modifier = Modifier.size(52.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(16.dp))
            ) {
                Icon(
                    Icons.Outlined.Stop, contentDescription = "Parar", tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp)
                )
            }
        } else {
            IconButton(
                onClick = { aoEnviar() },
                enabled = podeEnviar,
                modifier = Modifier
                    .size(52.dp)
                    .background(if (podeEnviar) RoxoHero else RoxoHero.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
            ) {
                Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = "Enviar", tint = CorSobreRoxo, modifier = Modifier.size(20.dp))
            }
        }
    }
}
