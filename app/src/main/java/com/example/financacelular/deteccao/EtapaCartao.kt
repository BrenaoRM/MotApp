package com.example.financacelular.deteccao

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.financacelular.design.componentes.BlocoDeEscolha
import com.example.financacelular.design.componentes.BotaoPrincipal
import com.example.financacelular.design.tema.RoxoHero
import com.example.financacelular.design.tema.Tamanho

/** Escolha do cartão do crédito: blocos de 2 por linha, como a forma de pagamento da Nova Transação. */
@Composable
internal fun EtapaCartao(
    cartoes: List<Pair<Long, String>>,
    selecionado: Long?,
    aoEscolher: (Long) -> Unit,
    aoConfirmar: () -> Unit
) {
    Text("Qual cartão?", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 220.dp)
            .verticalScroll(rememberScrollState())
    ) {
        cartoes.chunked(2).forEach { linha ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                linha.forEach { (id, nome) ->
                    val escolhido = id == selecionado
                    BlocoDeEscolha(
                        selecionado = escolhido,
                        onClick = { aoEscolher(id) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Outlined.CreditCard,
                                contentDescription = null,
                                tint = if (escolhido) RoxoHero else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(Tamanho.icone)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                nome,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (escolhido) FontWeight.Bold else FontWeight.Medium,
                                color = if (escolhido) RoxoHero else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                repeat(2 - linha.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
    val nomeEscolhido = cartoes.firstOrNull { it.first == selecionado }?.second
    BotaoPrincipal(
        texto = if (nomeEscolhido != null) "Confirmar $nomeEscolhido" else "Escolha um cartão",
        onClick = aoConfirmar,
        modifier = Modifier.fillMaxWidth(),
        cor = RoxoHero,
        enabled = nomeEscolhido != null
    )
}
