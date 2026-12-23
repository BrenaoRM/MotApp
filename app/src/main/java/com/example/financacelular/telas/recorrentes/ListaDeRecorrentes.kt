package com.example.financacelular.telas.recorrentes

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.financacelular.design.componentes.CartaoHeroDePagina
import com.example.financacelular.design.componentes.CartaoUnicoDeLinhas
import com.example.financacelular.design.componentes.DivisorDeLinha
import com.example.financacelular.design.componentes.LinhaDePagina
import com.example.financacelular.design.componentes.ValorDoHero
import com.example.financacelular.design.tema.LilasRecorrente
import com.example.financacelular.design.tema.Tamanho
import com.example.financacelular.design.tema.cores
import com.example.financacelular.dominio.modelo.CartaoEntity
import com.example.financacelular.dominio.modelo.DespesaRecorrente
import com.example.financacelular.dominio.modelo.TipoTransacao
import java.text.NumberFormat

/** Quanto sai por mês e, se houver, quanto entra. */
@Composable
internal fun CartaoDasCobrancas(recorrentes: List<DespesaRecorrente>, formatoMoeda: NumberFormat) {
    val totalCobrancas = totalPorMes(recorrentes, TipoTransacao.DESPESA)
    val totalGanhosFixos = totalPorMes(recorrentes, TipoTransacao.RECEITA)
    CartaoHeroDePagina(LilasRecorrente) {
        Text(
            "Cobranças por mês",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(4.dp))
        ValorDoHero(formatoMoeda.format(totalCobrancas))
        if (totalGanhosFixos > 0) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Outlined.ArrowUpward,
                    contentDescription = null,
                    tint = MaterialTheme.cores.textoGanho,
                    modifier = Modifier.size(Tamanho.iconePequeno)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)) {
                            append(formatoMoeda.format(totalGanhosFixos))
                        }
                        append(" de ganhos fixos")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** As [recorrentes] de um [tipo], num cartão só. */
@Composable
internal fun ListaDeRecorrentes(
    tipo: TipoTransacao,
    recorrentes: List<DespesaRecorrente>,
    cartoes: List<CartaoEntity>,
    formatoMoeda: NumberFormat,
    aoAbrir: (DespesaRecorrente) -> Unit
) {
    CartaoUnicoDeLinhas {
        if (recorrentes.isEmpty()) {
            Text(
                if (tipo == TipoTransacao.DESPESA) "Nenhuma cobrança recorrente" else "Nenhum ganho recorrente",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 22.dp)
            )
        }
        recorrentes.forEachIndexed { indice, item ->
            if (indice > 0) DivisorDeLinha()
            val cartao = ondeECobrada(item, cartoes)
            LinhaDePagina(
                inicio = {
                    Icon(
                        Icons.Outlined.Repeat,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(Tamanho.icone)
                    )
                },
                titulo = item.nome,
                valor = formatoMoeda.format(item.valor),
                subtitulo = "Todo dia ${item.diaDoMes}" + (cartao?.let { " · $it" } ?: ""),
                onClick = { aoAbrir(item) }
            )
        }
    }
}
