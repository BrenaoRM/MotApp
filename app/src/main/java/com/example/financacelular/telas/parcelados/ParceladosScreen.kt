package com.example.financacelular.telas.parcelados

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.financacelular.design.componentes.BarraDoHero
import com.example.financacelular.design.componentes.CartaoHeroDePagina
import com.example.financacelular.design.componentes.CartaoUnicoDeLinhas
import com.example.financacelular.design.componentes.ConfirmarAcaoConteudo
import com.example.financacelular.design.componentes.DivisorDeLinha
import com.example.financacelular.design.componentes.EstadoVazio
import com.example.financacelular.design.componentes.FolhaApp
import com.example.financacelular.design.componentes.LinhaDePagina
import com.example.financacelular.design.componentes.ListaDePagina
import com.example.financacelular.design.componentes.LocalMensagem
import com.example.financacelular.design.componentes.ValorDoHero
import com.example.financacelular.design.tema.Tamanho
import com.example.financacelular.design.tema.TealParcelados
import com.example.financacelular.design.tema.cores
import com.example.financacelular.dominio.formato.LocalePtBr
import com.example.financacelular.dominio.regras.CompraParceladaAgrupada
import com.example.financacelular.dominio.regras.resumoDasParceladas
import java.text.NumberFormat

@Composable
fun ParceladosScreen(
    viewModel: ParceladosViewModel = viewModel(factory = ParceladosViewModel.Fabrica),
    estadoLista: LazyListState
) {
    val mensagem = LocalMensagem.current
    val comprasCarregadas by viewModel.comprasAgrupadas.collectAsStateWithLifecycle()
    val comprasAgrupadas = comprasCarregadas.orEmpty()
    val formatoMoeda = remember { NumberFormat.getCurrencyInstance(LocalePtBr) }

    // O detalhe é buscado na lista atual (a chave é estável), assim ele acompanha o cancelamento de parcelas
    var compraDetalheChave by remember { mutableStateOf<String?>(null) }
    var confirmandoCancelamento by remember { mutableStateOf(false) }
    val compraDetalhe = compraDetalheChave?.let { chave -> comprasAgrupadas.find { it.chave == chave } }

    ListaDePagina(estadoLista) {
        item {
            CartaoDoRestanteAPagar(comprasAgrupadas, formatoMoeda)
            Spacer(modifier = Modifier.height(24.dp))

            Text("Compras parceladas", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
        }

        if (comprasCarregadas?.isEmpty() == true) {
            item(key = "vazio") {
                EstadoVazio(
                    icone = Icons.Outlined.ShoppingCart,
                    mensagem = "Nenhuma compra parcelada em andamento.",
                    modifier = Modifier.animateItem()
                )
            }
        } else if (comprasAgrupadas.isNotEmpty()) {
            item(key = "compras") {
                CartaoUnicoDeLinhas {
                    comprasAgrupadas.forEachIndexed { indice, compra ->
                        if (indice > 0) DivisorDeLinha()
                        val quitada = compra.quitada
                        val cor = corDaCompra(compra)
                        LinhaDePagina(
                            inicio = { AnelDaCompra(compra, cor) },
                            titulo = compra.descricaoBase,
                            valor = when {
                                quitada -> "Quitada"
                                compra.encerrada -> "Encerrada"
                                else -> formatoMoeda.format(compra.valorRestante)
                            },
                            corValor = if (quitada) MaterialTheme.cores.textoGanho else Color.Unspecified,
                            subtitulo = "${compra.totalParcelas}x de ${formatoMoeda.format(compra.valorParcela)}" +
                                (compra.cartaoNome?.let { " · $it" } ?: ""),
                            onClick = {
                                confirmandoCancelamento = false
                                compraDetalheChave = compra.chave
                            }
                        )
                    }
                }
            }
        }
    }

    // ---------------- SHEET: DETALHE DA COMPRA (a confirmação troca o conteúdo do mesmo sheet) ----------------
    compraDetalhe?.let { compra ->
        val fechar = { compraDetalheChave = null; confirmandoCancelamento = false }
        FolhaApp(onDismiss = fechar) {
            AnimatedContent(
                targetState = confirmandoCancelamento,
                transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) using SizeTransform() },
                label = "confirmarCancelamentoParcelas"
            ) { confirmando ->
                if (confirmando) {
                    ConfirmarAcaoConteudo(
                        titulo = "Cancelar parcelas?",
                        texto = "As ${compra.parcelasRestantes} parcelas restantes de \"${compra.descricaoBase}\" serão removidas. Essa ação não pode ser desfeita.",
                        textoConfirmar = "Cancelar parcelas",
                        onConfirmar = {
                            viewModel.cancelarParcelasRestantes(compra.chave, aoErro = { mensagem(it, erro = true) })
                            fechar()
                        },
                        onCancelar = { confirmandoCancelamento = false }
                    )
                } else {
                    DetalheDaCompra(
                        compra = compra,
                        formatoMoeda = formatoMoeda,
                        aoFechar = fechar,
                        aoCancelar = { confirmandoCancelamento = true }
                    )
                }
            }
        }
    }
}

@Composable
private fun CartaoDoRestanteAPagar(compras: List<CompraParceladaAgrupada>, formatoMoeda: NumberFormat) {
    val resumo = resumoDasParceladas(compras)
    CartaoHeroDePagina(TealParcelados) {
        Text(
            "Restante a pagar",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(4.dp))
        ValorDoHero(formatoMoeda.format(resumo.valorRestante))
        if (resumo.totalParcelas > 0) {
            Spacer(modifier = Modifier.height(14.dp))
            BarraDoHero(resumo.progresso, TealParcelados)
            Spacer(modifier = Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Outlined.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(Tamanho.iconePequeno)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)) {
                            append("${resumo.parcelasPagas} de ${resumo.totalParcelas}")
                        }
                        append(" parcelas pagas")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
