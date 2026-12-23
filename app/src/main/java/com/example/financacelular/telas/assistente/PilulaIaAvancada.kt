package com.example.financacelular.telas.assistente

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.financacelular.design.tema.RoxoHero
import com.example.financacelular.design.tema.cores
import com.example.financacelular.ia.llm.EstadoModelo
import com.example.financacelular.ia.llm.GerenciadorDeModelo

/** A IA avançada só aparece em aparelho arm64 com RAM para algum modo do catálogo (catálogo vazio = sem suporte). */
internal fun iaAvancadaSuportada(context: Context): Boolean = GerenciadorDeModelo.modosSuportados(context).isNotEmpty()

internal const val TEXTO_SEM_CONEXAO = "Sem conexão · retoma sozinho"

/** Estado em uma linha, para a linha de Configurações. */
internal fun textoDoEstadoIa(estado: EstadoModelo): String = when (estado) {
    EstadoModelo.Desativado -> "Desligada"
    is EstadoModelo.Baixando -> if (estado.semConexao) TEXTO_SEM_CONEXAO else "Baixando… ${(estado.progresso * 100).toInt()}%"
    is EstadoModelo.Pronto -> "Pronta"
    is EstadoModelo.Antigo -> "Atualização necessária"
    is EstadoModelo.Falhou -> "Falhou · toque para tentar de novo"
}

/** Pílula "IA avançada" no topo do chat: abre a folha; mostra o progresso do download e o estado. */
@Composable
internal fun PilulaIaAvancada(estado: EstadoModelo, onClick: () -> Unit) {
    val pronta = estado is EstadoModelo.Pronto
    val falhou = estado is EstadoModelo.Falhou || estado is EstadoModelo.Antigo
    val texto = if (estado is EstadoModelo.Baixando) (if (estado.semConexao) TEXTO_SEM_CONEXAO else "Baixando ${(estado.progresso * 100).toInt()}%") else "IA avançada"
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(50))
            .clickable(role = Role.Button, onClickLabel = "Abrir IA avançada", onClick = onClick)
            .semantics { contentDescription = "IA avançada, " + textoDoEstadoIa(estado) },
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(50),
            color = if (pronta) RoxoHero.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, if (pronta) RoxoHero.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outline),
            modifier = Modifier.height(32.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 12.dp)
            ) {
                Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = RoxoHero, modifier = Modifier.size(14.dp))
                Text(texto, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                if (pronta || falhou) {
                    Box(
                        Modifier.size(6.dp).background(if (falhou) MaterialTheme.cores.textoGasto else MaterialTheme.cores.textoGanho, CircleShape)
                    )
                }
            }
        }
    }
}
