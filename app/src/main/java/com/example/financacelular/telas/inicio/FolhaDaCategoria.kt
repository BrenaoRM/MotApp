package com.example.financacelular.telas.inicio

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.financacelular.design.componentes.CabecalhoDeFolha
import com.example.financacelular.design.componentes.FolhaApp
import com.example.financacelular.design.componentes.ValorDoHero
import com.example.financacelular.design.tema.Espaco
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.regras.percentualDaCategoria
import java.text.NumberFormat

private fun formatarDataIso(texto: String): String {
    val partes = texto.take(10).split("-")
    return if (partes.size == 3) "${partes[2]}/${partes[1]}/${partes[0]}" else texto
}

/** Lançamentos de uma categoria do mês; [totalDoTipo] é a soma de todos os gastos (ou ganhos) do mês. */
@Composable
internal fun FolhaDaCategoria(
    resumo: ResumoMovimentacao,
    totalDoTipo: Double,
    formato: NumberFormat,
    aoFechar: () -> Unit
) {
    FolhaApp(onDismiss = aoFechar) {
        CabecalhoDeFolha(
            titulo = resumo.titulo,
            aoFechar = aoFechar,
            subtitulo = if (resumo.transacoes.size == 1) "1 lançamento" else "${resumo.transacoes.size} lançamentos"
        )
        Spacer(modifier = Modifier.height(Espaco.lg))

        ValorDoHero(formato.format(resumo.total))
        if (totalDoTipo > 0.0) {
            Text(
                "${percentualDaCategoria(resumo.total, totalDoTipo)}% " +
                    if (resumo.tipo == TipoTransacao.DESPESA) "dos gastos" else "dos ganhos",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.height(Espaco.md))

        if (resumo.transacoes.isEmpty()) {
            Text(
                text = "Nenhum lançamento encontrado.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(Espaco.xxl)
            )
        } else {
            Column {
                resumo.transacoes.forEachIndexed { indice, transacao ->
                    if (indice > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                transacao.descricao ?: resumo.titulo,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                formatarDataIso(transacao.data.toString()),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(Espaco.md))
                        Text(
                            formato.format(transacao.valor),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(Espaco.lg))
    }
}
