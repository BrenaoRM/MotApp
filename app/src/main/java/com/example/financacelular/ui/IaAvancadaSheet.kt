package com.example.financacelular.ui

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.financacelular.design.componentes.BarraDeProgresso
import com.example.financacelular.design.componentes.BotaoPrincipal
import com.example.financacelular.design.componentes.BotaoSecundario
import com.example.financacelular.design.componentes.CabecalhoDeFolha
import com.example.financacelular.design.componentes.ConfirmarAcaoConteudo
import com.example.financacelular.design.componentes.FolhaApp
import com.example.financacelular.design.componentes.LocalMensagem
import com.example.financacelular.design.componentes.porNome
import com.example.financacelular.design.componentes.porNomeOuNulo
import com.example.financacelular.design.tema.RoxoHero
import com.example.financacelular.design.tema.cores
import com.example.financacelular.ia.llm.EstadoModelo
import com.example.financacelular.ia.llm.GerenciadorDeModelo
import com.example.financacelular.ia.llm.ModeloDisponivel
import com.example.financacelular.ia.llm.ModoIa
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

/** A IA avançada só aparece em aparelho arm64 com RAM para algum modo do catálogo (catálogo vazio = sem suporte). */
internal fun iaAvancadaSuportada(context: Context): Boolean = GerenciadorDeModelo.modosSuportados(context).isNotEmpty()

internal const val TEXTO_SEM_CONEXAO = "Sem conexão · retoma sozinho"

/** Estado em uma linha, para a linha de Configurações. */
internal fun textoDoEstadoIa(estado: EstadoModelo): String = when (estado) {
    EstadoModelo.Desativado -> "Desligada"
    is EstadoModelo.Baixando -> if (estado.semConexao) TEXTO_SEM_CONEXAO else "Baixando… ${(estado.progresso * 100).toInt()}%"
    is EstadoModelo.Pronto -> "Pronta"
    is EstadoModelo.Antigo -> "Atualização necessária"
    is EstadoModelo.Falhou -> "Falhou · toque para tentar de novo"
}

private enum class Vista { PRINCIPAL, DESATIVAR }

/** Pílula "IA avançada" no topo do chat: abre a folha; mostra o progresso do download e o estado. */
@Composable
internal fun PilulaIaAvancada(estado: EstadoModelo, onClick: () -> Unit) {
    val pronta = estado is EstadoModelo.Pronto
    val falhou = estado is EstadoModelo.Falhou || estado is EstadoModelo.Antigo
    val texto = if (estado is EstadoModelo.Baixando) (if (estado.semConexao) TEXTO_SEM_CONEXAO else "Baixando ${(estado.progresso * 100).toInt()}%") else "IA avançada"
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(50))
            .clickable(role = Role.Button, onClickLabel = "Abrir IA avançada", onClick = onClick)
            .semantics { contentDescription = "IA avançada, " + textoDoEstadoIa(estado) },
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(50),
            color = if (pronta) RoxoHero.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, if (pronta) RoxoHero.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outline),
            modifier = Modifier.height(32.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 12.dp)
            ) {
                Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = RoxoHero, modifier = Modifier.size(14.dp))
                Text(texto, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                if (pronta || falhou) {
                    Box(
                        Modifier.size(6.dp).background(if (falhou) MaterialTheme.cores.textoGasto else MaterialTheme.cores.textoGanho, CircleShape)
                    )
                }
            }
        }
    }
}

/**
 * Folha "IA avançada": escolher o modelo (Padrão ou Completa, conforme a memória do aparelho e o catálogo), baixar,
 * acompanhar o download, atualizar, trocar ou desativar (protótipo aprovado de 2026-11-29). O download roda no
 * WorkManager; o estado vem do [GerenciadorDeModelo].
 */
