package com.example.financacelular.data.backup

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.database.sqlite.SQLiteDatabase
import android.util.Log
import androidx.core.content.edit
import com.example.financacelular.data.AppDatabase
import com.example.financacelular.data.copiarInteiro
import com.example.financacelular.data.preferencias.ContaDrive
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile

/**
 * Troca do banco local por um backup baixado, sem deixar o app sem dados:
 * valida o arquivo antes, troca com a trava do banco (ninguém recria o banco no meio) e guarda o
 * banco anterior em `.bak` até o Room conseguir abrir o restaurado ([concluirPendente]).
 *
 * O processo pode morrer em qualquer ponto. A ordem é: 1) o backup vira `.novo`, completo, ao lado do banco;
 * 2) a marca, a etapa e a conta de destino são gravadas juntas; 3) banco -> `.bak`; 4) `.novo` -> banco. Assim,
 * com a marca, `.novo` ainda ali quer dizer que a troca não terminou, e um `.bak` é sempre o banco anterior inteiro.
 */
object RestauroBanco {
    /** [reabreATela]: a troca fechou o banco, e as telas abertas continuariam presas a ele. */
    enum class Resultado(val reabreATela: Boolean) { OK(true), INVALIDO(false), FALHOU(true) }

    private const val ETAPA_TROCANDO = "trocando"
    /** Como [ETAPA_TROCANDO], mas não havia banco para guardar em `.bak`. */
    private const val ETAPA_SEM_ANTERIOR = "trocando_sem_anterior"
    /** O banco restaurado não abriu: falta devolver o anterior e desconectar a conta. */
    private const val ETAPA_RECUSADO = "recusado"
    /** O restaurado já vale: falta só apagar o `.bak`. */
    private const val ETAPA_CONCLUIDO = "concluido"

    /** A versão 8 é a mais antiga com migração do Room até a atual. */
    private const val TAG = "RestauroBanco"
    private const val VERSAO_MINIMA = 8
    private const val ID_MASTER_ROOM = 42

    /**
     * [conta]: a que passa a valer com o banco restaurado (null = a conectada continua).
     * Trava própria: restaurar e concluirPendente (MainActivity e worker) não rodam ao mesmo tempo. A ordem é sempre
     * esta trava, depois a do banco.
     */
    @Synchronized
    fun restaurar(context: Context, baixado: File, conta: String? = null): Resultado {
        try {
            // Restauro anterior que ainda não foi concluído: o `.bak` dele não pode ser reaproveitado
            concluirPendente(context)
            if (temPendente(context)) return Resultado.FALHOU
            if (!validar(context, baixado)) return Resultado.INVALIDO
            return if (substituir(context, baixado, conta)) Resultado.OK else Resultado.FALHOU
        } finally {
            if (baixado.exists()) baixado.delete()
            apagarAuxiliares(baixado)
        }
    }

    /** O arquivo é um SQLite íntegro, de uma versão que o app consegue migrar e com o mesmo schema. */
    private fun validar(context: Context, arquivo: File): Boolean = try {
        // Banco local corrompido não pode impedir o restauro (é quando ele mais faz falta): sem ele, não
        // compara o schema; se o Room recusar o restaurado, concluirPendente devolve o anterior
        val local = try {
            AppDatabase.getInstance(context).openHelper.readableDatabase
        } catch (e: Exception) {
            Log.w(TAG, "Banco local não abriu; validando o backup só pela versão", e)
            null
        }
        // Cópia temporária nossa: abre em leitura e escrita porque SQLite antigo não abre WAL só para leitura
        SQLiteDatabase.openDatabase(arquivo.absolutePath, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            val versao = db.version
            val integro = db.rawQuery("PRAGMA quick_check", null).use { it.moveToFirst() && it.getString(0) == "ok" }
            integro && versao in VERSAO_MINIMA..AppDatabase.VERSAO &&
                (versao != AppDatabase.VERSAO || local == null || mesmoSchema(local, db))
        }
    } catch (e: Exception) {
        Log.e(TAG, "Backup baixado não passou na validação", e)
        false
    }

