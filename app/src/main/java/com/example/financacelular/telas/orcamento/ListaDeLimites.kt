package com.example.financacelular.telas.orcamento

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.financacelular.design.componentes.AnelDeProgresso
import com.example.financacelular.design.componentes.BarraDoHero
import com.example.financacelular.design.componentes.CartaoHeroDePagina
import com.example.financacelular.design.componentes.CartaoUnicoDeLinhas
import com.example.financacelular.design.componentes.DivisorDeLinha
import com.example.financacelular.design.componentes.LinhaDePagina
import com.example.financacelular.design.componentes.ValorDoHero
import com.example.financacelular.design.componentes.iconeParaCategoria
import com.example.financacelular.design.tema.CorHeroAlerta
import com.example.financacelular.design.tema.Coral
import com.example.financacelular.design.tema.Tamanho
import com.example.financacelular.design.tema.VerdeOrcamento
import com.example.financacelular.design.tema.cores
import com.example.financacelular.dominio.formato.LocalePtBr
import java.text.NumberFormat

/** Gasto do mês contra a soma dos limites. */
@Composable
internal fun CartaoDoGastoNoMes(itens: List<ItemOrcamento>, formatoMoeda: NumberFormat) {
    val resumo = remember(itens) { resumoDoOrcamento(itens) }
    CartaoHeroDePagina(
        cor = if (resumo.ultrapassou) CorHeroAlerta else VerdeOrcamento
    ) {
        Text(
            "Gasto no mês",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(4.dp))
        ValorDoHero(formatoMoeda.format(resumo.gasto))
        Spacer(modifier = Modifier.height(if (resumo.temLimite) 14.dp else 10.dp))
        if (resumo.temLimite) {
            BarraDoHero(resumo.progresso, if (resumo.ultrapassou) Coral else VerdeOrcamento)
            Spacer(modifier = Modifier.height(10.dp))
            val destaque = SpanStyle(fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            Text(
                buildAnnotatedString {
                    if (resumo.ultrapassou) {
                        append("Excedido em ")
                        withStyle(destaque) { append(formatoMoeda.format(resumo.gasto - resumo.limite)) }
                        append(" do limite de ${formatoMoeda.format(resumo.limite)}")
                    } else {
                        append("Disponível ")
                        withStyle(destaque) { append(formatoMoeda.format(resumo.limite - resumo.gasto)) }
                        append(" de ${formatoMoeda.format(resumo.limite)}")
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Text(
                "Nenhum limite definido",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
internal fun SemCategoriasDeDespesa() {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier.padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "Nenhuma categoria de despesa encontrada.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
internal fun ListaDeLimites(itens: List<ItemOrcamento>, formatoMoeda: NumberFormat, aoAbrir: (ItemOrcamento) -> Unit) {
    // Limite sem centavos quando é inteiro ("R$ 1.000"), para a linha da categoria não ficar longa
    val formatoLimiteInteiro = remember {
        NumberFormat.getCurrencyInstance(LocalePtBr).apply {
            minimumFractionDigits = 0
            maximumFractionDigits = 0
        }
    }
    fun formatoLimite(limite: Double): String =
        if (limite % 1.0 == 0.0) formatoLimiteInteiro.format(limite) else formatoMoeda.format(limite)

    CartaoUnicoDeLinhas {
        itens.forEachIndexed { indice, item ->
            if (indice > 0) DivisorDeLinha()
            val corAnel = if (item.ultrapassou) Coral else VerdeOrcamento
            LinhaDePagina(
                inicio = {
                    // O anel em volta do ícone mostra quanto do limite já foi usado
                    AnelDeProgresso(if (item.ultrapassou) 1f else item.progresso, corAnel) {
                        Icon(
                            imageVector = iconeParaCategoria(item.categoria.nome, item.categoria.icone),
                            contentDescription = null,
                            tint = if (item.temLimite) corAnel else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(Tamanho.icone)
                        )
                    }
                },
                titulo = item.categoria.nome,
                valor = formatoMoeda.format(item.gasto),
                valorSecundario = if (item.temLimite) formatoLimite(item.valorDoLimite) else null,
                subtitulo = when {
                    !item.temLimite -> "Sem limite · toque para definir"
                    item.ultrapassou -> "Excedido em ${formatoMoeda.format(item.gasto - item.valorDoLimite)}"
                    item.limiteHerdado -> "Disponível ${formatoMoeda.format(item.valorDoLimite - item.gasto)} · padrão do mês anterior"
                    else -> "${item.percentualUsado}% · disponível ${formatoMoeda.format(item.valorDoLimite - item.gasto)}"
                },
                corSubtitulo = if (item.ultrapassou) MaterialTheme.cores.textoGasto else Color.Unspecified,
                onClick = { aoAbrir(item) }
            )
        }
    }
}