@Composable
internal fun FolhaIaAvancada(aoFechar: () -> Unit) {
    val context = LocalContext.current
    val mensagem = LocalMensagem.current
    val estado by GerenciadorDeModelo.estado.collectAsStateWithLifecycle()
    var vista by rememberSaveable(stateSaver = porNome(Vista.PRINCIPAL)) { mutableStateOf(Vista.PRINCIPAL) }
    var baixou by remember { mutableStateOf(estado is EstadoModelo.Baixando) }

    // Consulta o catálogo ao abrir a folha; os modelos são relidos quando ele chega ou o estado muda
    var consultado by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { GerenciadorDeModelo.consultarCatalogo(context) }
        consultado = true
    }
    val modelos = remember(consultado) { GerenciadorDeModelo.modosSuportados(context) }
    var escolhido by rememberSaveable(stateSaver = porNomeOuNulo()) { mutableStateOf<ModoIa?>(null) }
    val novo = remember(estado, consultado) { GerenciadorDeModelo.atualizacaoDisponivel(context) }

    LaunchedEffect(estado) {
        when (estado) {
            is EstadoModelo.Baixando -> {
                baixou = true
                vista = Vista.PRINCIPAL
            }
            is EstadoModelo.Pronto -> if (baixou) {
                baixou = false
                vista = Vista.PRINCIPAL
                if (!(estado as EstadoModelo.Pronto).falhou) mensagem("IA avançada pronta", false)
            }
            else -> baixou = false
        }
    }

    val baixando = estado is EstadoModelo.Baixando
    FolhaApp(onDismiss = aoFechar, bloquearFechamento = baixando) {
        val atual = estado
        if (vista == Vista.DESATIVAR && atual is EstadoModelo.Pronto) {
            val instalado = GerenciadorDeModelo.modeloInstalado(context)
            ConfirmarAcaoConteudo(
                titulo = "Desativar a IA avançada?",
                texto = "O modelo" + (instalado?.let { " (${tamanhoDe(it)})" } ?: "") + " é apagado do aparelho. Dá para baixar de novo.",
                textoConfirmar = "Desativar",
                onConfirmar = {
                    GerenciadorDeModelo.desativar(context)
                    aoFechar()
                    mensagem("IA avançada desativada", false)
                },
                onCancelar = { vista = Vista.PRINCIPAL },
            )
            return@FolhaApp
        }
        CabecalhoDeFolha("IA avançada", aoFechar, subtitulo = "Roda no seu celular", fecharAtivo = !baixando)
        when (atual) {
            EstadoModelo.Desativado -> {
                val selecionado = modelos.firstOrNull { it.modo == escolhido } ?: modelos.firstOrNull()
                EscolhaDeModelo(modelos, selecionado) { escolhido = it }
                AvisoDeWifi(selecionado?.let { tamanhoDe(it) })
                Spacer(Modifier.height(20.dp))
                BotaoPrincipal(
                    "Baixar",
                    { selecionado?.let { GerenciadorDeModelo.ativar(context, it) } },
                    Modifier.fillMaxWidth(),
                    enabled = selecionado != null,
                )
            }
            is EstadoModelo.Baixando -> {
                val pct = (atual.progresso * 100).toInt()
                Spacer(Modifier.height(18.dp))
                BarraDeProgresso(atual.progresso, "$pct%")
                Text(
                    if (atual.progresso >= 1f) "Instalando…" else if (atual.semConexao) TEXTO_SEM_CONEXAO else "Baixando… $pct%",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
                Spacer(Modifier.height(20.dp))
                BotaoSecundario("Cancelar", { GerenciadorDeModelo.cancelar(context) }, Modifier.fillMaxWidth())
            }
            is EstadoModelo.Falhou -> {
                AvisoDeFalha()
                Spacer(Modifier.height(20.dp))
                BotaoPrincipal("Tentar de novo", { GerenciadorDeModelo.ativar(context, atual.modo) }, Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                BotaoSecundario("Cancelar", { GerenciadorDeModelo.cancelar(context) }, Modifier.fillMaxWidth())
            }
            is EstadoModelo.Antigo -> {
                if (atual.falhou) AvisoDeFalha()
                // o modelo antigo não vale mais: escolhe qual baixar, começando pelo mesmo modo
                val selecionado = modelos.firstOrNull { it.modo == escolhido }
                    ?: modelos.firstOrNull { it.modo == atual.modo } ?: modelos.firstOrNull()
                if (selecionado != null) {
                    EscolhaDeModelo(modelos, selecionado) { escolhido = it }
                    BotaoDeAtualizar(selecionado) { GerenciadorDeModelo.ativar(context, selecionado) }
                } else {
                    Text(
                        "O modelo novo ainda não está disponível.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 2.dp, top = 16.dp)
                    )
                }
                Spacer(Modifier.height(8.dp))
                BotaoSecundario(
                    "Desativar",
                    { GerenciadorDeModelo.desativar(context); aoFechar() },
                    Modifier.fillMaxWidth(),
                    cor = MaterialTheme.cores.textoGasto,
                )
            }
            is EstadoModelo.Pronto -> {
                LinhaPronta(atual.modo)
                if (atual.falhou) AvisoDeFalha()
                if (novo != null && novo.modo == atual.modo) {
                    BotaoDeAtualizar(novo) { GerenciadorDeModelo.ativar(context, novo) }
                }
                modelos.filter { it.modo != atual.modo }.forEach { outro ->
                    Spacer(Modifier.height(12.dp))
                    BotaoSecundario(
                        "Trocar para a ${outro.modo.titulo} (${tamanhoDe(outro)})",
                        { GerenciadorDeModelo.ativar(context, outro) },
                        Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.height(20.dp))
                BotaoSecundario(
                    "Desativar",
                    { vista = Vista.DESATIVAR },
                    Modifier.fillMaxWidth(),
                    cor = MaterialTheme.cores.textoGasto,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

internal fun tamanhoDe(m: ModeloDisponivel): String = tamanhoDe(m.arquivos.sumOf { it.bytes })

private fun tamanhoDe(bytes: Long): String {
    val mb = bytes / 1_000_000
    return if (mb >= 1000) "%.1f GB".format(Locale("pt", "BR"), mb / 1000.0) else "$mb MB"
}

/** Um cartão por modelo que o aparelho aguenta; o escolhido tem a borda violeta. */
@Composable
private fun EscolhaDeModelo(modelos: List<ModeloDisponivel>, selecionado: ModeloDisponivel?, aoEscolher: (ModoIa) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 14.dp)) {
        modelos.forEach { m ->
            val marcado = m.modo == selecionado?.modo
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (marcado) RoxoHero.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface)
                    .border(
                        2.dp,
                        if (marcado) RoxoHero else MaterialTheme.colorScheme.outline,
                        RoundedCornerShape(18.dp),
                    )
                    .selectable(selected = marcado, role = Role.RadioButton) { aoEscolher(m.modo) }
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text(m.modo.titulo, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                    Text(tamanhoDe(m), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                }
                descricaoDe(m.modo)?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

private fun descricaoDe(modo: ModoIa): String? = when (modo) {
    ModoIa.INTELIGENTE -> "Responde mais rápido"
    ModoIa.COMPLETA -> "Mais lenta. Celulares com 8 GB ou mais"
    ModoIa.RAPIDA, ModoIa.MEDIA -> null
}

@Composable
private fun LinhaPronta(modo: ModoIa) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(start = 2.dp, top = 16.dp)
    ) {
        Box(Modifier.size(8.dp).background(MaterialTheme.cores.textoGanho, CircleShape))
        Text("${modo.titulo} pronta", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun AvisoDeFalha() = Text(
    "O download falhou. Confira a conexão.",
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.cores.textoGasto,
    modifier = Modifier.padding(start = 2.dp, top = 16.dp)
)

@Composable
private fun BotaoDeAtualizar(novo: ModeloDisponivel, onClick: () -> Unit) {
    val context = LocalContext.current
    // só o que falta: numa atualização do adaptador a base já está no aparelho
    val falta = remember(novo) { GerenciadorDeModelo.bytesParaBaixar(context, novo) }
    Text(
        "Nova versão (${tamanhoDe(falta)})",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 2.dp, top = 16.dp, bottom = 8.dp)
    )
    BotaoPrincipal("Atualizar", onClick, Modifier.fillMaxWidth())
}

@Composable
private fun AvisoDeWifi(tamanho: String?) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(start = 2.dp, top = 14.dp)
    ) {
        Icon(Icons.Outlined.Wifi, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
        Text(
            "Use o Wi-Fi" + (tamanho?.let { " · ~$it" } ?: ""),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
