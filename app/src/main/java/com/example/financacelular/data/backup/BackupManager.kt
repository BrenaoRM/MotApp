package com.example.financacelular.data.backup

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import com.example.financacelular.data.AppDatabase
import com.example.financacelular.data.BancoCorrompido
import com.example.financacelular.data.preferencias.ContaDrive
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

object BackupManager {
    const val PREFIXO_ENVIO = "backup_envio_"
    const val PREFIXO_NUVEM = "backup_nuvem_"

    /** Temporários criados por este processo: quem criou é quem apaga. */
    private val emUso = mutableSetOf<String>()

    fun novoTemporario(context: Context, prefixo: String): File = synchronized(emUso) {
        File.createTempFile(prefixo, ".db", context.cacheDir).also { emUso += it.name }
    }

    /** Ao abrir o app: apaga as cópias completas do banco que um processo encerrado no meio deixou no cache. */
    fun limparTemporariosEsquecidos(context: Context) = synchronized(emUso) {
        context.cacheDir.listFiles().orEmpty()
            .filter { it.name.startsWith(PREFIXO_ENVIO) || it.name.startsWith(PREFIXO_NUVEM) }
            // Pelo começo do nome, para não tirar o -journal ou -wal de um arquivo aberto
            .filter { arquivo -> emUso.none { arquivo.name.startsWith(it) } }
            .forEach { it.delete() }
    }

    sealed interface Envio {
        class Pronto(val copia: File) : Envio
        /** O banco foi recriado depois de um estrago: a pessoa precisa escolher qual backup manter. */
        data object BancoCorrompido : Envio
        /** A conta conectada não é mais a pedida, ou há um restauro a concluir. */
        data object ContaMudou : Envio
        data object Falhou : Envio
    }

    /**
     * Cópia do banco para enviar ao Drive, tirada com a trava dos fluxos de conta: o banco copiado é o que
     * combina com [conta], a conectada agora. [aceitaCorrompido]: a pessoa já escolheu manter estes dados.
     */
    suspend fun prepararEnvio(context: Context, conta: String, aceitaCorrompido: Boolean = false): Envio =
        ContaDrive.trava.withLock {
            if (RestauroBanco.temPendente(context) || ContaDrive.email(context) != conta) return@withLock Envio.ContaMudou
            if (!aceitaCorrompido && BancoCorrompido.marcado(context)) return@withLock Envio.BancoCorrompido
            val copia = exportarBaseDeDadosParaFicheiro(context)
            // De novo: a exportação pode ter sido a primeira a abrir o arquivo danificado
            if (!aceitaCorrompido && BancoCorrompido.marcado(context)) {
                copia?.delete()
                return@withLock Envio.BancoCorrompido
            }
            if (copia == null) Envio.Falhou else Envio.Pronto(copia)
        }

    /**
     * Copia o banco para um arquivo temporário em cacheDir (um por chamada; quem enviar apaga depois).
     * Só devolve o arquivo se o WAL foi todo para o arquivo principal e a cópia passa no quick_check:
     * um export incompleto nunca deve substituir um backup bom no Drive. Null = não foi possível.
     */
    private suspend fun exportarBaseDeDadosParaFicheiro(context: Context): File? = withContext(Dispatchers.IO) {
        var copia: File? = null
        try {
            val dbFile = context.getDatabasePath(AppDatabase.NOME_ARQUIVO_BANCO)
            val arquivoReal = if (dbFile.exists()) {
                if (!consolidarWal(context)) return@withContext null
                dbFile
            } else {
                // Banco com outro nome (instalações antigas): o checkpoint é por conexão própria
                val dbDir = File(context.applicationInfo.dataDir, "databases")
                dbDir.listFiles()?.find {
                    it.name.contains("financa") &&
                            // As cópias do banco atual (.bak, .novo, corrompido) nunca são o backup
                            !it.name.startsWith("financa_celular.") &&
                            !it.name.endsWith("-journal") &&
                            !it.name.endsWith("-wal") &&
                            !it.name.endsWith("-shm")
                }?.also { checkpointPorConexaoPropria(it.absolutePath) }
            }
            if (arquivoReal == null || !arquivoReal.exists()) return@withContext null

            copia = novoTemporario(context, PREFIXO_ENVIO)
            if (arquivoReal == dbFile) {
                copiarSemEscritas(context, arquivoReal, copia)
            } else {
                arquivoReal.copyTo(copia, overwrite = true)
            }

            if (!RestauroBanco.integro(copia)) {
                copia.delete()
                return@withContext null
            }
            copia
        } catch (e: CancellationException) {
            copia?.delete()
            throw e
        } catch (e: Exception) {
            Log.e("BackupManager", "Falha ao exportar o banco", e)
            copia?.delete()
            null
        }
    }

    /**
     * Copia com uma transação de escrita aberta na conexão do Room: nenhum commit (nem o checkpoint
     * automático que ele dispara) mexe no arquivo principal no meio da cópia.
     */
    private fun copiarSemEscritas(context: Context, origem: File, destino: File) {
        val db = AppDatabase.getInstance(context).openHelper.writableDatabase
        db.beginTransaction()
        try {
            origem.copyTo(destino, overwrite = true)
        } finally {
            db.endTransaction()
        }
    }

    /** Checkpoint TRUNCATE pela conexão do Room; com leitores ativos pode vir ocupado, então tenta algumas vezes. */
    private suspend fun consolidarWal(context: Context): Boolean {
        val db = AppDatabase.getInstance(context).openHelper.writableDatabase
        repeat(5) {
            val ocupado = db.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() && it.getInt(0) != 0 }
            if (!ocupado) return true
            delay(300)
        }
        return false
    }

    private fun checkpointPorConexaoPropria(caminhoDb: String) {
        try {
            val db = SQLiteDatabase.openDatabase(caminhoDb, null, SQLiteDatabase.OPEN_READWRITE)
            db.rawQuery("PRAGMA wal_checkpoint(TRUNCATE);", null).use { it.moveToFirst() }
            db.close()
        } catch (e: Exception) {
            Log.w("BackupManager", "Falha no checkpoint do WAL", e)
        }
    }
}
