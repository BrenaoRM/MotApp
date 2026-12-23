package com.example.financacelular.telas.metas

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.financacelular.design.componentes.AnelDeProgresso
import com.example.financacelular.design.componentes.BarraDoHero
import com.example.financacelular.design.componentes.CartaoHeroDePagina
import com.example.financacelular.design.componentes.CartaoUnicoDeLinhas
import com.example.financacelular.design.componentes.DivisorDeLinha
import com.example.financacelular.design.componentes.LinhaDePagina
import com.example.financacelular.design.componentes.ValorDoHero
import com.example.financacelular.design.tema.RoxoMeta
import com.example.financacelular.design.tema.Tamanho
import com.example.financacelular.design.tema.Verde
import com.example.financacelular.design.tema.cores
import com.example.financacelular.dominio.modelo.Meta
import java.text.NumberFormat

/** Total guardado e o progresso geral. */
@Composable
internal fun CartaoDoTotalGuardado(metas: List<Meta>, formato: NumberFormat) {
    val resumo = resumoDasMetas(metas)
    CartaoHeroDePagina(RoxoMeta) {
        Text(
            "Total acumulado",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(4.dp))
        ValorDoHero(formato.format(resumo.totalAcumulado))
        if (resumo.totalAlvo > 0) {
            Spacer(modifier = Modifier.height(14.dp))
            BarraDoHero(resumo.progresso, RoxoMeta)
            Spacer(modifier = Modifier.height(10.dp))
            val destaque = SpanStyle(fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            Text(
                buildAnnotatedString {
                    withStyle(destaque) { append("${porcentagem(resumo.progresso)}%") }
                    append(" de ${formato.format(resumo.totalAlvo)} · ")
                    withStyle(destaque) { append("${resumo.concluidas} de ${metas.size}") }
                    append(if (resumo.concluidas == 1) " concluída" else " concluídas")
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
internal fun ListaDeMetas(metas: List<Meta>, formato: NumberFormat, aoAbrir: (Meta) -> Unit) {
    CartaoUnicoDeLinhas {
        metas.forEachIndexed { indice, meta ->
            if (indice > 0) DivisorDeLinha()
            val progresso = meta.progresso
            val concluida = meta.concluida
            val cor = if (concluida) Verde else RoxoMeta
            LinhaDePagina(
                inicio = {
                    AnelDeProgresso(progresso, cor) {
                        if (concluida) {
                            Icon(Icons.Outlined.Check, contentDescription = "Concluída", tint = cor, modifier = Modifier.size(Tamanho.icone))
                        } else {
                            Text(
                                "${porcentagem(progresso)}%",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                },
                titulo = meta.nome,
                valor = formato.format(meta.valorAtual),
                subtitulo = if (concluida) "Concluída" else "de ${formato.format(meta.valorAlvo)}",
                corSubtitulo = if (concluida) MaterialTheme.cores.textoGanho else Color.Unspecified,
                onClick = { aoAbrir(meta) }
            )
        }
    }
}
