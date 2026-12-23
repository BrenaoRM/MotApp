package com.example.financacelular.data.preferencias

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.example.financacelular.dominio.modelo.TemaPreferencia
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Escolhas da pessoa, gravadas em `financacelular_prefs`. Uma só por processo (no Conteiner): as telas que mostram o
 * mesmo valor observam o mesmo fluxo, e por isso não discordam. Arquivo e chaves não podem mudar.
 */
class PreferenciasDoApp(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("financacelular_prefs", Context.MODE_PRIVATE)

    private val _tema = MutableStateFlow(temaGravado(prefs.getString(TEMA, null)))
    val tema: StateFlow<TemaPreferencia> = _tema

    private val _nome = MutableStateFlow(prefs.getString(NOME, null).orEmpty())
    val nome: StateFlow<String> = _nome

    private val _boasVindasConcluidas = MutableStateFlow(false)
    /** Vale depois de [conferirBoasVindas]: o que está gravado sozinho não basta. */
    val boasVindasConcluidas: StateFlow<Boolean> = _boasVindasConcluidas

    private val _dicaDeteccaoDispensada = MutableStateFlow(prefs.getBoolean(DICA_DETECCAO, false))
    /** O cartão "Detectar gastos" do Início foi dispensado, ou a detecção foi tratada no onboarding. */
    val dicaDeteccaoDispensada: StateFlow<Boolean> = _dicaDeteccaoDispensada

    private val _bancosAtivos = MutableStateFlow(BancosAtivos.ativados(prefs))
    val bancosAtivos: StateFlow<Set<String>> = _bancosAtivos

    fun definirTema(tema: TemaPreferencia) {
        prefs.edit { putString(TEMA, tema.name) }
        _tema.value = tema
    }

    fun definirNome(nome: String) {
        val limpo = nome.trim()
        prefs.edit { putString(NOME, limpo) }
        _nome.value = limpo
    }

    /**
     * Ao abrir a tela: ter conta conectada já conclui as boas-vindas; sem conta e sem banco elas voltam, mesmo
     * gravadas (preferências trazidas de outro aparelho pelo backup do Android).
     */
    fun conferirBoasVindas(temConta: Boolean, temBanco: Boolean) {
        if (temConta) prefs.edit { putBoolean(BOAS_VINDAS, true) }
        _boasVindasConcluidas.value = prefs.getBoolean(BOAS_VINDAS, false) && (temConta || temBanco)
    }

    fun concluirBoasVindas() {
        prefs.edit { putBoolean(BOAS_VINDAS, true) }
        _boasVindasConcluidas.value = true
    }

    fun dispensarDicaDeteccao() {
        prefs.edit { putBoolean(DICA_DETECCAO, true) }
        _dicaDeteccaoDispensada.value = true
    }

    fun definirBancoAtivo(pacote: String, ativo: Boolean) {
        BancosAtivos.definirAtivo(prefs, pacote, ativo)
        _bancosAtivos.value = BancosAtivos.ativados(prefs)
    }

    /** [permissao]: o nome da constante do enum, que faz parte da chave gravada. */
    fun permissaoJaPedida(permissao: String): Boolean = prefs.getBoolean(PERMISSAO_PEDIDA + permissao, false)

    fun marcarPermissaoPedida(permissao: String) = prefs.edit { putBoolean(PERMISSAO_PEDIDA + permissao, true) }

    private companion object {
        const val TEMA = "tema"
        const val NOME = "nome_utilizador"
        const val BOAS_VINDAS = "completou_boas_vindas"
        const val DICA_DETECCAO = "dica_deteccao_dispensada"
        const val PERMISSAO_PEDIDA = "permissao_pedida_"

        fun temaGravado(nome: String?): TemaPreferencia = when (nome) {
            // O antigo AMOLED virou o Escuro
            "AMOLED" -> TemaPreferencia.ESCURO
            else -> TemaPreferencia.entries.firstOrNull { it.name == nome } ?: TemaPreferencia.SISTEMA
        }
    }
}
