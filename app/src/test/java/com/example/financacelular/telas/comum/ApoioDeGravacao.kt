package com.example.financacelular.telas.comum

import android.app.Application
import com.example.financacelular.data.AppDatabase
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout

private const val LIMITE_MS = 10_000L

/** Faz o banco de verdade recusar a [operacao] (INSERT, UPDATE ou DELETE) na [tabela], até [pararDeFalhar]. */
internal fun falharAo(app: Application, operacao: String, tabela: String) {
    AppDatabase.getInstance(app).openHelper.writableDatabase.execSQL(
        "CREATE TRIGGER falha_de_teste BEFORE $operacao ON $tabela BEGIN SELECT RAISE(ABORT, 'falha de teste'); END"
    )
}

internal fun pararDeFalhar(app: Application) {
    AppDatabase.getInstance(app).openHelper.writableDatabase.execSQL("DROP TRIGGER falha_de_teste")
}

/** Roda uma ação de tela e devolve o aviso que ela mostraria: o texto do erro ou "concluiu". */
internal suspend fun avisoDe(acao: (aoErro: (String) -> Unit, aoConcluir: () -> Unit) -> Unit): String {
    val aviso = CompletableDeferred<String>()
    acao({ aviso.complete(it) }, { aviso.complete("concluiu") })
    return try {
        withTimeout(LIMITE_MS) { aviso.await() }
    } catch (_: TimeoutCancellationException) {
        "nenhum aviso"
    }
}
