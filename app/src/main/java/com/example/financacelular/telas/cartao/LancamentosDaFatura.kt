package com.example.financacelular.telas.cartao

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.financacelular.design.componentes.iconeParaCategoria
import com.example.financacelular.design.tema.Tamanho
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.Transacao
import java.text.NumberFormat

/** Título da lista com a quantidade de lançamentos da fatura. */
@Composable
internal fun TituloDosLancamentos(quantidade: Int) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = Tamanho.toque),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "Lançamentos",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = if (quantidade == 1) "1 item" else "$quantidade itens",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    Spacer(modifier = Modifier.height(8.dp))
}

/** Um único cartão com todos os lançamentos, agrupados por dia (como as Categorias da Início). */
@Composable
internal fun LancamentosDaFatura(lancamentos: List<Transacao>, categoriaPorId: Map<Long, Categoria>, formatoMoeda: NumberFormat) {
    val dias = remember(lancamentos) { lancamentosPorDia(lancamentos) }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            dias.forEachIndexed { indiceDia, dia ->
                DiaDaFatura(
                    titulo = tituloDoDia(dia.dia),
                    total = formatoMoeda.format(dia.total),
                    primeiro = indiceDia == 0
                )
                dia.lancamentos.forEachIndexed { indice, transacao ->
                    if (indice > 0) {
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 70.dp, end = 14.dp),
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                    val categoria = categoriaPorId[transacao.categoriaId]
                    LinhaLancamento(
                        icone = iconeParaCategoria(categoria?.nome.orEmpty(), categoria?.icone),
                        titulo = transacao.descricao ?: "Compra no cartão",
                        categoria = categoria?.nome,
                        valor = formatoMoeda.format(transacao.valor)
                    )
                }
            }
        }
    }
}

/** Cabeçalho de um dia dentro do cartão de lançamentos: o dia à esquerda e o total do dia à direita. */
@Composable
private fun DiaDaFatura(titulo: String, total: String, primeiro: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 14.dp, top = if (primeiro) 12.dp else 16.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            titulo,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            total,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** Linha de lançamento: ícone solto e cinza (sem quadrado), nome, categoria e valor em cor neutra. */
@Composable
private fun LinhaLancamento(icone: ImageVector, titulo: String, categoria: String?, valor: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.width(44.dp), contentAlignment = Alignment.Center) {
            Icon(icone, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(Tamanho.icone))
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                titulo,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (categoria != null) {
                Text(
                    categoria,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            valor,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}
