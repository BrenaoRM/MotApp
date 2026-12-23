package com.example.financacelular.telas.agenda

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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.financacelular.design.componentes.LocalMensagem
import com.example.financacelular.design.componentes.SeletorQuadrado
import com.example.financacelular.design.componentes.espacoDoCabecalho
import com.example.financacelular.design.componentes.espacoParaBarraFlutuante
import com.example.financacelular.design.tema.dimens
import com.example.financacelular.dominio.formato.LocalePtBr
import com.example.financacelular.dominio.modelo.TipoTransacao
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun CalendarioScreen(
    viewModel: CalendarioViewModel = viewModel(factory = CalendarioViewModel.Fabrica),
    acionarNovaAgendaExterno: Boolean = false,
    aoNovaAgendaAcionada: () -> Unit = {},
    estadoLista: LazyListState = rememberLazyListState()
) {
    val mensagem = LocalMensagem.current
    val transacoesCalendario by viewModel.transacoesCalendario.collectAsStateWithLifecycle()
    val categorias by viewModel.categorias.collectAsStateWithLifecycle()
    val afazeresCarregados by viewModel.afazeres.collectAsStateWithLifecycle()
    val listaAfazeres = afazeresCarregados.orEmpty()
    val eventosGoogle by viewModel.eventosGoogle.collectAsStateWithLifecycle()
    val diasComEventosGoogle by viewModel.diasComEventosGoogle.collectAsStateWithLifecycle()
    val formatoMoeda = remember { NumberFormat.getCurrencyInstance(LocalePtBr) }

    val mesAnoSelecionado by viewModel.mesSelecionado.collectAsStateWithLifecycle()
    var dataSelecionada by remember { mutableStateOf(LocalDate.now()) }
    LaunchedEffect(mesAnoSelecionado) {
        dataSelecionada = diaAoTrocarDeMes(dataSelecionada, mesAnoSelecionado, LocalDate.now())
    }
    var abaAtiva by rememberSaveable { mutableIntStateOf(0) }

    var mostrarSheetNovoAfazer by rememberSaveable { mutableStateOf(false) }
    var textoNovoAfazer by rememberSaveable { mutableStateOf("") }

    val hoje = remember { LocalDate.now() }

    // Item aberto para edição (a confirmação de exclusão acontece dentro da própria folha)
    var itemEmEdicao by remember { mutableStateOf<ItemAgenda?>(null) }

    // Atualiza os eventos do Google Agenda quando a data for alterada
    LaunchedEffect(dataSelecionada) {
        viewModel.carregarEventosGoogle(dataSelecionada)
    }

    // Atualiza os pontinhos do calendário quando o mês for alterado
    LaunchedEffect(mesAnoSelecionado) {
        viewModel.carregarDiasComEventos(mesAnoSelecionado)
    }

    // Agrupa uma vez por data (a grade do mês consulta isto para cada dia)
    val itensPorData = remember(transacoesCalendario) { transacoesCalendario.orEmpty().groupBy { it.transacao.data } }
    val transacoesDoDia = itensPorData[dataSelecionada].orEmpty()
    val afazeresDoDia = listaAfazeres.filter { it.data == dataSelecionada }
    val eventosGoogleVisiveis = eventosSemCopiaDeAfazer(eventosGoogle, afazeresDoDia)
    val gastoDoDia = transacoesDoDia.totalDoDia(TipoTransacao.DESPESA)
    val ganhoDoDia = transacoesDoDia.totalDoDia(TipoTransacao.RECEITA)
    val afazeresPendentes = afazeresDoDia.count { !it.concluido }

    val tituloDia = remember(dataSelecionada) {
        dataSelecionada.format(DateTimeFormatter.ofPattern("EEEE, d 'de' MMMM", LocalePtBr))
            .replaceFirstChar { it.uppercase() }
    }

    LaunchedEffect(acionarNovaAgendaExterno) {
        if (acionarNovaAgendaExterno) {
            abaAtiva = 1
            textoNovoAfazer = ""
            mostrarSheetNovoAfazer = true
            aoNovaAgendaAcionada()
        }
    }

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
                ResumoDiaCompacto(
                    titulo = tituloDia,
                    pendentes = afazeresPendentes,
                    saldo = formatoMoeda.format(ganhoDoDia - gastoDoDia),
                    ganhos = formatoMoeda.format(ganhoDoDia),
                    gastos = formatoMoeda.format(gastoDoDia)
                )
                Spacer(modifier = Modifier.height(12.dp))

                GradeDoMes(
                    mes = mesAnoSelecionado,
                    dataSelecionada = dataSelecionada,
                    hoje = hoje,
                    abaFinanceiro = abaAtiva == 0,
                    itensPorData = itensPorData,
                    afazeres = listaAfazeres,
                    diasComEventosGoogle = diasComEventosGoogle,
                    aoSelecionar = { dataSelecionada = it }
                )
                Spacer(modifier = Modifier.height(20.dp))

                SeletorQuadrado(
                    opcoes = listOf(
                        "Financeiro (${transacoesDoDia.size})",
                        "Agenda (${afazeresDoDia.size + eventosGoogleVisiveis.size})"
                    ),
                    indiceSelecionado = abaAtiva,
                    aoSelecionar = { abaAtiva = it }
                )
                Spacer(modifier = Modifier.height(12.dp))
            }

            if (abaAtiva == 0) {
                abaFinanceiro(transacoesCalendario != null, transacoesDoDia, categorias, formatoMoeda)
            } else {
                abaAgenda(
                    carregado = afazeresCarregados != null,
                    eventos = eventosGoogleVisiveis,
                    afazeresDoDia = afazeresDoDia,
                    aoAbrirEvento = { evento ->
                        if (evento.editavel) itemEmEdicao = ItemAgenda.Evento(evento)
                        else mensagem(avisoSoLeitura(evento), erro = true)
                    },
                    aoAbrirAfazer = { itemEmEdicao = ItemAgenda.Afazer(it) },
                    aoAlternarConcluido = { viewModel.alternarConcluido(it, aoErro = { texto -> mensagem(texto, erro = true) }) }
                )
            }
        }
    }

    itemEmEdicao?.let { item -> EdicaoDoItem(item, viewModel, aoFechar = { itemEmEdicao = null }) }

    NovoAfazer(
        mostrar = mostrarSheetNovoAfazer,
        texto = textoNovoAfazer,
        aoMudarTexto = { textoNovoAfazer = it },
        dataSelecionada = dataSelecionada,
        aoFechar = { mostrarSheetNovoAfazer = false },
        aoLiberarLeitura = {
            viewModel.carregarEventosGoogle(dataSelecionada)
            viewModel.carregarDiasComEventos(mesAnoSelecionado)
        },
        aoSalvar = { novo, sincronizar ->
            viewModel.inserirAfazerESincronizar(
                data = novo.data,
                titulo = novo.titulo,
                sincronizarGoogle = sincronizar,
                hora = novo.hora,
                diaInteiro = novo.diaInteiro,
                horaFim = novo.horaFim,
                aoErro = { mensagem(it, erro = true) }
            ) { resultado ->
                val (texto, erro) = avisoAfazerSalvo(resultado)
                mensagem(texto, erro)
            }
        }
    )
}

