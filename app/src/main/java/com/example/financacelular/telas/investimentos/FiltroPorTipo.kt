package com.example.financacelular.telas.investimentos

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.financacelular.design.componentes.CabecalhoDeFolha
import com.example.financacelular.design.componentes.FolhaApp
import com.example.financacelular.design.tema.AmareloInvestimento
import com.example.financacelular.design.tema.Espaco
import com.example.financacelular.design.tema.Tamanho

/** Botão de filtro ao lado do título da lista: bloco de 40dp (toque de 48dp), âmbar quando há filtro. */
@Composable
internal fun BotaoFiltroTipo(ativo: Boolean, onClick: () -> Unit) {
    val forma = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(40.dp)
            .clip(forma)
            .background(
                if (ativo) AmareloInvestimento.copy(alpha = 0.16f)
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
            )
            .then(if (ativo) Modifier.border(1.dp, AmareloInvestimento.copy(alpha = 0.5f), forma) else Modifier)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            Icons.Outlined.FilterList,
            contentDescription = if (ativo) "Filtrar por tipo, filtro ativo" else "Filtrar por tipo",
            tint = if (ativo) AmareloInvestimento else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(Tamanho.icone)
        )
    }
}

/** Chip do filtro ativo: tipo, subtotal e X; tocar remove o filtro. */
@Composable
internal fun ChipFiltroAtivo(categoria: String, subtotal: String, onRemover: () -> Unit) {
    val forma = RoundedCornerShape(50)
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .height(32.dp)
            .clip(forma)
            .background(AmareloInvestimento.copy(alpha = 0.16f))
            .border(1.dp, AmareloInvestimento.copy(alpha = 0.5f), forma)
            .clickable(role = Role.Button, onClickLabel = "Remover filtro", onClick = onRemover)
            .padding(start = 12.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            categoria,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 160.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            "· $subtotal",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Spacer(modifier = Modifier.width(4.dp))
        Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(Tamanho.iconePequeno))
    }
}

@Composable
internal fun FolhaFiltroPorTipo(
    quantidadeDeAtivos: Int,
    patrimonioTotal: Double,
    totaisPorTipo: List<Pair<String, Double>>,
    faixas: List<FaixaDaComposicao>,
    corOutros: Color,
    filtro: String,
    aoFiltrar: (String) -> Unit,
    aoFechar: () -> Unit
) {
    val corPorCategoria = remember(faixas) {
        faixas.flatMap { faixa -> faixa.tipo.categorias.map { it to faixa.cor } }.toMap()
    }
    FolhaApp(onDismiss = aoFechar) {
        CabecalhoDeFolha(titulo = "Filtrar por tipo", aoFechar = aoFechar)
        Spacer(modifier = Modifier.height(Espaco.md))
        OpcaoFiltro(
            rotulo = "Todos os tipos",
            detalhe = if (quantidadeDeAtivos == 1) "1 ativo" else "$quantidadeDeAtivos ativos",
            cor = MaterialTheme.colorScheme.onSurface,
            selecionado = filtro == TODOS_OS_TIPOS,
            onClick = { aoFiltrar(TODOS_OS_TIPOS) }
        )
        totaisPorTipo.forEach { (categoria, total) ->
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            OpcaoFiltro(
                rotulo = categoria,
                detalhe = "${percentualInteiro(total, patrimonioTotal)}%",
                cor = corPorCategoria[categoria] ?: corOutros,
                selecionado = filtro.equals(categoria, ignoreCase = true),
                onClick = { aoFiltrar(categoria) }
            )
        }
        Spacer(modifier = Modifier.height(Espaco.lg))
    }
}

/** Opção do sheet de filtro: bolinha na cor do tipo, nome, detalhe e marca de selecionado. */
@Composable
private fun OpcaoFiltro(
    rotulo: String,
    detalhe: String,
    cor: Color,
    selecionado: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = Tamanho.controle)
            .selectable(selected = selecionado, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(10.dp).background(cor, CircleShape))
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            rotulo,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            detalhe,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(12.dp))
        Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
            if (selecionado) {
                Icon(Icons.Outlined.Check, contentDescription = "Selecionado", tint = AmareloInvestimento, modifier = Modifier.size(Tamanho.icone))
            }
        }
    }
}
