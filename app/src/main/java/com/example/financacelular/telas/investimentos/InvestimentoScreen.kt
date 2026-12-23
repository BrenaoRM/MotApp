package com.example.financacelular.telas.investimentos

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.financacelular.design.componentes.CabecalhoPadrao
import com.example.financacelular.design.componentes.EstadoVazio
import com.example.financacelular.design.componentes.LocalMensagem
import com.example.financacelular.design.componentes.espacoParaBarraFlutuante
import com.example.financacelular.design.tema.dimens
import com.example.financacelular.dominio.formato.LocalePtBr
import com.example.financacelular.dominio.regras.emCentavos
import java.text.NumberFormat

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InvestimentoScreen(
    viewModel: InvestimentoViewModel = viewModel(factory = InvestimentoViewModel.Fabrica),
    acionarNovoAporteExterno: Boolean = false,
    aoAporteAcionado: () -> Unit = {},
    aoVoltar: (() -> Unit)? = null
) {
    val mensagem = LocalMensagem.current
    val avisarErro: (String) -> Unit = { mensagem(it, erro = true) }
    val formatoMoeda = remember { NumberFormat.getCurrencyInstance(LocalePtBr) }
    val ativosCarregados by viewModel.investimentosAgrupados.collectAsStateWithLifecycle()
    val listaAtivosAgrupados = ativosCarregados ?: emptyList()
    val patrimonioTotal = listaAtivosAgrupados.sumOf { it.valorTotal }

    var categoriaFiltro by rememberSaveable { mutableStateOf(TODOS_OS_TIPOS) }
    var ativoDetalheChave by rememberSaveable { mutableStateOf<String?>(null) }
    var mostrarFiltro by rememberSaveable { mutableStateOf(false) }

    var ativoParaAporteOuResgateChave by rememberSaveable { mutableStateOf<String?>(null) }
    var mostrarSheetResgate by rememberSaveable { mutableStateOf(false) }
    var valorResgateInput by rememberSaveable { mutableStateOf("") }

    // Id do aporte aguardando confirmação de exclusão (sobrevive à rotação; o aporte é buscado na lista atual)
    var aporteParaExcluirId by rememberSaveable { mutableStateOf<Long?>(null) }
    var mostrarSheetNovoAporte by rememberSaveable { mutableStateOf(false) }
    val rascunhoDeAporte = rememberSaveable(saver = RascunhoDeAporte.Salvador) { RascunhoDeAporte() }

    val totaisPorTipo = remember(listaAtivosAgrupados) { somarPorTipo(listaAtivosAgrupados) }
    val corOutros = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
    val faixas = remember(totaisPorTipo, corOutros) { faixasDaComposicao(totaisPorTipo, corOutros) }
    val ativosFiltrados = remember(listaAtivosAgrupados, categoriaFiltro) { ativosDoTipo(listaAtivosAgrupados, categoriaFiltro) }

    // O detalhe é buscado na lista atual, assim ele acompanha aportes excluídos ou resgatados
    val ativoDetalhe = listaAtivosAgrupados.find { it.chave == ativoDetalheChave }
    val ativoResgate = listaAtivosAgrupados.find { it.chave == ativoParaAporteOuResgateChave }

    // Se o ativo do resgate não existe mais (ex.: excluído), limpa a seleção para o sheet não ficar marcado aberto
    LaunchedEffect(listaAtivosAgrupados, ativosCarregados) {
        if (ativosCarregados != null && ativoParaAporteOuResgateChave != null &&
            listaAtivosAgrupados.none { it.chave == ativoParaAporteOuResgateChave }
        ) {
            mostrarSheetResgate = false
            ativoParaAporteOuResgateChave = null
        }
    }

    // Se o tipo filtrado deixa de existir (ex.: último aporte excluído), volta para "Todas"
    LaunchedEffect(totaisPorTipo) {
        if (categoriaFiltro != TODOS_OS_TIPOS && totaisPorTipo.none { it.first.equals(categoriaFiltro, ignoreCase = true) }) {
            categoriaFiltro = TODOS_OS_TIPOS
        }
    }

    LaunchedEffect(acionarNovoAporteExterno) {
        if (acionarNovoAporteExterno) {
            rascunhoDeAporte.recomecar()
            mostrarSheetNovoAporte = true
            aoAporteAcionado()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        PaginaDeInvestimentos(
            ativos = listaAtivosAgrupados,
            carregado = ativosCarregados != null,
            ativosFiltrados = ativosFiltrados,
            patrimonioTotal = patrimonioTotal,
            faixas = faixas,
            temMaisDeUmTipo = totaisPorTipo.size > 1,
            filtro = categoriaFiltro,
            formatoMoeda = formatoMoeda,
            aoVoltar = aoVoltar,
            aoRemoverFiltro = { categoriaFiltro = TODOS_OS_TIPOS },
            aoFiltrar = { mostrarFiltro = true },
            aoAbrir = { ativoDetalheChave = it.chave }
        )

        if (mostrarFiltro) {
            FolhaFiltroPorTipo(
                quantidadeDeAtivos = listaAtivosAgrupados.size,
                patrimonioTotal = patrimonioTotal,
                totaisPorTipo = totaisPorTipo,
                faixas = faixas,
                corOutros = corOutros,
                filtro = categoriaFiltro,
                aoFiltrar = { categoriaFiltro = it; mostrarFiltro = false },
                aoFechar = { mostrarFiltro = false }
            )
        }

        ativoDetalhe?.let { ativo ->
            FolhaDoAtivo(
                ativo = ativo,
                // Se o aporte some da lista (ex.: já excluído), a confirmação some junto
                aporteParaExcluir = ativo.aportes.find { it.id == aporteParaExcluirId },
                formatoMoeda = formatoMoeda,
                aoPedirExclusao = { aporteParaExcluirId = it },
                aoExcluir = { aporte ->
                    viewModel.deletarAporte(aporte, aoErro = avisarErro) { mensagem("Aporte removido") }
                    aporteParaExcluirId = null
                },
                aoAportar = {
                    rascunhoDeAporte.recomecar(ativo)
                    ativoDetalheChave = null
                    mostrarSheetNovoAporte = true
                },
                aoResgatar = {
                    ativoParaAporteOuResgateChave = ativo.chave
                    valorResgateInput = ""
                    ativoDetalheChave = null
                    mostrarSheetResgate = true
                },
                aoFechar = { ativoDetalheChave = null; aporteParaExcluirId = null }
            )
        }

        if (mostrarSheetResgate && ativoResgate != null) {
            FolhaDeResgate(
                ativo = ativoResgate,
                valor = valorResgateInput,
                aoMudarValor = { valorResgateInput = it },
                formatoMoeda = formatoMoeda,
                aoResgatar = { valor ->
                    // O segundo toque pode chegar antes de a folha sumir, e o resgate parte do saldo já descontado
                    if (mostrarSheetResgate && valor > 0) {
                        if (emCentavos(valor) > emCentavos(ativoResgate.valorTotal)) {
                            mensagem("Valor maior que o saldo", erro = true)
                        } else {
                            viewModel.resgatarDoAtivo(ativoResgate.aportes, valor, aoErro = avisarErro) { mensagem("Resgate feito") }
                            mostrarSheetResgate = false
                        }
                    }
                },
                aoFechar = { mostrarSheetResgate = false }
            )
        }

        if (mostrarSheetNovoAporte) {
            FolhaNovoAporte(
                rascunho = rascunhoDeAporte,
                aoAportar = { valor ->
                    if (mostrarSheetNovoAporte) { // segundo toque antes de a folha sumir
                        viewModel.inserirAporte(
                            nome = rascunhoDeAporte.nome,
                            categoria = rascunhoDeAporte.categoria.ifBlank { "Geral" },
                            valor = valor,
                            dataAporte = rascunhoDeAporte.data,
                            aoErro = avisarErro
                        ) { mensagem("Aporte guardado") }
                        mostrarSheetNovoAporte = false
                    }
                },
                aoFechar = { mostrarSheetNovoAporte = false; rascunhoDeAporte.escolhendoData = false }
            )
        }
    }
}

@Composable
private fun PaginaDeInvestimentos(
    ativos: List<InvestimentoAgrupado>,
    carregado: Boolean,
    ativosFiltrados: List<InvestimentoAgrupado>,
    patrimonioTotal: Double,
    faixas: List<FaixaDaComposicao>,
    temMaisDeUmTipo: Boolean,
    filtro: String,
    formatoMoeda: NumberFormat,
    aoVoltar: (() -> Unit)?,
    aoRemoverFiltro: () -> Unit,
    aoFiltrar: () -> Unit,
    aoAbrir: (InvestimentoAgrupado) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = MaterialTheme.dimens.paddingScreen),
        contentPadding = PaddingValues(top = 16.dp, bottom = espacoParaBarraFlutuante())
    ) {
        item {
            CabecalhoPadrao("Investimentos", aoVoltar = aoVoltar)
            Spacer(modifier = Modifier.height(16.dp))
        }

        item {
            CartaoDoPatrimonio(ativos.size, patrimonioTotal, faixas, filtro, formatoMoeda)
            if (filtro != TODOS_OS_TIPOS) {
                Spacer(modifier = Modifier.height(12.dp))
                ChipFiltroAtivo(
                    categoria = filtro,
                    subtotal = formatoMoeda.format(ativosFiltrados.sumOf { it.valorTotal }),
                    onRemover = aoRemoverFiltro
                )
            }
            Spacer(modifier = Modifier.height(20.dp))
        }

        item {
            TituloDosAtivos(
                comFiltro = temMaisDeUmTipo,
                filtrando = filtro != TODOS_OS_TIPOS,
                aoFiltrar = aoFiltrar
            )
            Spacer(modifier = Modifier.height(8.dp))

            if (carregado && ativosFiltrados.isEmpty()) {
                EstadoVazio(
                    icone = Icons.Outlined.Savings,
                    mensagem = "Nenhum investimento registrado nesta categoria."
                )
            } else if (ativosFiltrados.isNotEmpty()) {
                ListaDeAtivos(ativosFiltrados, formatoMoeda, aoAbrir = aoAbrir)
            }
        }
    }
}
