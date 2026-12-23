package com.example.financacelular.data.backup

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class TemporariosDoBackupTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun apagaOsEsquecidosEDeixaOsEmUsoEOResto() {
        val esquecidos = listOf("backup_envio_123.db", "backup_nuvem_456.db", "backup_nuvem_456.db-journal")
            .map { File(app.cacheDir, it).apply { writeText("x") } }
        val outro = File(app.cacheDir, "atualizacao.apk").apply { writeText("x") }
        val enviando = BackupManager.novoTemporario(app, BackupManager.PREFIXO_ENVIO)
        val baixando = BackupManager.novoTemporario(app, BackupManager.PREFIXO_NUVEM)

        BackupManager.limparTemporariosEsquecidos(app)

        esquecidos.forEach { assertFalse(it.name, it.exists()) }
        assertTrue(outro.exists())
        assertTrue(enviando.exists())
        assertTrue(baixando.exists())
        listOf(outro, enviando, baixando).forEach { it.delete() }
    }
}
