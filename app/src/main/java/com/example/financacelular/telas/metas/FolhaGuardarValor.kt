package com.example.financacelular.telas.metas

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.financacelular.design.componentes.AtalhosDeValor
import com.example.financacelular.design.componentes.BlocoDeEscolha
import com.example.financacelular.design.componentes.BotaoPrincipal
import com.example.financacelular.design.componentes.CabecalhoDeFolha
import com.example.financacelular.design.componentes.CampoValor
import com.example.financacelular.design.componentes.FolhaApp
import com.example.financacelular.design.componentes.rememberFocoValorAutomatico
import com.example.financacelular.design.tema.Espaco
import com.example.financacelular.design.tema.RoxoMeta
import com.example.financacelular.dominio.formato.valorDoTexto
import com.example.financacelular.dominio.modelo.Meta
import java.text.NumberFormat

private val ValoresRapidos = listOf(50, 100, 200, 500)

/** Guardar valor: escolhe a meta, valores rápidos e prévia do progresso. */
@Composable
internal fun FolhaGuardarValor(
    metas: List<Meta>,
    metaAtual: Meta?,
    formato: NumberFormat,
    aoEscolher: (Meta) -> Unit,
    aoGuardar: (Meta, Double) -> Unit,
    aoFechar: () -> Unit
) {
    var valorInput by rememberSaveable { mutableStateOf("") }
    val valorDigitado = valorDoTexto(valorInput)

    val focoGuardar = rememberFocoValorAutomatico()
    FolhaApp(onDismiss = aoFechar) {
        CabecalhoDeFolha(titulo = "Guardar valor", aoFechar = aoFechar)
        Spacer(modifier = Modifier.height(Espaco.md))

        // Seletor de meta (blocos com mini-progresso)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(metas) { m ->
                BlocoDaMeta(m, selecionada = m == metaAtual, formato = formato, aoEscolher = { aoEscolher(m) })
            }
        }

        Spacer(modifier = Modifier.height(Espaco.md))
        CampoValor(valor = valorInput, aoMudar = { valorInput = it }, foco = focoGuardar)
        Spacer(modifier = Modifier.height(Espaco.sm))

        // Valores rápidos: cada toque soma ao valor digitado
        AtalhosDeValor(
            opcoes = ValoresRapidos.map { "+$it" },
            selecionado = -1,
            aoSelecionar = { i -> valorInput = valorParaTexto(valorDigitado + ValoresRapidos[i]) }
        )

        // Prévia: como a meta fica depois do aporte
        val previa = metaAtual?.let { previaDaMeta(it, valorDigitado) }
        if (previa != null) PreviaDoProgresso(metaAtual.nome, previa)

        Spacer(modifier = Modifier.height(Espaco.lg))

        BotaoPrincipal(
            texto = if (valorDigitado > 0) "Guardar ${formato.format(valorDigitado)}" else "Guardar",
            onClick = {
                if (metaAtual != null && valorDigitado > 0) aoGuardar(metaAtual, valorDigitado)
            },
            modifier = Modifier.fillMaxWidth(),
            cor = RoxoMeta,
            corConteudo = Color.White,
            enabled = metaAtual != null && valorDigitado > 0
        )
        Spacer(modifier = Modifier.height(Espaco.sm))
    }
}

@Composable
private fun BlocoDaMeta(meta: Meta, selecionada: Boolean, formato: NumberFormat, aoEscolher: () -> Unit) {
    val progresso = meta.progresso
    BlocoDeEscolha(
        selecionado = selecionada,
        onClick = aoEscolher,
        modifier = Modifier.width(132.dp)
    ) {
        Column {
            Text(
                meta.nome,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { progresso },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp)),
                color = RoxoMeta,
                trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                "${porcentagem(progresso)}% · ${formato.format(meta.valorAtual)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PreviaDoProgresso(nomeDaMeta: String, previa: PreviaDaMeta) {
    val progAnimado by animateFloatAsState(targetValue = previa.depois, label = "previaProgresso")

    Spacer(modifier = Modifier.height(Espaco.lg))
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            nomeDaMeta,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = if (previa.alcancada) "Meta alcançada" else "${porcentagem(previa.antes)}% → ${porcentagem(previa.depois)}%",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold
        )
    }
    Spacer(modifier = Modifier.height(6.dp))
    LinearProgressIndicator(
        progress = { progAnimado },
        modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(3.dp)),
        color = RoxoMeta,
        trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    )
}
