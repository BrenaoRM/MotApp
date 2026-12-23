package com.example.financacelular.telas.agenda

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.financacelular.design.tema.AmareloAgenda
import com.example.financacelular.design.tema.Coral
import com.example.financacelular.design.tema.RoxoHero
import com.example.financacelular.design.tema.Verde
import com.example.financacelular.design.tema.cores
import com.example.financacelular.design.tema.dimens
import com.example.financacelular.dominio.formato.LocalePtBr
import com.example.financacelular.dominio.modelo.AfazerEntity
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

/** Grade do mês: um círculo por dia, com os pontinhos da aba escolhida. Tocar num dia o seleciona. */
@Composable
internal fun GradeDoMes(
    mes: YearMonth,
    dataSelecionada: LocalDate,
    hoje: LocalDate,
    abaFinanceiro: Boolean,
    itensPorData: Map<LocalDate, List<ItemCalendario>>,
    afazeres: List<AfazerEntity>,
    diasComEventosGoogle: Set<LocalDate>,
    aoSelecionar: (LocalDate) -> Unit
) {
    val formatoDataCompleta = remember { DateTimeFormatter.ofPattern("EEEE, d 'de' MMMM 'de' yyyy", LocalePtBr) }
    Card(
        shape = RoundedCornerShape(MaterialTheme.dimens.cardCornerRadius),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = MaterialTheme.dimens.paddingMedium)) {
            Row(modifier = Modifier.fillMaxWidth()) {
                val diasSemana = listOf("D", "S", "T", "Q", "Q", "S", "S")
                diasSemana.forEachIndexed { indice, dia ->
                    Text(
                        text = dia,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (indice == 0) MaterialTheme.cores.textoGasto else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            val diasNoMes = mes.lengthOfMonth()
            val primeiroDiaDoMes = mes.atDay(1)
            val deslocamentoDias = if (primeiroDiaDoMes.dayOfWeek.value == 7) 0 else primeiroDiaDoMes.dayOfWeek.value

            Column(modifier = Modifier.fillMaxWidth()) {
                val semanas = (0 until (diasNoMes + deslocamentoDias + 6) / 7)
                semanas.forEach { semanaIndex ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        for (diaIndex in 0 until 7) {
                            val indiceGlobal = semanaIndex * 7 + diaIndex
                            val diaMesReal = indiceGlobal - deslocamentoDias + 1
                            if (diaMesReal in 1..diasNoMes) {
                                val dataAtualGrid = mes.atDay(diaMesReal)
                                DiaDaGrade(
                                    data = dataAtualGrid,
                                    marcas = marcasDoDia(
                                        itens = itensPorData[dataAtualGrid].orEmpty(),
                                        afazeresPendentes = afazeres.count { it.data == dataAtualGrid && !it.concluido },
                                        temEvento = dataAtualGrid in diasComEventosGoogle
                                    ),
                                    selecionado = dataAtualGrid == dataSelecionada,
                                    ehHoje = dataAtualGrid == hoje,
                                    abaFinanceiro = abaFinanceiro,
                                    formatoDataCompleta = formatoDataCompleta,
                                    aoSelecionar = { aoSelecionar(dataAtualGrid) },
                                    modifier = Modifier.weight(1f)
                                )
                            } else {
                                Box(modifier = Modifier.weight(1f).aspectRatio(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiaDaGrade(
    data: LocalDate,
    marcas: MarcasDoDia,
    selecionado: Boolean,
    ehHoje: Boolean,
    abaFinanceiro: Boolean,
    formatoDataCompleta: DateTimeFormatter,
    aoSelecionar: () -> Unit,
    modifier: Modifier
) {
    val fundoDia by animateColorAsState(
        targetValue = if (selecionado) RoxoHero else Color.Transparent,
        animationSpec = tween(180),
        label = "fundoDia"
    )
    val descricaoDia = data.format(formatoDataCompleta) + (marcas.quantidade(abaFinanceiro)?.let { ", $it" } ?: "")

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .padding(2.dp)
            .clip(CircleShape)
            .background(fundoDia)
            .then(
                if (ehHoje && !selecionado)
                    Modifier.border(1.5.dp, RoxoHero, CircleShape)
                else Modifier
            )
            .semantics {
                contentDescription = descricaoDia
                selected = selecionado
            }
            .clickable(role = Role.Button) { aoSelecionar() },
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = data.dayOfMonth.toString(),
                color = when {
                    selecionado -> Color.White
                    ehHoje -> RoxoHero
                    else -> MaterialTheme.colorScheme.onSurface
                },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selecionado || ehHoje) FontWeight.Bold else FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.height(4.dp)
            ) {
                if (abaFinanceiro) {
                    if (marcas.temDespesa) {
                        Box(modifier = Modifier.size(4.dp).background(if (selecionado) Color.White else Coral, CircleShape))
                    }
                    if (marcas.temGanho) {
                        Box(modifier = Modifier.size(4.dp).background(if (selecionado) Color.White else Verde, CircleShape))
                    }
                    if (marcas.temFaturaAberta) {
                        Box(modifier = Modifier.size(4.dp).background(if (selecionado) Color.White else AmareloAgenda, CircleShape))
                    }
                } else {
                    if (marcas.temAgenda) {
                        Box(modifier = Modifier.size(4.dp).background(if (selecionado) Color.White else AmareloAgenda, CircleShape))
                    }
                }
            }
        }
    }
}
