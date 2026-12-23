package com.example.financacelular.navegacao

import android.net.Uri
import androidx.navigation.NavController
import com.example.financacelular.dominio.modelo.TipoTransacao

// Troca de tela: a saída é curta e a entrada começa depois dela (total de 300 ms)
internal const val TEMPO_SAIDA = 90
internal const val TEMPO_ENTRADA = 210

internal const val ROTA_NOVA_TRANSACAO_BASE = "nova_transacao"
internal const val ROTA_NOVA_TRANSACAO = "nova_transacao?tipo={tipo}&parcelado={parcelado}&recorrente={recorrente}"
internal const val ROTA_ORCAMENTO = "orcamento"
internal const val ROTA_METAS = "metas"
internal const val ROTA_RECORRENTES = "recorrentes"
internal const val ROTA_CARTAO = "cartao"
internal const val ROTA_EXTRATO = "extrato"
internal const val ROTA_INVESTIMENTO = "investimento"
internal const val ROTA_CONFIGURACOES = "configuracoes"
internal const val ROTA_IMPORTAR_EXTRATO_BASE = "importar_extrato"
internal const val ROTA_IMPORTAR_EXTRATO = "importar_extrato?uri={uri}"
internal const val ROTA_PARCELADOS = "parcelados"
internal const val ROTA_CATEGORIAS = "categorias"
internal const val ROTA_PERMISSOES = "permissoes"
internal const val ROTA_ERROS_DA_IA = "erros_da_ia"
internal const val ROTA_CONVERSA = "conversa"
private val ROTAS_SEM_BARRA = setOf(ROTA_CONFIGURACOES, ROTA_PERMISSOES, ROTA_ERROS_DA_IA, ROTA_IMPORTAR_EXTRATO, ROTA_CONVERSA)
private val ROTAS_INTERNAS_COM_CABECALHO = setOf(ROTA_CARTAO, ROTA_RECORRENTES, ROTA_PARCELADOS, ROTA_METAS, ROTA_ORCAMENTO)

internal fun rotaNovaTransacao(tipo: TipoTransacao, parcelado: Boolean = false, recorrente: Boolean = false): String =
    "$ROTA_NOVA_TRANSACAO_BASE?tipo=${tipo.name}&parcelado=$parcelado&recorrente=$recorrente"

internal fun rotaImportarExtrato(uri: Uri): String = "$ROTA_IMPORTAR_EXTRATO_BASE?uri=${Uri.encode(uri.toString())}"

/** Abre uma tela por cima da atual, uma vez só mesmo com toque duplo. */
internal fun NavController.abrir(rota: String) = navigate(rota) { launchSingleTop = true }

/** Troca de aba guardando a rolagem e o estado da que sai. */
internal fun NavController.trocarAba(destino: DestinoPrincipal) = navigate(destino.rota) {
    popUpTo(graph.startDestinationId) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

/** As quatro abas e as cinco telas internas cujo cabeçalho fica fora do NavHost. */
internal fun temCabecalhoFixo(rota: String?): Boolean =
    rota in ROTAS_INTERNAS_COM_CABECALHO || DestinoPrincipal.values().any { it.rota == rota }

/** Formulário, Configurações e conversa ocupam a tela inteira. */
internal fun temBarraInferior(rota: String?): Boolean =
    rota?.startsWith(ROTA_NOVA_TRANSACAO_BASE) != true && rota !in ROTAS_SEM_BARRA
