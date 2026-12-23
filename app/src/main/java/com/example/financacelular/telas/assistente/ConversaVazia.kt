package com.example.financacelular.telas.assistente

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.financacelular.design.tema.RoxoHero
import com.example.financacelular.ia.calculos.Perguntas
import com.example.financacelular.ia.llm.EstadoModelo

/** Conversa sem mensagens: o cumprimento, o convite da IA avançada quando ela falta e as perguntas em botões. */
@Composable
internal fun ColumnScope.ConversaVazia(
    nome: String,
    sugestoes: List<String>,
    iaNoChat: IaNoChat?,
    estadoIa: EstadoModelo,
    aoAbrirIa: () -> Unit,
    aoPerguntar: (String) -> Unit
) {
    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = RoxoHero, modifier = Modifier.size(34.dp))
            Spacer(Modifier.height(12.dp))
            // Enquanto não se sabe a situação da IA, só o ícone: o convite não pisca para quem já a tem
            if (iaNoChat?.convite?.semIa == true) {
                ConviteSemIa(iaNoChat, estadoIa, aoAbrirIa)
            } else if (iaNoChat != null) {
                Text(
                    if (nome.isEmpty()) "Oi" else "Oi, $nome",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    // Sem suporte à IA avançada, só os atalhos e as perguntas dos botões têm resposta
                    if (iaNoChat.suportada) "Pergunte o que quiser." else "Anote um gasto ou escolha uma pergunta.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
    if (iaNoChat?.convite == ConviteDaIa.NOVA_VERSAO) {
        AvisoDeNovaVersao(aoAbrirIa)
        Spacer(Modifier.height(8.dp))
    }
    // Com a IA em uso, as sugestões dos dados; sem suporte, só o que o app responde sozinho; no convite, nenhuma
    when {
        iaNoChat == null || iaNoChat.convite?.semIa == true -> Unit
        !iaNoChat.suportada -> PerguntasEmBotoes(Perguntas.SUGESTOES_INICIAIS, aoPerguntar)
        else -> PerguntasEmBotoes(sugestoes, aoPerguntar)
    }
}