/** Folha de edição do item tocado; a exclusão é confirmada dentro dela. */
@Composable
private fun EdicaoDoItem(item: ItemAgenda, viewModel: CalendarioViewModel, aoFechar: () -> Unit) {
    val mensagem = LocalMensagem.current
    val avisarErro: (String) -> Unit = { mensagem(it, erro = true) }
    FolhaEdicaoAgenda(
        item = item,
        onDismiss = aoFechar,
        onSalvar = { titulo, descricao, data, hora, fim, diaInteiro ->
            when (item) {
                is ItemAgenda.Evento -> viewModel.atualizarEvento(
                    evento = item.evento,
                    titulo = titulo,
                    descricao = descricao,
                    data = data,
                    hora = hora,
                    fim = fim,
                    diaInteiro = diaInteiro
                ) { resultado ->
                    val (texto, erro) = mensagemEdicao(resultado, "Evento atualizado")
                    mensagem(texto, erro)
                }
                is ItemAgenda.Afazer ->
                    viewModel.atualizarAfazer(item.afazer, titulo, data, avisarErro) { mensagem("Afazer atualizado") }
            }
            aoFechar()
        },
        onExcluir = {
            when (item) {
                is ItemAgenda.Evento -> viewModel.excluirEvento(item.evento) { resultado ->
                    val (texto, erro) = mensagemEdicao(resultado, "Evento excluído")
                    mensagem(texto, erro)
                }
                is ItemAgenda.Afazer -> viewModel.excluirAfazer(item.afazer, avisarErro)
            }
            aoFechar()
        }
    )
}
