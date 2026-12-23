package com.example.financacelular.telas.lancamento

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** "Repetir todo mês": vale para ganho, débito e crédito. */
@Composable
internal fun SecaoDeRecorrencia(
    viewModel: NovaTransacaoViewModel,
    ehGasto: Boolean,
    ehCredito: Boolean,
    cartaoNome: String?
) {
    val diaDoMes = viewModel.data.dayOfMonth
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        LinhaSwitch(
            icone = Icons.Outlined.Repeat,
            titulo = "Repetir todo mês",
            subtitulo = when {
                !ehGasto -> "Ex.: salário"
                ehCredito -> "Assinatura no cartão"
                else -> "Débito automático"
            },
            marcado = viewModel.ehRecorrente,
            aoMudar = viewModel::onRecorrenteChange
        )
        AnimatedVisibility(visible = viewModel.ehRecorrente) {
            Text(
                text = when {
                    !ehGasto -> "Todo dia $diaDoMes, entra no saldo."
                    ehCredito && cartaoNome != null -> "Todo dia $diaDoMes, entra na fatura do $cartaoNome."
                    ehCredito -> "Todo dia $diaDoMes, entra na fatura do cartão."
                    else -> "Todo dia $diaDoMes, sai do saldo."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
    }
}
