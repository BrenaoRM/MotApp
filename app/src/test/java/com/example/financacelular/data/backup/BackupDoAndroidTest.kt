package com.example.financacelular.data.backup

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.financacelular.R
import com.example.financacelular.data.AppDatabase
import com.example.financacelular.data.BancoCorrompido
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.xmlpull.v1.XmlPullParser

/** O que fica fora do backup do Android: conta, modelo da IA (passa do limite de 25 MB) e cópias do banco. */
@RunWith(AndroidJUnit4::class)
class BackupDoAndroidTest {
    private val fora = setOf(
        "sharedpref:financacelular_conta.xml",
        "sharedpref:ia_avancada.xml",
        "file:ia/",
        "database:${AppDatabase.NOME_ARQUIVO_BANCO}.bak",
        "database:${AppDatabase.NOME_ARQUIVO_BANCO}.novo"
    ) + listOf(BancoCorrompido.NOME_ARQUIVO, BancoCorrompido.NOME_ARQUIVO_SEGUINTE)
        .flatMap { listOf("database:$it", "database:$it-wal", "database:$it-shm") }

    /** Seção (elemento pai) -> exclusões. */
    private fun exclusoes(recurso: Int): Map<String, Set<String>> {
        val xml = ApplicationProvider.getApplicationContext<Application>().resources.getXml(recurso)
        val secoes = mutableMapOf<String, MutableSet<String>>()
        var pai = ""
        while (xml.next() != XmlPullParser.END_DOCUMENT) {
            if (xml.eventType != XmlPullParser.START_TAG) continue
            if (xml.name == "exclude") {
                secoes.getOrPut(pai) { mutableSetOf() } +=
                    "${xml.getAttributeValue(null, "domain")}:${xml.getAttributeValue(null, "path")}"
            } else {
                pai = xml.name
            }
        }
        return secoes
    }

    @Test
    fun regrasAntigasExcluemTudo() {
        assertEquals(mapOf("full-backup-content" to fora), exclusoes(R.xml.backup_rules))
    }

    @Test
    fun nuvemETransferenciaExcluemTudo() {
        assertEquals(mapOf("cloud-backup" to fora, "device-transfer" to fora), exclusoes(R.xml.data_extraction_rules))
    }
}
