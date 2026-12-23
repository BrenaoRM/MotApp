package com.example.financacelular.data.backup

import android.content.Context
import androidx.core.content.edit
import com.example.financacelular.data.preferencias.ContaDrive

/**
 * Contas que perderam a vez mas ainda têm a permissão no Google: a revogação que falha (sem rede) ou fica para
 * depois do reinício é tentada de novo ao abrir o app.
 */
class RevogacoesPendentes(context: Context, private val autorizacao: AutorizacaoDrive) {
    private val prefs = ContaDrive.prefs(context)

    private fun contas(): Set<String> = prefs.getStringSet(ContaDrive.CONTAS_A_REVOGAR, null).orEmpty().toSet()

    suspend fun revogarOuAdiar(conta: String) {
        if (!autorizacao.revogar(conta)) adiar(conta)
    }

    fun adiar(conta: String) = prefs.edit(commit = true) { putStringSet(ContaDrive.CONTAS_A_REVOGAR, contas() + conta) }

    /** A conta foi adotada ou já não tem permissão. */
    fun tirarDaLista(conta: String) {
        val pendentes = contas()
        if (conta in pendentes) prefs.edit(commit = true) { putStringSet(ContaDrive.CONTAS_A_REVOGAR, pendentes - conta) }
    }

    suspend fun tentarDeNovo() {
        for (conta in contas()) {
            // Relê a lista: a conta pode ter sido adotada (e tirada da lista) enquanto este laço rodava
            if (conta !in contas()) continue
            // Se a pessoa reconectou essa conta nesse meio-tempo, a permissão é dela de novo
            val conectada = prefs.getString(ContaDrive.EMAIL, null).orEmpty()
            if (conta.equals(conectada, ignoreCase = true) || autorizacao.revogar(conta)) tirarDaLista(conta)
        }
    }
}
