package com.example.financacelular.telas.inicio

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.financacelular.design.componentes.espacoDoCabecalho
import com.example.financacelular.design.componentes.espacoParaBarraFlutuante
import com.example.financacelular.design.componentes.porNome
import com.example.financacelular.design.tema.dimens
import com.example.financacelular.dominio.formato.LocalePtBr
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.telas.comum.ValoresVisiveis
import com.example.financacelular.telas.deteccao.CartaoDicaDeteccao
import com.example.financacelular.telas.graficos.CartaoInvestido
import java.text.NumberFormat
import java.time.format.TextStyle

@Composable
fun DashboardScreen(
    viewModel: DashboardViewModel = viewModel(factory = DashboardViewModel.Fabrica),
    aoAbrirExtrato: () -> Unit = {},
    aoAbrirInvestimento: () -> Unit = {},
    aoAbrirCartao: () -> Unit = {},
    aoAbrirAssinaturas: () -> Unit = {},
    aoAbrirParcelados: () -> Unit = {},
    aoAbrirOrcamento: () -> Unit = {},
    aoAbrirMetas: () -> Unit = {},
    mostrarDicaDeteccao: Boolean = false,
    aoLigarDeteccao: () -> Unit = {},
    aoDispensarDeteccao: () -> Unit = {},
    estadoLista: LazyListState = rememberLazyListState()
) {
    val totalDespesas by viewModel.totalDespesas.collectAsStateWithLifecycle()
    val totalReceitas by viewModel.totalReceitas.collectAsStateWithLifecycle()
    val mesSelecionado by viewModel.mesSelecionado.collectAsStateWithLifecycle()
    val resumoDoMes by viewModel.resumoDoMes.collectAsStateWithLifecycle()
    val aportesDosUltimosMeses by viewModel.aportesDosUltimosMeses.collectAsStateWithLifecycle()
    val serieDoMes by viewModel.serieDoMes.collectAsStateWithLifecycle()

    val formatoMoeda = remember { NumberFormat.getCurrencyInstance(LocalePtBr) }
    // Categorias e o detalhe delas seguem o mesmo olho do cartão do saldo
    val formatoCategorias = ValoresVisiveis.formato(formatoMoeda)

    // Categorias mostram um tipo por vez; o padrão é Gastos
    var tipoCategorias by rememberSaveable(stateSaver = porNome(TipoTransacao.DESPESA)) { mutableStateOf(TipoTransacao.DESPESA) }

    // Guarda só a chave (categoriaId-tipo); o resumo é buscado no resumo do mês atual
    var chaveCategoriaDetalhe by rememberSaveable { mutableStateOf<String?>(null) }
    val categoriaDetalheSelecionada = chaveCategoriaDetalhe?.let { chave -> resumoDoMes.find { it.chave == chave } }

    val alertaFaturaPendente by viewModel.alertaFaturaPendente.collectAsStateWithLifecycle()

    // Mês por extenso em minúsculas ("novembro"), como o pt-BR devolve
    val mesPorExtenso = remember(mesSelecionado) {
        mesSelecionado.month.getDisplayName(TextStyle.FULL, LocalePtBr)
    }
    val mesCapitalizado = mesPorExtenso.replaceFirstChar { it.uppercase() }
    val nomeMes = "$mesCapitalizado ${mesSelecionado.year}"

    val resumosDoTipo = remember(resumoDoMes, tipoCategorias) { resumoDoMes.doTipo(tipoCategorias) }
    val totalDoTipo = resumosDoTipo.sumOf { it.total }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = estadoLista,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = MaterialTheme.dimens.paddingScreen),
            contentPadding = PaddingValues(bottom = espacoParaBarraFlutuante())
        ) {
            espacoDoCabecalho()
            item {
                // O cabeçalho (logo e mês) é desenhado em AppNavigation e sobe junto com esta lista
                if (alertaFaturaPendente) {
                    FaixaFaturaVencendo(
                        aoVerFatura = {
                            viewModel.marcarAlertaComoExibido()
                            aoAbrirCartao()
                        },
                        aoDispensar = { viewModel.marcarAlertaComoExibido() }
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                }

                CartaoDoSaldo(
                    totalReceitas = totalReceitas,
                    totalDespesas = totalDespesas,
                    serie = serieDoMes,
                    nomeMes = nomeMes,
                    formatoMoeda = formatoMoeda,
                    aoAbrirExtrato = aoAbrirExtrato
                )

                if (mostrarDicaDeteccao) {
                    Spacer(modifier = Modifier.height(12.dp))
                    CartaoDicaDeteccao(aoLigar = aoLigarDeteccao, aoDispensar = aoDispensarDeteccao)
                }

                Spacer(modifier = Modifier.height(12.dp))
                CartaoInvestido(
                    aportes = aportesDosUltimosMeses,
                    valorFormatado = formatoMoeda.format(aportesDosUltimosMeses.lastOrNull()?.total ?: 0.0),
                    visivel = ValoresVisiveis.visivel,
                    onClick = aoAbrirInvestimento
                )

                Spacer(modifier = Modifier.height(24.dp))
                AtalhosRapidos(
                    aoAbrirCartao = aoAbrirCartao,
                    aoAbrirAssinaturas = aoAbrirAssinaturas,
                    aoAbrirParcelados = aoAbrirParcelados,
                    aoAbrirMetas = aoAbrirMetas,
                    aoAbrirOrcamento = aoAbrirOrcamento
                )

                Spacer(modifier = Modifier.height(28.dp))

                CategoriasDoMes(
                    resumos = resumosDoTipo,
                    total = totalDoTipo,
                    mesVazio = resumoDoMes.isEmpty(),
                    mesPorExtenso = mesPorExtenso,
                    tipo = tipoCategorias,
                    formato = formatoCategorias,
                    aoMudarTipo = { tipoCategorias = it },
                    aoAbrir = { chaveCategoriaDetalhe = it.chave }
                )
            }
        }

        categoriaDetalheSelecionada?.let { resumo ->
            FolhaDaCategoria(resumo, totalDoTipo, formatoCategorias, aoFechar = { chaveCategoriaDetalhe = null })
        }
    }
}
