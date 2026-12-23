package com.example.financacelular.telas.inicio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.financacelular.design.componentes.OpcaoDeIcone
import com.example.financacelular.design.componentes.SeletorQuadradoIcones
import com.example.financacelular.design.componentes.iconeParaCategoria
import com.example.financacelular.design.tema.CoresCategoria
import com.example.financacelular.design.tema.CoresCategoriaGanhos
import com.example.financacelular.design.tema.Tamanho
import com.example.financacelular.design.tema.cores
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.regras.fracaoDaCategoria
import java.text.NumberFormat

/** Seção "Categorias": gastos ou ganhos do mês num cartão só, da maior para a menor. Tocar numa linha abre os lançamentos dela. */
@Composable
internal fun CategoriasDoMes(
    resumos: List<ResumoMovimentacao>,
    total: Double,
    mesVazio: Boolean,
    mesPorExtenso: String,
    tipo: TipoTransacao,
    formato: NumberFormat,
    aoMudarTipo: (TipoTransacao) -> Unit,
    aoAbrir: (ResumoMovimentacao) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = Tamanho.toque),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "Categorias",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f)
        )
        if (!mesVazio) {
            SeletorQuadradoIcones(
                opcoes = listOf(
                    OpcaoDeIcone(Icons.Outlined.ArrowDownward, "Gastos", MaterialTheme.cores.textoGasto),
                    OpcaoDeIcone(Icons.Outlined.ArrowUpward, "Ganhos", MaterialTheme.cores.textoGanho)
                ),
                indiceSelecionado = if (tipo == TipoTransacao.DESPESA) 0 else 1,
                aoSelecionar = { aoMudarTipo(if (it == 0) TipoTransacao.DESPESA else TipoTransacao.RECEITA) }
            )
        }
    }
    Spacer(modifier = Modifier.height(8.dp))

    // Um único cartão com todas as categorias do tipo escolhido
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        if (resumos.isEmpty()) {
            Text(
                when {
                    mesVazio -> "Nada lançado em $mesPorExtenso"
                    tipo == TipoTransacao.DESPESA -> "Sem gastos em $mesPorExtenso"
                    else -> "Sem ganhos em $mesPorExtenso"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 22.dp)
            )
        } else {
            val paleta = if (tipo == TipoTransacao.DESPESA) CoresCategoria else CoresCategoriaGanhos
            Column {
                resumos.forEachIndexed { indice, resumo ->
                    if (indice > 0) {
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 70.dp, end = 14.dp),
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                    LinhaCategoriaInicio(
                        nome = resumo.titulo,
                        iconeChave = resumo.icone,
                        valor = formato.format(resumo.total),
                        fracao = fracaoDaCategoria(resumo.total, total),
                        cor = paleta[indice % paleta.size],
                        onClick = { aoAbrir(resumo) }
                    )
                }
            }
        }
    }
}

/** Linha do cartão de categorias: ícone, nome, valor, percentual e barra fina (como na Análise). */
@Composable
private fun LinhaCategoriaInicio(
    nome: String,
    iconeChave: String?,
    valor: String,
    fracao: Float,
    cor: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .background(cor.copy(alpha = 0.14f), RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(iconeParaCategoria(nome, iconeChave), contentDescription = null, tint = cor, modifier = Modifier.size(Tamanho.icone))
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    nome,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    valor,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    "${(fracao * 100).toInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    modifier = Modifier.widthIn(min = 38.dp)
                )
            }
            Spacer(modifier = Modifier.height(7.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fracao.coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .background(cor)
                )
            }
        }
    }
}
