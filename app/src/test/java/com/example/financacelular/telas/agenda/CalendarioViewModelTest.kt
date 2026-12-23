package com.example.financacelular.telas.agenda

import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.financacelular.caracterizacao.TesteComBancoDoApp
import com.example.financacelular.caracterizacao.esperarPor
import com.example.financacelular.data.agenda.AgendaGoogle
import com.example.financacelular.dominio.modelo.AfazerEntity
import com.example.financacelular.dominio.modelo.EventoGoogleAgenda
import com.example.financacelular.dominio.modelo.ResultadoCalendario
import com.example.financacelular.telas.comum.falharAo
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class CalendarioViewModelTest : TesteComBancoDoApp() {
    private val dia = LocalDate.of(2026, 10, 14)
    private val naoSalvou = "Não foi possível salvar. Tente de novo"

    /** Agenda em memória: cada evento gravado aparece na leitura, como no celular. */
    private class AgendaFalsa(var resultado: ResultadoCalendario = ResultadoCalendario.SUCESSO) : AgendaGoogle {
        val eventos: MutableList<EventoGoogleAgenda> = Collections.synchronizedList(mutableListOf())
        val pedidos: MutableList<String> = Collections.synchronizedList(mutableListOf())
        /** A leitura deste dia só termina quando o teste liberar. */
        var diaLento: LocalDate? = null
        val comecouALer = CountDownLatch(1)
        val liberar = CountDownLatch(1)
        val terminouDeLer = CountDownLatch(1)

        override fun eventosDoDia(data: LocalDate): List<EventoGoogleAgenda> {
            if (data == diaLento) {
                comecouALer.countDown()
                liberar.await(10, TimeUnit.SECONDS)
                terminouDeLer.countDown()
            }
            return eventos.filter { it.dataInicio == data }
        }

        override fun diasComEventos(mes: YearMonth) = eventos.map { it.dataInicio }.filter { YearMonth.from(it) == mes }.toSet()

        override fun adicionar(titulo: String, data: LocalDate, hora: LocalTime, diaInteiro: Boolean, horaFim: LocalTime?): ResultadoCalendario {
            pedidos += "$titulo $data $hora-$horaFim diaInteiro=$diaInteiro"
            if (resultado == ResultadoCalendario.SUCESSO) eventos += evento(eventos.size + 1L, titulo, data)
            return resultado
        }

        override fun atualizar(
            evento: EventoGoogleAgenda, titulo: String, descricao: String?, data: LocalDate, hora: LocalTime, diaInteiro: Boolean, fim: LocalDateTime?
        ): ResultadoCalendario {
            if (resultado == ResultadoCalendario.SUCESSO) eventos.replaceAll { if (it.id == evento.id) it.copy(titulo = titulo, dataInicio = data) else it }
            return resultado
        }

        override fun excluir(evento: EventoGoogleAgenda): ResultadoCalendario {
            if (resultado == ResultadoCalendario.SUCESSO) eventos.removeAll { it.id == evento.id }
            return resultado
        }
    }

    private fun abrir(agenda: AgendaGoogle): CalendarioViewModel =
        tela(CalendarioViewModel::class.java, viewModelFactory { initializer { CalendarioViewModel(repo, agenda, mes) } })

    private suspend fun afazeres() = repo.agenda.listarAfazeres().first().map { Triple(it.data, it.titulo, it.concluido) }

    /** O que a pessoa vê depois de salvar: o aviso de sucesso com o resultado, ou o erro. */
    private suspend fun aoSalvar(viewModel: CalendarioViewModel, sincronizar: Boolean): Any? {
        val fim = CompletableDeferred<Any?>()
        viewModel.inserirAfazerESincronizar(
            dia, "Dentista", sincronizar, LocalTime.of(14, 30), diaInteiro = false, horaFim = LocalTime.of(15, 0),
            aoErro = { fim.complete(it) }, aoConcluir = { fim.complete(it) }
        )
        return withTimeout(10_000) { fim.await() }
    }

    @Test
    fun salvoNoGoogleAgendaApareceNoDiaENaGradeSemVirarAfazer() = runBlocking {
        val agenda = AgendaFalsa()
        val viewModel = abrir(agenda)
        viewModel.carregarEventosGoogle(dia)
        viewModel.carregarDiasComEventos(YearMonth.from(dia))

        assertEquals(ResultadoCalendario.SUCESSO, aoSalvar(viewModel, sincronizar = true))

        assertEquals(listOf("Dentista 2026-10-14 14:30-15:00 diaInteiro=false"), agenda.pedidos)
        viewModel.eventosGoogle.map { l -> l.map { it.titulo } }.esperarPor(listOf("Dentista"))
        viewModel.diasComEventosGoogle.esperarPor(setOf(dia))
        assertEquals(emptyList<Any>(), afazeres())
    }

    @Test
    fun seOGoogleAgendaRecusarOItemFicaNoApp() = runBlocking {
        val agenda = AgendaFalsa()
        val viewModel = abrir(agenda)
        for (falha in ResultadoCalendario.entries - ResultadoCalendario.SUCESSO) {
            repo.agenda.listarAfazeres().first().forEach { repo.agenda.excluirAfazer(it) }
            agenda.resultado = falha
            assertEquals(falha, aoSalvar(viewModel, sincronizar = true))
            assertEquals(falha.name, listOf(Triple(dia, "Dentista", false)), afazeres())
        }
    }

    @Test
    fun semSincronizarNadaVaiParaOGoogleAgenda() = runBlocking {
        val agenda = AgendaFalsa()

        assertEquals(null, aoSalvar(abrir(agenda), sincronizar = false))

        assertEquals(emptyList<String>(), agenda.pedidos)
        assertEquals(listOf(Triple(dia, "Dentista", false)), afazeres())
    }

    @Test
    fun aBuscaDeUmDiaAntigoNaoSobrescreveADoDiaAtual() = runBlocking {
        val outroDia = dia.plusDays(1)
        val agenda = AgendaFalsa()
        agenda.eventos += evento(1, "Do dia antigo", dia)
        agenda.eventos += evento(2, "Do dia atual", outroDia)
        agenda.diaLento = dia
        val viewModel = abrir(agenda)

        viewModel.carregarEventosGoogle(dia)
        assertTrue(agenda.comecouALer.await(10, TimeUnit.SECONDS))
        viewModel.carregarEventosGoogle(outroDia)
        viewModel.eventosGoogle.map { l -> l.map { it.titulo } }.esperarPor(listOf("Do dia atual"))
        agenda.liberar.countDown()
        assertTrue(agenda.terminouDeLer.await(10, TimeUnit.SECONDS))
        Thread.sleep(300)

        assertEquals(listOf("Do dia atual"), viewModel.eventosGoogle.value.map { it.titulo })
    }

    @Test
    fun editarEExcluirEventoMudamAListaSoQuandoDaoCerto() = runBlocking {
        val agenda = AgendaFalsa()
        val original = evento(1, "Reunião", dia)
        agenda.eventos += original
        val viewModel = abrir(agenda)
        viewModel.carregarEventosGoogle(dia)
        val titulos = viewModel.eventosGoogle.map { l -> l.map { it.titulo } }
        titulos.esperarPor(listOf("Reunião"))

        suspend fun editar(titulo: String): ResultadoCalendario {
            val fim = CompletableDeferred<ResultadoCalendario>()
            viewModel.atualizarEvento(original, titulo, null, dia, LocalTime.NOON, null, false) { fim.complete(it) }
            return withTimeout(10_000) { fim.await() }
        }
        assertEquals(ResultadoCalendario.SUCESSO, editar("Reunião nova"))
        titulos.esperarPor(listOf("Reunião nova"))

        agenda.resultado = ResultadoCalendario.ERRO
        assertEquals(ResultadoCalendario.ERRO, editar("Outra"))
        assertEquals(listOf("Reunião nova"), viewModel.eventosGoogle.value.map { it.titulo })

        agenda.resultado = ResultadoCalendario.SUCESSO
        viewModel.excluirEvento(original)
        titulos.esperarPor(emptyList())
    }

    @Test
    fun afazerPodeSerConcluidoEditadoEExcluido() = runBlocking {
        repo.agenda.salvarAfazer(AfazerEntity(data = dia, titulo = "Pagar conta"))
        val viewModel = abrir(AgendaFalsa())
        val vistos = viewModel.afazeres.map { l -> l?.map { Triple(it.data, it.titulo, it.concluido) } }
        suspend fun atual() = repo.agenda.listarAfazeres().first().single()

        viewModel.alternarConcluido(atual(), aoErro = {})
        vistos.esperarPor(listOf(Triple(dia, "Pagar conta", true)))
        viewModel.atualizarAfazer(atual(), "Pagar luz", dia.plusDays(2), aoErro = {}, aoConcluir = {})
        vistos.esperarPor(listOf(Triple(dia.plusDays(2), "Pagar luz", true)))
        viewModel.excluirAfazer(atual(), aoErro = {})
        vistos.esperarPor(emptyList())
    }

    @Test
    fun seOBancoRecusarOAvisoDeErroApareceNoLugarDoDeSucesso() = runBlocking {
        val viewModel = abrir(AgendaFalsa(ResultadoCalendario.ERRO))
        falharAo(app, "INSERT", "afazeres")

        assertEquals(naoSalvou, aoSalvar(viewModel, sincronizar = false))
        assertEquals(naoSalvou, aoSalvar(viewModel, sincronizar = true))
        assertEquals(emptyList<Any>(), afazeres())
    }

    @Test
    fun seOBancoRecusarAEdicaoOAfazerFicaComoEstava() = runBlocking {
        repo.agenda.salvarAfazer(AfazerEntity(data = dia, titulo = "Pagar conta"))
        val afazer = repo.agenda.listarAfazeres().first().single()
        val viewModel = abrir(AgendaFalsa())
        falharAo(app, "UPDATE", "afazeres")

        val aviso = CompletableDeferred<String>()
        viewModel.atualizarAfazer(afazer, "Outro", dia, aoErro = { aviso.complete(it) }, aoConcluir = { aviso.complete("concluiu") })

        assertEquals(naoSalvou, withTimeout(10_000) { aviso.await() })
        assertEquals(listOf(afazer), repo.agenda.listarAfazeres().first())
    }

    private companion object {
        fun evento(id: Long, titulo: String, data: LocalDate) =
            EventoGoogleAgenda(id = id, titulo = titulo, descricao = null, dataInicio = data, horaInicioMillis = 0, horaFimMillis = 0)
    }
}