    /** Na mesma versão o Room recusa um banco de schema diferente (por exemplo, de um build de desenvolvimento). */
    private fun mesmoSchema(local: androidx.sqlite.db.SupportSQLiteDatabase, baixado: SQLiteDatabase): Boolean {
        val hashLocal = local.query("SELECT identity_hash FROM room_master_table WHERE id = $ID_MASTER_ROOM")
            .use { if (it.moveToFirst()) it.getString(0) else null }
        val hashBaixado = baixado.rawQuery("SELECT identity_hash FROM room_master_table WHERE id = $ID_MASTER_ROOM", null)
            .use { if (it.moveToFirst()) it.getString(0) else null }
        return hashLocal != null && hashLocal == hashBaixado
    }

    /** Um quick_check do arquivo que vai para o Drive: um export ruim nunca deve substituir um backup bom. */
    fun integro(arquivo: File): Boolean = try {
        passaNoQuickCheck(arquivo)
    } finally {
        apagarAuxiliares(arquivo)
    }

    /** Só confere: o tratamento padrão de corrupção apagaria o arquivo. */
    private fun passaNoQuickCheck(arquivo: File): Boolean = try {
        SQLiteDatabase.openDatabase(arquivo.absolutePath, null, SQLiteDatabase.OPEN_READWRITE) { }.use { db ->
            db.rawQuery("PRAGMA quick_check", null).use { it.moveToFirst() && it.getString(0) == "ok" }
        }
    } catch (e: Exception) {
        Log.e(TAG, "Falha ao verificar a integridade do backup", e)
        false
    }

    private class Arquivos(context: Context) {
        val banco: File = context.getDatabasePath(AppDatabase.NOME_ARQUIVO_BANCO)
        val anterior = File(banco.absolutePath + ".bak")
        val novo = File(banco.absolutePath + ".novo")
    }

    @SuppressLint("UseKtx") // o resultado do commit importa: sem a marca no disco, nenhum arquivo é tocado
    private fun substituir(context: Context, baixado: File, conta: String?): Boolean {
        val prefs = ContaDrive.prefs(context)
        val arquivos = Arquivos(context)
        return AppDatabase.comBancoFechado {
            try {
                arquivos.banco.parentFile?.mkdirs()
                arquivos.novo.delete()
                mover(baixado, arquivos.novo)
                RandomAccessFile(arquivos.novo, "rw").use { it.fd.sync() }
                if (arquivos.anterior.exists() && !arquivos.anterior.delete()) throw IOException("Sobra de .bak não saiu")
                val marcou = prefs.edit()
                    .putBoolean(ContaDrive.RESTAURO_PENDENTE, true)
                    .putString(ContaDrive.RESTAURO_ETAPA, if (arquivos.banco.exists()) ETAPA_TROCANDO else ETAPA_SEM_ANTERIOR)
                    .putString(ContaDrive.RESTAURO_CONTA, conta)
                    .commit()
                if (!marcou) throw IOException("A marca do restauro não foi gravada")
                if (arquivos.banco.exists()) mover(arquivos.banco, arquivos.anterior)
                // O WAL/SHM eram do banco antigo (consolidados no fechamento); não podem ficar ao lado do novo
                apagarAuxiliares(arquivos.banco)
                mover(arquivos.novo, arquivos.banco)
                // De novo: uma gravação atrasada pode ter reaberto o arquivo no meio da troca
                apagarAuxiliares(arquivos.banco)
                true
            } catch (e: Exception) {
                Log.e(TAG, "Falha ao trocar o banco pelo restaurado", e)
                try {
                    if (temPendente(context)) desfazerTroca(prefs, arquivos) else arquivos.novo.delete()
                } catch (e2: Exception) {
                    // A marca continua: concluirPendente tenta de novo quando a tela reabrir
                    Log.e(TAG, "Falha ao desfazer a troca", e2)
                }
                false
            }
        }
    }

