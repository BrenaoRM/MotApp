package com.example.financacelular.telas.analise

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.TrendingDown
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.financacelular.design.componentes.EstadoVazio
import com.example.financacelular.design.componentes.GrupoDeLista
import com.example.financacelular.design.componentes.LinhaDeLista
import com.example.financacelular.design.componentes.iconeParaCategoria
import com.example.financacelular.design.tema.Coral
import com.example.financacelular.design.tema.cores
import java.text.NumberFormat

/** "2026-10-03" -> "03/10" (sem depender do tipo exato da data). */
private fun formatarDataCurta(texto: String): String {
    val partes = texto.take(10).split("-")
    return if (partes.size == 3) "${partes[2]}/${partes[1]}" else texto
}

@Composable
internal fun MaioresGastos(despesas: List<TopDespesaItem>, formato: NumberFormat) {
    if (despesas.isEmpty()) {
        EstadoVazio(Icons.AutoMirrored.Outlined.TrendingDown, "Nenhuma despesa registrada neste período.")
    } else {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(20.dp))
        ) {
            GrupoDeLista(despesas) { despesa ->
                LinhaDeLista(
                    icone = iconeParaCategoria(despesa.nomeCategoria, despesa.icone),
                    cor = Coral,
                    titulo = despesa.descricao,
                    subtitulo = "${despesa.nomeCategoria} • ${formatarDataCurta(despesa.data)}",
                    valor = "- ${formato.format(despesa.valor)}",
                    corValor = MaterialTheme.cores.textoGasto
                )
            }
        }
    }
}
