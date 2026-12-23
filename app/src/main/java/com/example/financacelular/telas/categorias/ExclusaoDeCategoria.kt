package com.example.financacelular.telas.categorias

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.financacelular.design.componentes.BlocoDeEscolha
import com.example.financacelular.design.componentes.BotaoPrincipal
import com.example.financacelular.design.componentes.BotaoSecundario
import com.example.financacelular.design.componentes.ConfirmarAcaoConteudo
import com.example.financacelular.design.componentes.iconeParaCategoria
import com.example.financacelular.design.tema.Espaco
import com.example.financacelular.design.tema.RoxoHero
import com.example.financacelular.design.tema.Tamanho
import com.example.financacelular.design.tema.cores
import com.example.financacelular.dominio.modelo.Categoria

/** Exclusão sem para onde mover os lançamentos: avisa o que se perde antes de apagar. */
@Composable
internal fun ConfirmarExclusaoDeCategoria(item: ItemCategoria, aoExcluir: () -> Unit, aoCancelar: () -> Unit) {
    ConfirmarAcaoConteudo(
        titulo = "Excluir categoria?",
        texto = if (item.emUso) {
            "Ao excluir \"${item.categoria.nome}\" você perde também tudo o que usa essa categoria, " +
                "inclusive os limites de orçamento dela. Seus saldos e relatórios mudam. Essa ação não pode ser desfeita."
        } else {
            "A categoria \"${item.categoria.nome}\" será removida. Essa ação não pode ser desfeita."
        },
        textoConfirmar = if (item.emUso) "Excluir tudo" else "Excluir",
        onConfirmar = aoExcluir,
        onCancelar = aoCancelar,
        resumo = if (item.emUso) {
            {
                Text(
                    "Serão apagados: " + item.usoEmTexto(),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.cores.textoGasto
                )
            }
        } else null
    )
}

/** Exclusão de categoria em uso: mover os lançamentos para outra do mesmo tipo (mantém o histórico) ou apagar tudo. */
@Composable
internal fun ConfirmarMoverCategoria(
    item: ItemCategoria,
    destinos: List<Categoria>,
    destinoId: Long?,
    aoEscolher: (Long) -> Unit,
    aoMover: (Categoria) -> Unit,
    aoExcluirTudo: () -> Unit
) {
    val escolhido = destinos.firstOrNull { it.id == destinoId }

    Column(modifier = Modifier.fillMaxWidth()) {
        Text("Excluir \"${item.categoria.nome}\"?", style = MaterialTheme.typography.titleLarge, fontSize = 19.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            "${item.usoEmTexto()} usam esta categoria. Mova para outra para manter o histórico. " +
                "O limite de orçamento dela será descartado.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(Espaco.lg))
        Text(
            "Mover para",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(Espaco.sm))
        Column(
            modifier = Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(Espaco.sm)
        ) {
            destinos.chunked(3).forEach { linha ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Espaco.sm)) {
                    linha.forEach { destino ->
                        BlocoDeEscolha(
                            selecionado = destino.id == destinoId,
                            onClick = { aoEscolher(destino.id) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    iconeParaCategoria(destino.nome, destino.icone),
                                    contentDescription = null,
                                    modifier = Modifier.size(Tamanho.icone)
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    destino.nome,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    repeat(3 - linha.size) { Spacer(modifier = Modifier.weight(1f)) }
                }
            }
        }
        Spacer(modifier = Modifier.height(Espaco.xl))
        BotaoPrincipal(
            texto = "Mover e excluir",
            onClick = { escolhido?.let(aoMover) },
            modifier = Modifier.fillMaxWidth(),
            cor = RoxoHero,
            corConteudo = Color.White,
            enabled = escolhido != null
        )
        Spacer(modifier = Modifier.height(Espaco.md))
        BotaoSecundario(
            texto = "Excluir tudo",
            onClick = aoExcluirTudo,
            modifier = Modifier.fillMaxWidth(),
            cor = MaterialTheme.cores.textoGasto
        )
        Spacer(modifier = Modifier.height(Espaco.sm))
    }
}
