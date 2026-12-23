package com.example.financacelular.telas.agenda

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.financacelular.conteiner.MesSelecionado
import com.example.financacelular.conteiner.fabrica
import com.example.financacelular.data.agenda.AgendaGoogle
import com.example.financacelular.data.repositorios.Repositorios
import com.example.financacelular.dominio.modelo.AfazerEntity
import com.example.financacelular.dominio.modelo.EventoGoogleAgenda
import com.example.financacelular.dominio.modelo.ResultadoCalendario
import com.example.financacelular.telas.comum.ERRO_AO_EXCLUIR
import com.example.financacelular.telas.comum.ERRO_AO_SALVAR
import com.example.financacelular.telas.comum.gravar
import com.example.financacelular.telas.comum.tentarGravar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth

class CalendarioViewModel(
    private val dados: Repositorios,
    private val agenda: AgendaGoogle,
    mes: MesSelecionado
) : ViewModel() {
    val mesSelecionado: StateFlow<YearMonth> = mes.mes

    val transacoesCalendario: StateFlow<List<ItemCalendario>?> = combine(
        dados.lancamentos.listarTransacoes(),
        dados.cartoes.listarTodosCartoes(),
        dados.categorias.listarCategorias()
    ) { transacoes, cartoes, categorias ->
        montarItensCalendario(transacoes, cartoes, categorias)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null) // null = carregando

    val categorias = dados.categorias.listarCategorias()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val afazeres: StateFlow<List<AfazerEntity>?> = dados.agenda.listarAfazeres()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null) // null = carregando

    private val _eventosGoogle = MutableStateFlow<List<EventoGoogleAgenda>>(emptyList())
    val eventosGoogle: StateFlow<List<EventoGoogleAgenda>> = _eventosGoogle

    private val _diasComEventosGoogle = MutableStateFlow<Set<LocalDate>>(emptySet())
    /** Dias do mês exibido que têm evento no Google Agenda (para o pontinho do calendário). */
    val diasComEventosGoogle: StateFlow<Set<LocalDate>> = _diasComEventosGoogle

    private var jobEventos: Job? = null
    private var jobDias: Job? = null
    private var dataCarregada: LocalDate? = null
    private var mesCarregado: YearMonth? = null

    /** Carrega os eventos do Google Agenda do dia, fora da thread principal. */
    fun carregarEventosGoogle(data: LocalDate) {
        dataCarregada = data
        // Cancela a busca anterior para um dia antigo não sobrescrever o resultado do dia atual.
        jobEventos?.cancel()
        jobEventos = viewModelScope.launch {
            _eventosGoogle.value = withContext(Dispatchers.IO) {
                agenda.eventosDoDia(data)
            }
        }
    }

    /** Carrega quais dias do mês têm eventos no Google Agenda, fora da thread principal. */
    fun carregarDiasComEventos(mes: YearMonth) {
        mesCarregado = mes
        jobDias?.cancel()
        jobDias = viewModelScope.launch {
            _diasComEventosGoogle.value = withContext(Dispatchers.IO) {
                agenda.diasComEventos(mes)
            }
        }
    }

    /** Recarrega o dia e o mês que estão na tela (depois de criar, editar ou excluir um evento). */
    private fun recarregarEventos() {
        dataCarregada?.let { carregarEventosGoogle(it) }
        mesCarregado?.let { carregarDiasComEventos(it) }
    }

    /**
     * Cria um item na agenda.
     * - Com sincronização: grava só no Google Agenda (o evento aparece no app pela leitura do calendário),
     *   no [hora] escolhido ou como evento de [diaInteiro]. Se a gravação falhar, o item é salvo
     *   localmente para não perder nada.
     * - Sem sincronização: grava só como afazer local (que não tem horário).
     * [aoConcluir] recebe null quando não houve tentativa de sincronização; se nem no app deu para salvar, só [aoErro] é chamado.
     */
    fun inserirAfazerESincronizar(
        data: LocalDate,
        titulo: String,
        sincronizarGoogle: Boolean,
        hora: LocalTime = LocalTime.of(9, 0),
        diaInteiro: Boolean = false,
        horaFim: LocalTime? = null,
        aoErro: (String) -> Unit = {},
        aoConcluir: (ResultadoCalendario?) -> Unit = {}
    ) {
        viewModelScope.launch {
            if (!sincronizarGoogle) {
                if (salvarNoApp(data, titulo, aoErro)) aoConcluir(null)
                return@launch
            }

            val resultado = withContext(Dispatchers.IO) {
                agenda.adicionar(titulo, data, hora, diaInteiro, horaFim)
            }
            if (resultado == ResultadoCalendario.SUCESSO) {
                recarregarEventos()
            } else if (!salvarNoApp(data, titulo, aoErro)) {
                return@launch
            }
            aoConcluir(resultado)
        }
    }

    private suspend fun salvarNoApp(data: LocalDate, titulo: String, aoErro: (String) -> Unit): Boolean =
        tentarGravar(ERRO_AO_SALVAR, aoErro) { dados.agenda.salvarAfazer(AfazerEntity(data = data, titulo = titulo)) }

    fun atualizarEvento(
        evento: EventoGoogleAgenda,
        titulo: String,
        descricao: String?,
        data: LocalDate,
        hora: LocalTime,
        fim: LocalDateTime?,
        diaInteiro: Boolean,
        aoConcluir: (ResultadoCalendario) -> Unit = {}
    ) {
        viewModelScope.launch {
            val resultado = withContext(Dispatchers.IO) {
                agenda.atualizar(evento, titulo, descricao, data, hora, diaInteiro, fim)
            }
            if (resultado == ResultadoCalendario.SUCESSO) recarregarEventos()
            aoConcluir(resultado)
        }
    }

    fun excluirEvento(
        evento: EventoGoogleAgenda,
        aoConcluir: (ResultadoCalendario) -> Unit = {}
    ) {
        viewModelScope.launch {
            val resultado = withContext(Dispatchers.IO) {
                agenda.excluir(evento)
            }
            if (resultado == ResultadoCalendario.SUCESSO) recarregarEventos()
            aoConcluir(resultado)
        }
    }

    fun atualizarAfazer(afazer: AfazerEntity, titulo: String, data: LocalDate, aoErro: (String) -> Unit, aoConcluir: () -> Unit) {
        gravar(ERRO_AO_SALVAR, aoErro, aoConcluir) {
            dados.agenda.atualizarAfazer(afazer.copy(titulo = titulo, data = data))
        }
    }

    fun alternarConcluido(afazer: AfazerEntity, aoErro: (String) -> Unit) {
        gravar(ERRO_AO_SALVAR, aoErro) {
            dados.agenda.atualizarAfazer(afazer.copy(concluido = !afazer.concluido))
        }
    }

    fun excluirAfazer(afazer: AfazerEntity, aoErro: (String) -> Unit) {
        gravar(ERRO_AO_EXCLUIR, aoErro) {
            dados.agenda.excluirAfazer(afazer)
        }
    }

    companion object {
        val Fabrica = fabrica { CalendarioViewModel(it.dados, it.agendaGoogle, it.mes) }
    }
}
