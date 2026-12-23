package com.example.financacelular.data

import android.content.Context
import com.example.financacelular.dominio.importacao.ModeloDeExtrato

/** Abre uma vez só o classificador de lançamentos que vem no app (3 MB). */
object ClassificadorDoApp {
    private const val ASSET = "ia/extrato/modelo_extrato.json"
    @Volatile private var instancia: ModeloDeExtrato? = null

    fun abrir(context: Context): ModeloDeExtrato =
        instancia ?: synchronized(this) {
            instancia ?: ModeloDeExtrato(
                context.applicationContext.assets.open(ASSET).use { String(it.readBytes(), Charsets.UTF_8) },
            ).also { instancia = it }
        }
}
