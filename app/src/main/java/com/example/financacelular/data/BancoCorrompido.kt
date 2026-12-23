package com.example.financacelular.data

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import java.io.File
import java.io.IOException

/**
 * Quando o SQLite acusa corrupção, o tratamento padrão apaga o arquivo e o Room cria outro vazio. Aqui o
 * arquivo danificado é guardado antes, e a marca impede que o banco vazio vá sozinho para o Drive.
 */
object BancoCorrompido {
    const val NOME_ARQUIVO = "financa_celular.corrompido.db"
    private const val TAG = "BancoCorrompido"

    fun marcado(context: Context): Boolean =
        ContaDrive.prefs(context).getBoolean(ContaDrive.BANCO_CORROMPIDO, false)

    @Synchronized
    internal fun guardar(context: Context) {
        val banco = context.getDatabasePath(AppDatabase.NOME_ARQUIVO_BANCO)
        val guardado = context.getDatabasePath(NOME_ARQUIVO)
        // Marca ligada = estrago anterior ainda não resolvido: aquela cópia é a que tem os dados da pessoa
        val anteriorSemSolucao = marcado(context) && guardado.exists()
        if (!anteriorSemSolucao && banco.exists()) {
            try {
                copiarOuMover(banco, guardado)
            } catch (e: Exception) {
                Log.e(TAG, "Não foi possível guardar o banco danificado", e)
            }
        }
        ContaDrive.prefs(context).edit(commit = true) { putBoolean(ContaDrive.BANCO_CORROMPIDO, true) }
    }

    private fun copiarOuMover(banco: File, guardado: File) {
        fun auxiliar(arquivo: File, sufixo: String) = File(arquivo.absolutePath + sufixo)
        listOf(guardado, auxiliar(guardado, "-wal"), auxiliar(guardado, "-shm")).forEach { it.delete() }
        try {
            // O arquivo principal por último: se ele existe, a cópia está completa
            auxiliar(banco, "-wal").let { if (it.exists()) copiarInteiro(it, auxiliar(guardado, "-wal")) }
            // O -shm é só um índice do -wal, que o SQLite refaz: sem ele a cópia ainda serve
            auxiliar(banco, "-shm").let { if (it.exists()) runCatching { copiarInteiro(it, auxiliar(guardado, "-shm")) } }
            copiarInteiro(banco, guardado)
        } catch (e: IOException) {
            // Sem espaço para a cópia: mover não ocupa nada, e o arquivo seria apagado logo em seguida
            Log.w(TAG, "Cópia do banco danificado falhou; movendo o arquivo", e)
            auxiliar(banco, "-wal").let { if (it.exists()) it.renameTo(auxiliar(guardado, "-wal")) }
            if (!banco.renameTo(guardado)) throw e
        }
    }

    /** A fábrica padrão do Room, com [guardar] antes do tratamento padrão de corrupção. */
    internal class Fabrica(private val context: Context) : SupportSQLiteOpenHelper.Factory {
        override fun create(configuration: SupportSQLiteOpenHelper.Configuration): SupportSQLiteOpenHelper =
            FrameworkSQLiteOpenHelperFactory().create(
                SupportSQLiteOpenHelper.Configuration.builder(configuration.context)
                    .name(configuration.name)
                    .callback(Guarda(context, configuration.callback))
                    .noBackupDirectory(configuration.useNoBackupDirectory)
                    .allowDataLossOnRecovery(configuration.allowDataLossOnRecovery)
                    .build()
            )
    }

    private class Guarda(
        private val context: Context,
        private val original: SupportSQLiteOpenHelper.Callback
    ) : SupportSQLiteOpenHelper.Callback(original.version) {
        override fun onConfigure(db: SupportSQLiteDatabase) = original.onConfigure(db)
        override fun onCreate(db: SupportSQLiteDatabase) = original.onCreate(db)
        override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) =
            original.onUpgrade(db, oldVersion, newVersion)
        override fun onDowngrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) =
            original.onDowngrade(db, oldVersion, newVersion)
        override fun onOpen(db: SupportSQLiteDatabase) = original.onOpen(db)
        override fun onCorruption(db: SupportSQLiteDatabase) {
            guardar(context)
            original.onCorruption(db)
        }
    }
}

/** Copia para um nome temporário e só então renomeia: [destino] nunca fica com uma cópia pela metade. */
internal fun copiarInteiro(origem: File, destino: File) {
    val parcial = File(destino.absolutePath + ".tmp")
    try {
        parcial.outputStream().use { saida ->
            origem.inputStream().use { it.copyTo(saida) }
            saida.fd.sync()
        }
        if (!parcial.renameTo(destino)) throw IOException("Não foi possível renomear a cópia")
    } finally {
        parcial.delete()
    }
}
