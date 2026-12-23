package com.example.financacelular.telas.assistente

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.financacelular.design.componentes.BarraDeProgresso
import com.example.financacelular.design.componentes.BotaoPrincipal
import com.example.financacelular.design.tema.RoxoHero
import com.example.financacelular.design.tema.Tamanho
import com.example.financacelular.ia.llm.EstadoModelo
import com.example.financacelular.ia.llm.GerenciadorDeModelo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** O que a tela inicial do chat oferece sobre a IA avançada. [semIa] = o convite ocupa o lugar das sugestões. */
internal enum class ConviteDaIa(val semIa: Boolean) {
    INSTALAR(true), BAIXANDO(true), ATUALIZAR(true), TENTAR_DE_NOVO(true), NOVA_VERSAO(false)
}

/**
 * null = nada a oferecer: a IA está em dia, ou o celular não a suporta. [funciona] = há no disco um modelo que
 * responde (vale também antes de o gerenciador terminar de restaurar o estado).
 */
internal fun conviteDaIa(suportada: Boolean, estado: EstadoModelo, funciona: Boolean, temNovaVersao: Boolean): ConviteDaIa? {
    if (!suportada) return null
    val usavel = funciona || estado is EstadoModelo.Pronto
    return when {
        // Numa atualização a versão atual segue respondendo; o progresso fica na pílula do topo
        estado is EstadoModelo.Baixando -> ConviteDaIa.BAIXANDO.takeUnless { funciona }
        estado is EstadoModelo.Antigo -> ConviteDaIa.ATUALIZAR
        usavel -> ConviteDaIa.NOVA_VERSAO.takeIf { temNovaVersao }
        estado is EstadoModelo.Falhou -> ConviteDaIa.TENTAR_DE_NOVO
        else -> ConviteDaIa.INSTALAR
    }
}

/** [tamanho] = quanto baixar para instalar o primeiro modelo que o aparelho aguenta (o que a folha já marca). */
internal data class IaNoChat(val suportada: Boolean, val convite: ConviteDaIa?, val tamanho: String?)

private fun lerIaNoChat(context: Context, estado: EstadoModelo): IaNoChat {
    val modelos = GerenciadorDeModelo.modosSuportados(context)
    val convite = conviteDaIa(
        suportada = modelos.isNotEmpty(),
        estado = estado,
        funciona = GerenciadorDeModelo.arquivosProntos(context) != null,
        temNovaVersao = GerenciadorDeModelo.atualizacaoDisponivel(context) != null,
    )
    return IaNoChat(modelos.isNotEmpty(), convite, modelos.firstOrNull()?.let { tamanhoDe(it) })
}

/**
 * A situação da IA para o chat, lida fora da thread principal; null enquanto não se sabe. Relê depois de consultar o
 * catálogo, que num aparelho sem modelo é o que faz a IA avançada aparecer.
 */
@Composable
internal fun rememberIaNoChat(estado: EstadoModelo): IaNoChat? {
    val context = LocalContext.current.applicationContext
    val ia by produceState<IaNoChat?>(null, estado) {
        value = withContext(Dispatchers.IO) { runCatching { lerIaNoChat(context, estado) }.getOrNull() }
        value = withContext(Dispatchers.IO) {
            runCatching {
                GerenciadorDeModelo.consultarCatalogo(context)
                lerIaNoChat(context, estado)
            }.getOrNull()
        } ?: value
    }
    return ia
}

/** O convite no meio da tela vazia, no lugar das sugestões. */
@Composable
internal fun ConviteSemIa(ia: IaNoChat, estado: EstadoModelo, aoAbrirIa: () -> Unit) {
    val convite = ia.convite?.takeIf { it.semIa } ?: return
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
    ) {
        Text("Oi", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Apagado(
            when (convite) {
                ConviteDaIa.INSTALAR -> "Instale a IA para perguntar sobre o seu dinheiro."
                ConviteDaIa.BAIXANDO -> "A IA está sendo instalada."
                ConviteDaIa.ATUALIZAR -> "A IA precisa ser atualizada para responder."
                else -> "O download da IA falhou."
            }
        )
        Spacer(Modifier.height(20.dp))
        if (estado is EstadoModelo.Baixando) {
            val pct = (estado.progresso * 100).toInt()
            BarraDeProgresso(estado.progresso, "$pct%")
            Spacer(Modifier.height(10.dp))
            Apagado(
                if (estado.progresso >= 1f) "Instalando…" else if (estado.semConexao) TEXTO_SEM_CONEXAO else "Baixando… $pct%"
            )
        } else {
            BotaoPrincipal(
                when (convite) {
                    ConviteDaIa.INSTALAR -> "Instalar IA"
                    ConviteDaIa.ATUALIZAR -> "Atualizar IA"
                    else -> "Tentar de novo"
                },
                aoAbrirIa,
                Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            val tamanho = ia.tamanho.takeIf { convite == ConviteDaIa.INSTALAR }
            Apagado("Use o Wi-Fi" + (tamanho?.let { " · ~$it" } ?: ""))
        }
    }
}

@Composable
private fun Apagado(texto: String) = Text(
    texto,
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    textAlign = TextAlign.Center
)

/** Aviso discreto, acima do campo, quando a IA funciona mas há versão nova. */
@Composable
internal fun AvisoDeNovaVersao(aoAbrirIa: () -> Unit) {
    Surface(
        onClick = aoAbrirIa,
        shape = RoundedCornerShape(24.dp),
        color = RoxoHero.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, RoxoHero),
        modifier = Modifier.fillMaxWidth().heightIn(min = Tamanho.toque)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Text("Nova versão da IA", style = MaterialTheme.typography.bodyMedium)
            Text("Atualizar", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = RoxoHero)
        }
    }
}

/** Perguntas em botões, uma embaixo da outra; tocar envia. */
@Composable
internal fun PerguntasEmBotoes(perguntas: List<String>, aoPerguntar: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        perguntas.forEach { pergunta ->
            Surface(
                onClick = { aoPerguntar(pergunta) },
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth().heightIn(min = Tamanho.toque)
            ) {
                Box(contentAlignment = Alignment.CenterStart, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text(pergunta, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
