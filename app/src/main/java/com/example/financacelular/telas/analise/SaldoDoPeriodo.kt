package com.example.financacelular.telas.analise

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.financacelular.design.componentes.CartaoHeroDePagina
import com.example.financacelular.design.componentes.ValorDoHero
import com.example.financacelular.design.tema.CorHeroAlerta
import com.example.financacelular.design.tema.Coral
import com.example.financacelular.design.tema.CoresCategoria
import com.example.financacelular.design.tema.RoxoHero
import com.example.financacelular.design.tema.Tamanho
import com.example.financacelular.design.tema.Verde
import com.example.financacelular.dominio.formato.arredondadoACentavos
import com.example.financacelular.dominio.regras.Periodo
import com.example.financacelular.dominio.regras.percentualDaCategoria
import com.example.financacelular.dominio.regras.rotulo
import com.example.financacelular.telas.comum.ValoresVisiveis
import com.example.financacelular.telas.graficos.ColunaFluxo
import java.text.NumberFormat

/** "R$ 141,02" com o "R$" pequeno e os centavos menores e esmaecidos (como nas colunas da Home). */
@Composable
private fun moedaCompacta(texto: String): AnnotatedString {
    val corTexto = MaterialTheme.colorScheme.onSurface
    val numero = texto.replace("R$", "").trim()
    val posVirgula = numero.lastIndexOf(',')
    return buildAnnotatedString {
        withStyle(SpanStyle(fontSize = 11.sp, color = corTexto.copy(alpha = 0.6f))) { append("R$ ") }
        if (posVirgula > 0) {
            append(numero.substring(0, posVirgula))
            withStyle(SpanStyle(fontSize = 12.sp, color = corTexto.copy(alpha = 0.55f))) { append(numero.substring(posVirgula)) }
        } else {
            append(numero)
        }
    }
}

/** Cartão principal da Análise (mesmo desenho do saldo do Início): saldo, entradas e saídas, média por dia e maior gasto. */
@Composable
internal fun SaldoDoPeriodo(
    totalReceitas: Double,
    totalDespesas: Double,
    serie: AnaliseViewModel.SerieDoPeriodo,
    despesasPorCategoria: List<ItemGastoCategoria>,
    periodo: Periodo,
    formato: NumberFormat
) {
    val valoresVisiveis = ValoresVisiveis.visivel
    val saldo = (totalReceitas - totalDespesas).arredondadoACentavos()
    val saldoPositivo = saldo >= 0
    val nomePeriodo = periodo.rotulo()

    CartaoHeroDePagina(
        cor = if (saldoPositivo) RoxoHero else CorHeroAlerta
    ) {
        Text(
            if (periodo.ehMesUnico) "Saldo do mês" else "Saldo do período",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            ValorDoHero(formato.format(saldo), Modifier.weight(1f, fill = false))
            IconButton(onClick = { ValoresVisiveis.alternar() }, modifier = Modifier.size(Tamanho.toque)) {
                Icon(
                    if (valoresVisiveis) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                    contentDescription = if (valoresVisiveis) "Ocultar valores" else "Mostrar valores",
                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                    modifier = Modifier.size(Tamanho.icone)
                )
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            ColunaFluxo(
                icone = Icons.Outlined.ArrowUpward,
                corMarca = Verde,
                valorFormatado = formato.format(totalReceitas),
                pontos = serie.entradas,
                visivel = valoresVisiveis,
                descricao = "Entradas em $nomePeriodo: ${formato.format(totalReceitas)}",
                modifier = Modifier.weight(1f).padding(end = 14.dp)
            )
            Box(
                Modifier
                    .width(1.dp)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.outline)
            )
            ColunaFluxo(
                icone = Icons.Outlined.ArrowDownward,
                corMarca = Coral,
                valorFormatado = formato.format(totalDespesas),
                pontos = serie.saidas,
                visivel = valoresVisiveis,
                descricao = "Saídas em $nomePeriodo: ${formato.format(totalDespesas)}",
                modifier = Modifier.weight(1f).padding(start = 14.dp)
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        Spacer(modifier = Modifier.height(12.dp))
        MediaEMaiorGasto(totalDespesas, despesasPorCategoria, periodo, formato)
    }
}

/** Rodapé do cartão principal: média por dia e a categoria que mais gastou. */
@Composable
private fun MediaEMaiorGasto(
    totalDespesas: Double,
    despesasPorCategoria: List<ItemGastoCategoria>,
    periodo: Periodo,
    formato: NumberFormat
) {
    val mediaDiaria = mediaPorDia(totalDespesas, periodo)
    val maiorCategoriaDespesa = despesasPorCategoria.maxByOrNull { it.total }
    Row(modifier = Modifier.fillMaxWidth()) {
        RodapeDoHero("Média por dia", Modifier.weight(1f)) {
            Text(
                moedaCompacta(formato.format(mediaDiaria)),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
        RodapeDoHero("Maior gasto", Modifier.weight(1f)) {
            if (maiorCategoriaDespesa == null || totalDespesas <= 0.0) {
                Text("Nenhum", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).background(CoresCategoria[0], CircleShape))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        maiorCategoriaDespesa.nomeCategoria,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        "${percentualDaCategoria(maiorCategoriaDespesa.total, totalDespesas)}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/** Rótulo pequeno em cima e valor embaixo, no rodapé do cartão principal. */
@Composable
private fun RodapeDoHero(
    rotulo: String,
    modifier: Modifier = Modifier,
    conteudo: @Composable () -> Unit
) {
    Column(modifier = modifier) {
        Text(
            rotulo,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(2.dp))
        conteudo()
    }
}
