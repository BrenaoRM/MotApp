package com.example.financacelular.telas.lancamento

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.financacelular.design.componentes.AtalhosDeValor
import java.time.LocalDate

/** Data do lançamento, com os atalhos Hoje e Ontem ao lado. */
@Composable
internal fun SecaoDeData(data: LocalDate, aoEscolher: (LocalDate) -> Unit, aoAbrirCalendario: () -> Unit) {
    val hoje = remember { LocalDate.now() }
    val ontem = remember { hoje.minusDays(1) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        CampoData(
            data = data,
            descricao = "Escolher a data",
            aoAbrir = aoAbrirCalendario,
            modifier = Modifier.weight(1.3f)
        )
        AtalhosDeValor(
            opcoes = listOf("Hoje", "Ontem"),
            selecionado = when (data) {
                hoje -> 0
                ontem -> 1
                else -> -1
            },
            aoSelecionar = { aoEscolher(if (it == 0) hoje else ontem) },
            modifier = Modifier.weight(1f)
        )
    }
}