    /** Se não der para renomear, copia inteiro antes de apagar a origem. */
    private fun mover(origem: File, destino: File) {
        if (origem.renameTo(destino)) return
        copiarInteiro(origem, destino)
        origem.delete()
    }

    private fun devolverAnterior(arquivos: Arquivos) {
        if (!arquivos.anterior.exists()) return
        if (arquivos.banco.exists()) {
            // Auxiliares antes do banco: um -wal que sobrasse seria aplicado sobre o anterior
            apagarAuxiliares(arquivos.banco)
            arquivos.banco.delete()
        }
        mover(arquivos.anterior, arquivos.banco)
    }

    /** A troca parou no meio: os dados e a conta de antes continuam valendo. */
    private fun desfazerTroca(prefs: SharedPreferences, arquivos: Arquivos) {
        devolverAnterior(arquivos)
        arquivos.novo.delete()
        prefs.edit(commit = true) { limparMarca() }
    }

    private fun SharedPreferences.Editor.limparMarca() {
        putBoolean(ContaDrive.RESTAURO_PENDENTE, false)
        remove(ContaDrive.RESTAURO_ETAPA)
        remove(ContaDrive.RESTAURO_CONTA)
    }

    /**
     * O banco foi trocado e a tela aberta ainda usa o antigo, já fechado: o que ela gravasse se perderia. O Android
     * pode recusar o reinício pedido com o app em segundo plano; aí quem reabre é a MainActivity, ao voltar.
     */
    @Volatile
    var telaPrecisaReabrir = false

    /** Leitura barata (só as preferências): diz se [concluirPendente] tem trabalho a fazer. */
    fun temPendente(context: Context): Boolean =
        ContaDrive.prefs(context).getBoolean(ContaDrive.RESTAURO_PENDENTE, false)

    /**
     * Chamado ao abrir o app e pelo worker: decide pelo que ficou no aparelho. Troca parada no meio, o banco
     * anterior volta e nada muda; troca feita, o Room abre agora, a conta de destino passa a valer e o `.bak` é
     * apagado; o Room recusa, o banco anterior volta e a conta é desconectada (o app não trava em loop).
     */
    @Synchronized
    fun concluirPendente(context: Context) {
        val prefs = ContaDrive.prefs(context)
        val arquivos = Arquivos(context)
        try {
            // Lido dentro da trava: quem chegar depois (MainActivity e worker) já encontra a marca limpa
            if (!prefs.getBoolean(ContaDrive.RESTAURO_PENDENTE, false)) {
                apagarSobras(prefs, arquivos)
                return
            }
            // Sem etapa: marca da 1.33 ou anterior, gravada depois da troca. Só fica sem banco se parou ao desfazer
            val etapa = prefs.getString(ContaDrive.RESTAURO_ETAPA, null)
            val desfazendo = etapa == ETAPA_RECUSADO ||
                (etapa == null && !arquivos.banco.exists() && arquivos.anterior.exists())
            val trocou = arquivos.banco.exists() && !arquivos.novo.exists() &&
                (arquivos.anterior.exists() || etapa != ETAPA_TROCANDO)
            when {
                desfazendo -> recusar(prefs, arquivos)
                !trocou -> AppDatabase.comBancoFechado { desfazerTroca(prefs, arquivos) }
                abreNoRoom(context, arquivos.banco) -> {
                    adotarContaDoRestauro(prefs)
                    apagarSobras(prefs, arquivos)
                }
                else -> recusar(prefs, arquivos)
            }
        } catch (e: Exception) {
            // Armazenamento cheio, por exemplo: a marca continua e a próxima abertura tenta de novo
            Log.e(TAG, "Não foi possível concluir o restauro agora", e)
        }
    }

    /** O quick_check vem antes porque o Room não recusa um arquivo danificado: ele o troca por um banco vazio. */
    private fun abreNoRoom(context: Context, banco: File): Boolean = passaNoQuickCheck(banco) && try {
        AppDatabase.getInstance(context).openHelper.writableDatabase
        true
    } catch (e: Exception) {
        Log.e(TAG, "Room não abriu o banco restaurado; voltando ao anterior", e)
        false
    }

