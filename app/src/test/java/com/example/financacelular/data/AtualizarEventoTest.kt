package com.example.financacelular.data

import android.Manifest
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.provider.CalendarContract
import androidx.test.core.app.ApplicationProvider
import com.example.financacelular.data.agenda.CalendarService
import com.example.financacelular.dominio.modelo.EventoGoogleAgenda
import com.example.financacelular.dominio.modelo.ResultadoCalendario
import com.example.financacelular.dominio.regras.HorarioDoEvento
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** O que chega ao Google Agenda ao salvar um evento de 10/12 14:00 a 12/12 16:00. */
@RunWith(RobolectricTestRunner::class)
class AtualizarEventoTest {
    /** Agenda falsa: só guarda o que foi gravado. */
    class AgendaFalsa : ContentProvider() {
        override fun onCreate() = true
        override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?): Int {
            gravado = values
            return 1
        }
        override fun query(uri: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?): Cursor? = null
        override fun getType(uri: Uri): String? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, s: String?, a: Array<String>?) = 0
    }

    private companion object {
        var gravado: ContentValues? = null
    }

    private val app: Application = ApplicationProvider.getApplicationContext()
    private val inicio = LocalDateTime.of(2026, 12, 10, 14, 0)
    private val fim = LocalDateTime.of(2026, 12, 12, 16, 0)
    private val horario = HorarioDoEvento.entre(inicio, fim)
    private fun LocalDateTime.millis() = atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Before fun abrirAgenda() {
        gravado = null
        shadowOf(app).grantPermissions(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
        Robolectric.setupContentProvider(AgendaFalsa::class.java, CalendarContract.AUTHORITY)
    }

    private fun salvar(data: LocalDate, hora: LocalTime, novoFim: LocalDateTime?): Pair<Long, Long> {
        val evento = EventoGoogleAgenda(1, "Viagem", null, inicio.toLocalDate(), inicio.millis(), fim.millis())
        assertEquals(
            ResultadoCalendario.SUCESSO,
            CalendarService.atualizarEvento(app, evento, "Viagem", null, data, hora, diaInteiro = false, fim = novoFim),
        )
        val v = gravado!!
        return v.getAsLong(CalendarContract.Events.DTSTART) to v.getAsLong(CalendarContract.Events.DTEND)
    }

    @Test fun novoInicioGravaOFimDoisDiasDepois() {
        val novo = horario.comInicio(LocalTime.of(15, 0))
        assertEquals(
            LocalDateTime.of(2026, 12, 10, 15, 0).millis() to LocalDateTime.of(2026, 12, 12, 17, 0).millis(),
            salvar(inicio.toLocalDate(), novo.inicio, novo.fimEm(inicio.toLocalDate())),
        )
    }

    @Test fun soADataMudouMantemADuracaoNaViradaDoAno() = assertEquals(
        LocalDateTime.of(2026, 12, 31, 14, 0).millis() to LocalDateTime.of(2027, 1, 2, 16, 0).millis(),
        salvar(LocalDate.of(2026, 12, 31), LocalTime.of(14, 0), null),
    )
}
