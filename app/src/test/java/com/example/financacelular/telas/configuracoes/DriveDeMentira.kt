package com.example.financacelular.telas.configuracoes

import android.app.Activity
import android.content.Context
import android.content.Intent
import com.example.financacelular.data.backup.AcessoDrive
import com.example.financacelular.data.backup.AutorizacaoDrive
import com.example.financacelular.data.backup.BackupNaNuvem
import com.example.financacelular.data.backup.GoogleDriveService.ResultadoDownload
import java.io.File

/** O Google sem rede. O token diz de que conta é, para o teste ver para onde os dados foram. */
internal class AutorizacaoDeMentira : AutorizacaoDrive {
    var aoPedir: suspend (String) -> AcessoDrive = { AcessoDrive("token de $it", email = it) }
    var aoLerConsentimento: () -> AcessoDrive = { error("sem consentimento") }
    var revoga = true
    var retirada = false
    val revogadas = mutableListOf<String>()

    override suspend fun pedir(context: Context, conta: String) = aoPedir(conta)
    override fun lerConsentimento(activity: Activity, dados: Intent) = aoLerConsentimento()
    override suspend fun jaRetirada(conta: String) = retirada
    override suspend fun revogar(conta: String): Boolean {
        if (revoga) revogadas += conta
        return revoga
    }
}

internal class NuvemDeMentira : BackupNaNuvem {
    /** Conteúdo do backup que já está no Drive; null = a conta não tem backup. */
    var backup: ByteArray? = null
    var aoEnviar: suspend () -> Boolean = { true }
    /** Tokens dos envios que terminaram. */
    val enviados = mutableListOf<String>()

    override suspend fun uploadBackup(tokenAcesso: String, arquivoDb: File): Boolean {
        check(arquivoDb.length() > 0) { "cópia vazia" }
        return aoEnviar().also { if (it) enviados += tokenAcesso }
    }

    override suspend fun baixarBackup(tokenAcesso: String, ficheiroDestino: File): ResultadoDownload {
        ficheiroDestino.writeBytes(backup ?: return ResultadoDownload.SEM_BACKUP)
        return ResultadoDownload.BAIXADO
    }

    override suspend fun emailDoToken(tokenAcesso: String): String? = null
}

internal class LoginDeMentira(var resultado: ResultadoLogin = ResultadoLogin.Cancelado) : LoginGoogle {
    override suspend fun escolherConta(activity: Activity) = resultado
    override suspend fun esquecer() = Unit
}
