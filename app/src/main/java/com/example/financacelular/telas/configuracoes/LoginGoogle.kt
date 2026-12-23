package com.example.financacelular.telas.configuracoes

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.Credential
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.CancellationException

private const val TAG = "LoginGoogle"
private const val ID_DE_CLIENTE = "264232686854-22i568l7q1nop0tfr72i1vks9e699g0c.apps.googleusercontent.com"

sealed interface ResultadoLogin {
    class Conta(val email: String) : ResultadoLogin
    data object Cancelado : ResultadoLogin
    data object SemContaNoCelular : ResultadoLogin
    data object ContaNaoIdentificada : ResultadoLogin
    data object Falhou : ResultadoLogin
}

interface LoginGoogle {
    /** Abre o seletor de contas do Google sobre [activity], que não é guardada. */
    suspend fun escolherConta(activity: Activity): ResultadoLogin

    /** O próximo login volta a perguntar a conta. */
    suspend fun esquecer()
}

class LoginDoCelular(private val app: Context) : LoginGoogle {
    override suspend fun escolherConta(activity: Activity): ResultadoLogin = try {
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(ID_DE_CLIENTE)
            .setAutoSelectEnabled(false)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()
        val email = emailDe(CredentialManager.create(activity).getCredential(activity, request).credential)
        if (email.isNullOrBlank()) ResultadoLogin.ContaNaoIdentificada else ResultadoLogin.Conta(email)
    } catch (_: GetCredentialCancellationException) {
        ResultadoLogin.Cancelado
    } catch (e: NoCredentialException) {
        Log.w(TAG, "Nenhuma credencial Google", e)
        ResultadoLogin.SemContaNoCelular
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "Falha no login Google", e)
        ResultadoLogin.Falhou
    }

    private fun emailDe(credential: Credential): String? {
        if (credential !is CustomCredential || credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) return null
        return try {
            GoogleIdTokenCredential.createFrom(credential.data).id
        } catch (_: Exception) {
            null
        }
    }

    override suspend fun esquecer() {
        try {
            CredentialManager.create(app).clearCredentialState(ClearCredentialStateRequest())
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }
}
