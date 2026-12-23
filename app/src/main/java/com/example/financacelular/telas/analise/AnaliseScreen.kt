package com.example.financacelular.telas.analise

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.financacelular.design.componentes.espacoDoCabecalho
import com.example.financacelular.design.componentes.espacoParaBarraFlutuante
import com.example.financacelular.design.tema.dimens
import com.example.financacelular.dominio.formato.LocalePtBr
import com.example.financacelular.telas.comum.ValoresVisiveis
import com.example.financacelular.telas.graficos.CartaoAportes
import com.example.financacelular.telas.graficos.CartaoFluxo
import java.text.NumberFormat

@Composable
fun AnaliseScreen(
    viewModel: AnaliseViewModel = viewModel(factory = AnaliseViewModel.Fabrica),
    estadoLista: LazyListState = rememberLazyListState()
) {
    val despesasPorCategoria by viewModel.despesasPorCategoria.collectAsStateWithLifecycle()
    val receitasPorCategoria by viewModel.receitasPorCategoria.collectAsStateWithLifecycle()
    val fluxo by viewModel.fluxo.collectAsStateWithLifecycle()
    val topDespesas by viewModel.topDespesas.collectAsStateWithLifecycle()
    val aportes by viewModel.aportes.collectAsStateWithLifecycle()
    val periodo by viewModel.periodo.collectAsStateWithLifecycle()
    val totalDespesas by viewModel.totalDespesasPeriodo.collectAsStateWithLifecycle()
    val totalReceitas by viewModel.totalReceitasPeriodo.collectAsStateWithLifecycle()
    val serie by viewModel.serieDoPeriodo.collectAsStateWithLifecycle()

    val formatoReal = remember { NumberFormat.getCurrencyInstance(LocalePtBr) }
    val formato = ValoresVisiveis.formato(formatoReal)

    var abaDistribuicao by rememberSaveable { mutableIntStateOf(0) }
    var graficosProntos by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        graficosProntos = true
    }

    LazyColumn(
        state = estadoLista,
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = MaterialTheme.dimens.paddingScreen),
        contentPadding = PaddingValues(bottom = espacoParaBarraFlutuante())
    ) {
        espacoDoCabecalho()
        // O cabeçalho (logo e período) é desenhado em AppNavigation e sobe junto com esta lista
        // ---------------- CARTÃO PRINCIPAL (mesmo desenho do saldo da Home) ----------------
        item {
            SaldoDoPeriodo(
                totalReceitas = totalReceitas,
                totalDespesas = totalDespesas,
                serie = serie,
                despesasPorCategoria = despesasPorCategoria,
                periodo = periodo,
                formato = formato
            )
            Spacer(modifier = Modifier.height(24.dp))
        }

        // ---------------- DISTRIBUIÇÃO ----------------
        item {
            TituloDeSecao("Distribuição")
            Spacer(modifier = Modifier.height(12.dp))
            if (graficosProntos) {
                DistribuicaoPorCategoria(
                    aba = abaDistribuicao,
                    aoMudarAba = { abaDistribuicao = it },
                    despesasPorCategoria = despesasPorCategoria,
                    receitasPorCategoria = receitasPorCategoria,
                    totalDespesas = totalDespesas,
                    totalReceitas = totalReceitas,
                    formato = formato
                )
            } else {
                PlaceholderGrafico(altura = 300.dp)
            }
            Spacer(modifier = Modifier.height(24.dp))
        }

        // ---------------- MAIORES GASTOS ----------------
        item {
            TituloDeSecao("Maiores gastos")
            Spacer(modifier = Modifier.height(12.dp))
            MaioresGastos(topDespesas, formato)
            Spacer(modifier = Modifier.height(24.dp))
        }

        // ---------------- FLUXO DE CAIXA (segue o período da tela) ----------------
        item {
            val dadosFluxo = fluxo
            TituloDeSecao("Fluxo de caixa")
            Spacer(modifier = Modifier.height(12.dp))
            if (graficosProntos && dadosFluxo != null) {
                CartaoFluxo(dados = dadosFluxo, periodo = periodo, formato = formato)
            } else {
                PlaceholderGrafico(altura = 250.dp)
            }
            Spacer(modifier = Modifier.height(24.dp))
        }

        // ---------------- APORTES (segue o período da tela) ----------------
        item {
            TituloDeSecao("Aportes")
            Spacer(modifier = Modifier.height(12.dp))
            val dadosAportes = aportes
            if (graficosProntos && dadosAportes != null) {
                CartaoAportes(dados = dadosAportes, periodo = periodo, formato = formato)
            } else {
                PlaceholderGrafico(altura = 250.dp)
            }
        }
    }
}

@Composable
private fun TituloDeSecao(titulo: String, lateral: String? = null) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            titulo,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (lateral != null) {
            Text(
                lateral,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PlaceholderGrafico(altura: Dp) {
    Card(
        shape = RoundedCornerShape(MaterialTheme.dimens.cardCornerRadius),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(altura)
    ) {}
}
