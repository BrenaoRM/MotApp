package com.example.financacelular.data.preferencias

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.sync.Mutex
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Preferências da conta do Google Drive, num arquivo à parte (`financacelular_conta.xml`) que fica
 * FORA do backup do Android: se voltassem para um aparelho novo, o app se acharia conectado e o
 * backup das 2h poderia gravar um banco antigo por cima do backup mais novo da nuvem.
 * Ver `res/xml/data_extraction_rules.xml` e `backup_rules.xml`.
 */
object ContaDrive {
    private const val ARQUIVO = "financacelular_conta"
    private const val ARQUIVO_ANTIGO = "financacelular_prefs"

    const val EMAIL = "email_utilizador"
    const val ULTIMA_DATA_BACKUP = "ultima_data_backup"
    /** Contas que perderam a vez mas ainda precisam ter a permissão revogada no Google. */
    const val CONTAS_A_REVOGAR = "contas_a_revogar"
    const val RESTAURO_PENDENTE = "restauro_pendente"
    const val RESTAURO_REVERTIDO = "restauro_revertido"
    /** Até onde o restauro foi (ver [RestauroBanco]). Sem etapa e com [RESTAURO_PENDENTE] = troca feita pela 1.33 ou anterior. */
    const val RESTAURO_ETAPA = "restauro_etapa"
    /** Conta que passa a valer quando o Room abrir o banco restaurado. */
    const val RESTAURO_CONTA = "restauro_conta"
    /** A troca do banco falhou e a tela reiniciou: a mensagem aparece depois. */
    const val RESTAURO_FALHOU = "restauro_falhou"
    /** O SQLite acusou corrupção e o banco foi recriado vazio: nada vai para o Drive sem a pessoa escolher. */
    const val BANCO_CORROMPIDO = "banco_corrompido"
    /** Quem não tem conta conectada já viu o aviso do banco danificado. */
    const val BANCO_CORROMPIDO_AVISADO = "banco_corrompido_avisado"
    private const val MIGRADO = "migrado"

    /**
     * Uma por processo: o backup automático e os fluxos de conta não copiam nem trocam o banco ao mesmo
     * tempo. Ordem das travas: esta, a de [RestauroBanco], a de [AppDatabase]. Não é reentrante.
     */
    val trava = Mutex()

    fun prefs(context: Context): SharedPreferences {
        val app = context.applicationContext
        val conta = app.getSharedPreferences(ARQUIVO, Context.MODE_PRIVATE)
        if (!conta.getBoolean(MIGRADO, false)) {
            // Versões anteriores guardavam e-mail e data no arquivo geral. Só migra se for uma atualização
            // neste aparelho: numa instalação nova (aparelho novo restaurado pelo backup do Android) esses
            // valores vieram de outro aparelho e não podem reconectar a conta sozinhos.
            val antigo = app.getSharedPreferences(ARQUIVO_ANTIGO, Context.MODE_PRIVATE)
            val atualizacao = try {
                val info = app.packageManager.getPackageInfo(app.packageName, 0)
                info.firstInstallTime != info.lastUpdateTime
            } catch (_: Exception) {
                false
            }
            conta.edit(commit = true) {
                if (atualizacao) {
                    antigo.getString(EMAIL, null)?.let { putString(EMAIL, it) }
                    antigo.getString(ULTIMA_DATA_BACKUP, null)?.let { putString(ULTIMA_DATA_BACKUP, it) }
                }
                putBoolean(MIGRADO, true)
            }
            antigo.edit(commit = true) {
                remove(EMAIL)
                remove(ULTIMA_DATA_BACKUP)
            }
        }
        return conta
    }

    /** A data de um backup feito agora, como aparece nas Configurações. */
    fun agoraFormatado(): String = SimpleDateFormat("dd/MM/yyyy 'às' HH:mm", Locale.getDefault()).format(Date())

    fun email(context: Context): String = prefs(context).getString(EMAIL, "") ?: ""
}
