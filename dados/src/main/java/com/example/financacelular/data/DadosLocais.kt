package com.example.financacelular.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * O banco existe desde a primeira abertura; "tem dados" é qualquer tabela do usuário com linhas.
 * `categorias` fica de fora porque o app semeia as padrão sozinho.
 */
suspend fun temDadosLocais(context: Context): Boolean = withContext(Dispatchers.IO) {
    if (!AppDatabase.existe(context)) return@withContext false
    try {
        val db = AppDatabase.getInstance(context).openHelper.readableDatabase
        val tabelas = db.query(
            "SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' " +
                "AND name NOT IN ('android_metadata', 'room_master_table', 'categorias')"
        ).use { c -> generateSequence { if (c.moveToNext()) c.getString(0) else null }.toList() }
        tabelas.any { tabela ->
            db.query("SELECT COUNT(*) FROM `$tabela`").use { it.moveToFirst() && it.getInt(0) > 0 }
        }
    } catch (_: Exception) {
        true // na dúvida, pergunta em vez de sobrescrever
    }
}
