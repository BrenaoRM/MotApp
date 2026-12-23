package com.example.financacelular.telas.investimentos

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.example.financacelular.design.componentes.BotaoPrincipal
import com.example.financacelular.design.componentes.BotaoSecundario
import com.example.financacelular.design.componentes.CabecalhoDeFolha
import com.example.financacelular.design.componentes.ConfirmarAcaoConteudo
import com.example.financacelular.design.componentes.FolhaApp
import com.example.financacelular.design.componentes.ValorDoHero
import com.example.financacelular.design.tema.AmareloInvestimento
import com.example.financacelular.design.tema.Espaco
import com.example.financacelular.design.tema.Tamanho
import com.example.financacelular.dominio.formato.FORMATO_DATA
import com.example.financacelular.dominio.modelo.InvestimentoEntity
import java.text.NumberFormat

/** Saldo e aportes de um ativo; a confirmação de excluir um aporte troca o conteúdo da folha. */
@Composable
internal fun FolhaDoAtivo(
    ativo: InvestimentoAgrupado,
    aporteParaExcluir: InvestimentoEntity?,
    formatoMoeda: NumberFormat,
    aoPedirExclusao: (Long?) -> Unit,
    aoExcluir: (InvestimentoEntity) -> Unit,
    aoAportar: () -> Unit,
    aoResgatar: () -> Unit,
    aoFechar: () -> Unit
) {
    FolhaApp(onDismiss = aoFechar) {
        AnimatedContent(
            targetState = aporteParaExcluir,
            transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) using SizeTransform() },
            label = "confirmarExclusaoAporte"
        ) { pendente ->
            if (pendente != null) {
                ConfirmarAcaoConteudo(
                    titulo = "Excluir aporte?",
                    texto = "Esta ação não pode ser desfeita e o valor será removido do patrimônio.",
                    textoConfirmar = "Excluir",
                    onConfirmar = { aoExcluir(pendente) },
                    onCancelar = { aoPedirExclusao(null) },
                    resumo = { ResumoDoAporte(ativo.nome, pendente, formatoMoeda) }
                )
            } else {
                Column {
                    CabecalhoDeFolha(
                        titulo = ativo.nome,
                        aoFechar = aoFechar,
                        subtitulo = "${ativo.categoria} · " + if (ativo.aportes.size == 1) "1 aporte" else "${ativo.aportes.size} aportes"
                    )
                    Spacer(modifier = Modifier.height(Espaco.lg))
                    ValorDoHero(formatoMoeda.format(ativo.valorTotal))
                    Text(
                        "${(ativo.percentualDoTotal * 100).toInt()}% da carteira",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(Espaco.lg))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(Espaco.md)
                    ) {
                        BotaoPrincipal(
                            texto = "Aporte",
                            onClick = aoAportar,
                            modifier = Modifier.weight(1f),
                            cor = AmareloInvestimento,
                            corConteudo = Color.White,
                        )
                        BotaoSecundario(
                            texto = "Resgatar",
                            onClick = aoResgatar,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Spacer(modifier = Modifier.height(Espaco.md))

                    Column {
                        ativo.aportes.forEachIndexed { indice, aporte ->
                            if (indice > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                            LinhaDoAporte(aporte, formatoMoeda, aoExcluir = { aoPedirExclusao(aporte.id) })
                        }
                    }
                    Spacer(modifier = Modifier.height(Espaco.md))
                }
            }
        }
    }
}

@Composable
private fun ResumoDoAporte(nomeDoAtivo: String, aporte: InvestimentoEntity, formatoMoeda: NumberFormat) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                nomeDoAtivo,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                "Aporte de ${aporte.data.format(FORMATO_DATA)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            formatoMoeda.format(aporte.valorInvestido),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.ExtraBold,
            color = AmareloInvestimento
        )
    }
}

@Composable
private fun LinhaDoAporte(aporte: InvestimentoEntity, formatoMoeda: NumberFormat, aoExcluir: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            aporte.data.format(FORMATO_DATA),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Text(
            formatoMoeda.format(aporte.valorInvestido),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold
        )
        IconButton(
            onClick = aoExcluir,
            modifier = Modifier.size(Tamanho.toque)
        ) {
            Icon(
                Icons.Outlined.DeleteOutline,
                contentDescription = "Excluir aporte",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(Tamanho.icone)
            )
        }
    }
}
