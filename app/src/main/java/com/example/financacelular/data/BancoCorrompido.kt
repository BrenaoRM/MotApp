package com.example.financacelular.data

import android.annotation.SuppressLint
import android.content.Context
import android.util.Log
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import com.example.financacelular.data.preferencias.ContaDrive
import java.io.File
import java.io.IOException

/**
 * Quando o SQLite acusa corrupção, o tratamento padrão apaga o arquivo e o Room cria outro vazio. Aqui o
 * arquivo danificado é guardado antes, e a marca impede que o banco vazio vá sozinho para o Drive.
 */
object BancoCorrompido {
    const val NOME_ARQUIVO = "financa_celular.corrompido.db"
    /** Estrago com o anterior ainda sem solução: os lançamentos feitos no intervalo não estão em nenhum backup. */
    const val NOME_ARQUIVO_SEGUINTE = "financa_celular.corrompido2.db"
    private const val TAG = "BancoCorrompido"

    fun marcado(context: Context): Boolean =
        ContaDrive.prefs(context).getBoolean(ContaDrive.BANCO_CORROMPIDO, false)

    @Synchronized
    internal fun guardar(context: Context) {
        val banco = context.getDatabasePath(AppDatabase.NOME_ARQUIVO_BANCO)
        val primeiro = context.getDatabasePath(NOME_ARQUIVO)
        // Marca ligada = estrago anterior ainda não resolvido: aquela cópia fica, e esta vai para outro arquivo
        val anteriorSemSolucao = marcado(context) && primeiro.exists()
        // Antes de tocar no arquivo: parado no meio e sem a marca, o banco vazio iria sozinho para o Drive
        val marcou = marcar(context)
        if (banco.exists()) {
            try {
                copiarOuMover(banco, if (anteriorSemSolucao) context.getDatabasePath(NOME_ARQUIVO_SEGUINTE) else primeiro)
            } catch (e: Exception) {
                Log.e(TAG, "Não foi possível guardar o banco danificado", e)
            }
        }
        if (!marcou) marcar(context)
    }

    @SuppressLint("UseKtx") // o resultado do commit importa
    private fun marcar(context: Context): Boolean = ContaDrive.prefs(context).edit()
        .putBoolean(ContaDrive.BANCO_CORROMPIDO, true)
        .remove(ContaDrive.BANCO_CORROMPIDO_AVISADO)
        .commit()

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
