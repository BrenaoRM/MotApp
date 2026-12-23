package com.example.financacelular.permissoes

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat

internal fun acessoAsNotificacoesLiberado(context: Context): Boolean =
    NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

/** "Exibir sobre outros apps": liberação do Android que deixa o popup de transação aparecer por cima de outros apps. */
internal fun popupSobreOutrosAppsLiberado(context: Context): Boolean = Settings.canDrawOverlays(context)

/** Sem a economia de bateria o sistema não derruba o leitor de notificações. Um toque num diálogo do sistema. */
@SuppressLint("BatteryLife")
internal fun pedirExcecaoDeBateria(context: Context) {
    val energia = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    if (energia.isIgnoringBatteryOptimizations(context.packageName)) return
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}"))
        )
    }
}

internal tailrec fun Context.encontrarActivity(): Activity = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.encontrarActivity()
    else -> throw IllegalStateException("Nenhuma Activity encontrada no contexto")
}