    /** O banco restaurado vale: a conta dele entra no mesmo commit que encerra o restauro. */
    private fun adotarContaDoRestauro(prefs: SharedPreferences) {
        val conta = prefs.getString(ContaDrive.RESTAURO_CONTA, null).orEmpty()
        val anterior = prefs.getString(ContaDrive.EMAIL, null).orEmpty()
        prefs.edit(commit = true) {
            limparMarca()
            putString(ContaDrive.RESTAURO_ETAPA, ETAPA_CONCLUIDO)
            remove(ContaDrive.BANCO_CORROMPIDO)
            if (conta.isNotBlank()) {
                val pendentes = prefs.getStringSet(ContaDrive.CONTAS_A_REVOGAR, emptySet()).orEmpty().toMutableSet()
                pendentes.remove(conta)
                if (anterior.isNotBlank() && !anterior.equals(conta, ignoreCase = true)) pendentes.add(anterior)
                putString(ContaDrive.EMAIL, conta)
                putString(ContaDrive.ULTIMA_DATA_BACKUP, ContaDrive.agoraFormatado())
                putStringSet(ContaDrive.CONTAS_A_REVOGAR, pendentes)
            }
        }
    }

    @SuppressLint("UseKtx") // o resultado do commit importa
    private fun apagarSobras(prefs: SharedPreferences, arquivos: Arquivos) {
        // Sem marca, um `.novo` é de um restauro que parou antes de começar a troca
        arquivos.novo.delete()
        if (prefs.getString(ContaDrive.RESTAURO_ETAPA, null) != ETAPA_CONCLUIDO) return
        // O `.bak` só pode sair com o fim do restauro no disco (repete a gravação, se a primeira falhou)
        if (!prefs.edit().putString(ContaDrive.RESTAURO_ETAPA, ETAPA_CONCLUIDO).commit()) return
        arquivos.anterior.delete()
        prefs.edit(commit = true) { remove(ContaDrive.RESTAURO_ETAPA) }
    }

    /** A etapa vem antes dos arquivos: se parar no meio, a próxima abertura ainda sabe que tem de desconectar. */
    private fun recusar(prefs: SharedPreferences, arquivos: Arquivos) {
        prefs.edit(commit = true) { putString(ContaDrive.RESTAURO_ETAPA, ETAPA_RECUSADO) }
        AppDatabase.comBancoFechado {
            devolverAnterior(arquivos)
            arquivos.novo.delete()
            desconectarContaDoRestauro(prefs)
        }
    }

    /**
     * Com o banco anterior de volta, a conta que o restauro ia adotar não combina com ele: desconecta (e
     * deixa as permissões para serem revogadas) em vez de o worker das 2h gravar os dados antigos no
     * Drive dessa conta.
     */
    private fun desconectarContaDoRestauro(prefs: SharedPreferences) {
        val pendentes = prefs.getStringSet(ContaDrive.CONTAS_A_REVOGAR, emptySet()).orEmpty().toMutableSet()
        listOf(ContaDrive.EMAIL, ContaDrive.RESTAURO_CONTA)
            .mapNotNull { prefs.getString(it, null) }
            .filterTo(pendentes) { it.isNotBlank() }
        prefs.edit(commit = true) {
            limparMarca()
            remove(ContaDrive.EMAIL)
            remove(ContaDrive.ULTIMA_DATA_BACKUP)
            putStringSet(ContaDrive.CONTAS_A_REVOGAR, pendentes)
            putBoolean(ContaDrive.RESTAURO_REVERTIDO, true)
        }
    }

    private fun apagarAuxiliares(db: File) {
        File(db.absolutePath + "-wal").delete()
        File(db.absolutePath + "-shm").delete()
        File(db.absolutePath + "-journal").delete()
    }
}
