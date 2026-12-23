package com.example.financacelular.deteccao

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.financacelular.design.componentes.BlocoDeEscolha
import com.example.financacelular.design.componentes.BotaoPrincipal
import com.example.financacelular.design.componentes.iconeParaCategoria
import com.example.financacelular.design.tema.RoxoHero
import com.example.financacelular.design.tema.Tamanho
import com.example.financacelular.dominio.modelo.Categoria

@Composable
internal fun EtapaCategoria(
    categorias: List<Categoria>,
    selecionada: Categoria?,
    mostrandoTodas: Boolean,
    aoVerTodas: () -> Unit,
    aoEscolher: (Categoria) -> Unit,
    aoConfirmar: () -> Unit
) {
    Text("Qual a categoria?", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
    // Mesma grade de 4 colunas da Nova Transação; "Todas" abre a lista completa com rolagem
    val itens: List<Categoria?> = if (mostrandoTodas) categorias else categorias + null
    Column(
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 260.dp)
            .verticalScroll(rememberScrollState())
    ) {
        itens.chunked(4).forEach { linha ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                linha.forEach { categoria ->
                    val escolhida = categoria != null && categoria.id == selecionada?.id
                    BlocoDeEscolha(
                        selecionado = escolhida,
                        onClick = { if (categoria == null) aoVerTodas() else aoEscolher(categoria) },
                        modifier = Modifier.weight(1f).height(72.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = if (categoria == null) {
                                    Icons.Outlined.GridView
                                } else {
                                    iconeParaCategoria(categoria.nome, categoria.icone)
                                },
                                contentDescription = null,
                                tint = if (escolhida) RoxoHero else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(Tamanho.icone)
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                categoria?.nome ?: "Todas",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (escolhida) FontWeight.Bold else FontWeight.Medium,
                                color = if (escolhida) RoxoHero else MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                repeat(4 - linha.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
    // Tocar só marca a categoria (a sugerida já vem marcada); o botão confirma, para corrigir um toque errado
    BotaoPrincipal(
        texto = if (selecionada != null) "Confirmar ${selecionada.nome}" else "Escolha uma categoria",
        onClick = aoConfirmar,
        modifier = Modifier.fillMaxWidth(),
        cor = RoxoHero,
        enabled = selecionada != null
    )
}
