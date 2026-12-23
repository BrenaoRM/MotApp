package com.example.financacelular.data.preferencias

import android.content.SharedPreferences

/** Quais bancos a pessoa ligou em Configurações. */
object BancosAtivos {
    private const val CHAVE_ATIVOS = "deteccao_bancos_ativos"

    fun ativados(prefs: SharedPreferences): Set<String> =
        prefs.getStringSet(CHAVE_ATIVOS, emptySet()).orEmpty().toSet()

    fun definirAtivo(prefs: SharedPreferences, pacote: String, ativo: Boolean) {
        val novos = if (ativo) ativados(prefs) + pacote else ativados(prefs) - pacote
        prefs.edit().putStringSet(CHAVE_ATIVOS, novos).apply()
    }
}
