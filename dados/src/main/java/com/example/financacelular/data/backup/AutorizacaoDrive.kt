package com.example.financacelular.data.backup

import android.accounts.Account
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.util.Log
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.auth.api.identity.RevokeAccessRequest
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val ESCOPO_DRIVE = "https://www.googleapis.com/auth/drive.file"
private const val TAG = "AutorizacaoDrive"

/** Resposta do Google ao pedido de acesso ao Drive. */
class AcessoDrive(
    val token: String?,
    /** Tela do Google em que a pessoa ainda precisa autorizar; com ela não há token. */
    val consentimento: IntentSender? = null,
    /** Dono do token, quando o próprio resultado diz. */
    val email: String? = null
)

/** Acesso do app ao Drive de uma conta Google, para as Configurações e para o backup automático. */
interface AutorizacaoDrive {
    /** Falha do Google sobe como exceção. Com uma [Activity] em [context], o pedido fica ligado a ela e não é guardado. */
    suspend fun pedir(context: Context, conta: String): AcessoDrive

    /** O que voltou da tela de consentimento; a recusa sobe como `ApiException`. */
    fun lerConsentimento(activity: Activity, dados: Intent): AcessoDrive

    /** false = não deu para tirar a permissão agora (sem rede, por exemplo). */
    suspend fun revogar(conta: String): Boolean

    /** true só se o Google confirmar que o app não tem mais permissão (pede consentimento de novo). */
    suspend fun jaRetirada(conta: String): Boolean
}

class AutorizacaoGoogle(private val app: Context) : AutorizacaoDrive {
    override suspend fun pedir(context: Context, conta: String): AcessoDrive {
        val pedido = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(ESCOPO_DRIVE)))
            .setAccount(Account(conta, "com.google"))
            .build()
        // Com a tela aberta vale a versão do cliente ligada à Activity
        val cliente = if (context is Activity) Identity.getAuthorizationClient(context) else Identity.getAuthorizationClient(context)
        return cliente.authorize(pedido).esperar().paraAcesso()
    }

    override fun lerConsentimento(activity: Activity, dados: Intent): AcessoDrive =
        Identity.getAuthorizationClient(activity).getAuthorizationResultFromIntent(dados).paraAcesso()

    override suspend fun revogar(conta: String): Boolean = try {
        val pedido = RevokeAccessRequest.builder()
            .setAccount(Account(conta, "com.google"))
            .setScopes(listOf(Scope(ESCOPO_DRIVE)))
            .build()
        Identity.getAuthorizationClient(app).revokeAccess(pedido).esperar()
        true
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "Falha ao revogar acesso ao Drive", e)
        false
    }

    override suspend fun jaRetirada(conta: String): Boolean = try {
        pedir(app, conta).consentimento != null
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }

    private fun AuthorizationResult.paraAcesso() =
        AcessoDrive(accessToken, pendingIntent?.intentSender, toGoogleSignInAccount()?.email)

    private suspend fun <T> Task<T>.esperar(): T = suspendCancellableCoroutine { continuacao ->
        addOnSuccessListener { continuacao.resume(it) }
        addOnFailureListener { continuacao.resumeWithException(it) }
    }
}

/** Sem saber de quem é o token, vale a conta fixada no pedido. */
fun contaConfere(dono: String?, conta: String): Boolean = dono == null || normalizarEmail(dono) == normalizarEmail(conta)

/** googlemail.com é o mesmo endereço que gmail.com: não pode virar "conta diferente" (e revogar a própria conta). */
private fun normalizarEmail(email: String): String = email.trim().lowercase().replace("@googlemail.com", "@gmail.com")
