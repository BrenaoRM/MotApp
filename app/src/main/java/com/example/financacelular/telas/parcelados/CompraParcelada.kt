package com.example.financacelular.telas.parcelados

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import com.example.financacelular.design.componentes.AnelDeProgresso
import com.example.financacelular.design.componentes.BotaoSecundario
import com.example.financacelular.design.componentes.CabecalhoDeFolha
import com.example.financacelular.design.componentes.LinhaDeDetalhe
import com.example.financacelular.design.componentes.ValorDoHero
import com.example.financacelular.design.tema.Espaco
import com.example.financacelular.design.tema.Tamanho
import com.example.financacelular.design.tema.TealParcelados
import com.example.financacelular.design.tema.Verde
import com.example.financacelular.design.tema.cores
import com.example.financacelular.dominio.formato.FORMATO_DATA
import com.example.financacelular.dominio.regras.CompraParceladaAgrupada
import java.text.NumberFormat

/** Verde quando quitada, neutra quando encerrada (parcelas canceladas), teal em andamento. */
@Composable
internal fun corDaCompra(compra: CompraParceladaAgrupada): Color = when {
    compra.quitada -> Verde
    compra.encerrada -> MaterialTheme.colorScheme.onSurfaceVariant
    else -> TealParcelados
}

/** Anel da compra: parcelas pagas / total dentro do anel; verde com check quando quitada. */
@Composable
internal fun AnelDaCompra(compra: CompraParceladaAgrupada, cor: Color) {
    val progresso = if (compra.totalParcelas > 0) compra.parcelasPagas.toFloat() / compra.totalParcelas else 0f
    AnelDeProgresso(progresso, cor) {
        if (compra.quitada) {
            Icon(Icons.Outlined.Check, contentDescription = "Quitada", tint = cor, modifier = Modifier.size(Tamanho.icone))
        } else {
            Text(
                "${compra.parcelasPagas}/${compra.totalParcelas}",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

@Composable
internal fun DetalheDaCompra(
    compra: CompraParceladaAgrupada,
    formatoMoeda: NumberFormat,
    aoFechar: () -> Unit,
    aoCancelar: () -> Unit
) {
    val quitada = compra.quitada
    Column(modifier = Modifier.fillMaxWidth()) {
        CabecalhoDeFolha(
            titulo = compra.descricaoBase,
            aoFechar = aoFechar,
            subtitulo = "${compra.totalParcelas}x de ${formatoMoeda.format(compra.valorParcela)}" +
                (compra.cartaoNome?.let { " · $it" } ?: "")
        )
        Spacer(modifier = Modifier.height(Espaco.lg))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                ValorDoHero(formatoMoeda.format(compra.valorRestante))
                Text(
                    if (quitada) "Compra totalmente quitada"
                    else if (compra.encerrada) "Compra encerrada"
                    else "restante · " + if (compra.parcelasRestantes == 1) "1 parcela" else "${compra.parcelasRestantes} parcelas",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            AnelDaCompra(compra, corDaCompra(compra))
        }

        Spacer(modifier = Modifier.height(Espaco.md))
        val dataCompra = compra.dataCompra
        if (dataCompra != null) LinhaDeDetalhe("Data da compra", dataCompra.format(FORMATO_DATA))
        else LinhaDeDetalhe("1ª parcela", compra.dataPrimeiraParcela.format(FORMATO_DATA))
        LinhaDeDetalhe("Parcelas pagas", "${compra.parcelasPagas} de ${compra.totalParcelas}")
        LinhaDeDetalhe("Total já pago", formatoMoeda.format(compra.valorPago))
        LinhaDeDetalhe("Valor total", formatoMoeda.format(compra.valorTotal))

        if (compra.transacoesPendentes.isNotEmpty()) {
            Spacer(modifier = Modifier.height(Espaco.xl))
            BotaoSecundario(
                texto = "Cancelar ${compra.parcelasRestantes} parcelas",
                onClick = aoCancelar,
                modifier = Modifier.fillMaxWidth(),
                cor = MaterialTheme.cores.textoGasto
            )
        }
        Spacer(modifier = Modifier.height(Espaco.lg))
    }
}
