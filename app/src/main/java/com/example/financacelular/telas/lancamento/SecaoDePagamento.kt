package com.example.financacelular.telas.lancamento

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.financacelular.design.componentes.BlocoDeEscolha
import com.example.financacelular.design.componentes.CampoApp
import com.example.financacelular.design.tema.RoxoHero
import com.example.financacelular.design.tema.Tamanho
import com.example.financacelular.dominio.modelo.CartaoEntity
import com.example.financacelular.dominio.modelo.FormaPagamento

/** Débito ou crédito; no crédito, o cartão e o parcelamento. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SecaoDePagamento(viewModel: NovaTransacaoViewModel, cartoes: List<CartaoEntity>, ehCredito: Boolean) {
    SecaoCard {
        Text("Forma de pagamento", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Row(
            modifier = Modifier.fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OpcaoComIcone(
                texto = "Débito",
                icone = Icons.Outlined.AccountBalance,
                selecionado = viewModel.formaPagamento == FormaPagamento.DEBITO,
                aoClicar = { viewModel.onFormaPagamentoChange(FormaPagamento.DEBITO) },
                modifier = Modifier.weight(1f)
            )
            OpcaoComIcone(
                texto = "Crédito",
                icone = Icons.Outlined.CreditCard,
                selecionado = viewModel.formaPagamento == FormaPagamento.CARTAO_CREDITO,
                aoClicar = { viewModel.onFormaPagamentoChange(FormaPagamento.CARTAO_CREDITO) },
                modifier = Modifier.weight(1f)
            )
        }

        AnimatedVisibility(visible = ehCredito) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (cartoes.isEmpty()) {
                    Text(
                        "Nenhum cartão cadastrado. Cadastre um em Cartões para lançar no crédito.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        "Cartão",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth().selectableGroup(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        cartoes.forEach { cartao ->
                            OpcaoComIcone(
                                texto = cartao.nome,
                                icone = null,
                                selecionado = viewModel.cartaoIdSelecionado == cartao.id,
                                aoClicar = { viewModel.onCartaoSelecionado(cartao.id) }
                            )
                        }
                    }
                }
                LinhaSwitch(
                    icone = Icons.Outlined.CreditCard,
                    titulo = "Compra parcelada",
                    subtitulo = "Dividir em várias vezes",
                    marcado = viewModel.ehParcelado,
                    aoMudar = viewModel::onParceladoChange
                )
                AnimatedVisibility(visible = viewModel.ehParcelado) {
                    CampoApp(
                        valor = viewModel.numeroParcelas,
                        aoMudar = viewModel::onNumeroParcelasChange,
                        rotulo = "Número de parcelas (2 a 60)",
                        isError = viewModel.parcelasInvalidas,
                        textoApoio = if (viewModel.parcelasInvalidas) "Use entre 2 e 60 parcelas" else null,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Done
                        )
                    )
                }
            }
        }
    }
}

/** Linha de escolha com ícone e texto lado a lado (forma de pagamento, cartão). */
@Composable
private fun OpcaoComIcone(
    texto: String,
    icone: ImageVector?,
    selecionado: Boolean,
    aoClicar: () -> Unit,
    modifier: Modifier = Modifier
) {
    BlocoDeEscolha(selecionado = selecionado, onClick = aoClicar, modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icone != null) {
                Icon(
                    imageVector = icone,
                    contentDescription = null,
                    tint = if (selecionado) RoxoHero else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(Tamanho.icone)
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = texto,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selecionado) FontWeight.Bold else FontWeight.Medium,
                color = if (selecionado) RoxoHero else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
