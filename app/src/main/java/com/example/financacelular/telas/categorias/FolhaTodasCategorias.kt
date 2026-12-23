package com.example.financacelular.telas.categorias

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.financacelular.design.componentes.CabecalhoDeFolha
import com.example.financacelular.design.componentes.CampoApp
import com.example.financacelular.design.componentes.FolhaApp
import com.example.financacelular.design.componentes.iconeParaCategoria
import com.example.financacelular.design.tema.RoxoHero
import com.example.financacelular.design.tema.Tamanho
import com.example.financacelular.dominio.formato.semAcentoMinusculo
import com.example.financacelular.dominio.modelo.Categoria

/** Lista completa de categorias do tipo, com busca. Escolher fecha o sheet. */
@Composable
internal fun FolhaTodasCategorias(
    categorias: List<Categoria>,
    selecionadaId: Long?,
    aoEscolher: (Categoria) -> Unit,
    aoFechar: () -> Unit,
    aoEditar: ((Categoria) -> Unit)? = null,
    aoCriar: ((nomeBuscado: String) -> Unit)? = null
) {
    var busca by rememberSaveable { mutableStateOf("") }
    val termo = semAcentoMinusculo(busca.trim())
    val filtradas = if (termo.isEmpty()) categorias else categorias.filter { semAcentoMinusculo(it.nome).contains(termo) }

    FolhaApp(onDismiss = aoFechar) {
        CabecalhoDeFolha(titulo = "Categoria", aoFechar = aoFechar)
        Spacer(modifier = Modifier.height(12.dp))
        CampoApp(
            valor = busca,
            aoMudar = { busca = it },
            rotulo = "Buscar categoria",
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search)
        )
        Spacer(modifier = Modifier.height(8.dp))
        filtradas.forEach { categoria ->
            LinhaDaCategoria(
                categoria = categoria,
                selecionada = categoria.id == selecionadaId,
                aoEscolher = { aoEscolher(categoria) },
                aoEditar = aoEditar?.let { editar -> { editar(categoria) } }
            )
        }
        if (filtradas.isEmpty()) {
            Text(
                "Nenhuma categoria com esse nome.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 16.dp)
            )
        }
        val criar = aoCriar
        if (criar != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(Tamanho.toque + 4.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(role = Role.Button) { criar(busca.trim()) },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(RoxoHero.copy(alpha = 0.14f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, tint = RoxoHero, modifier = Modifier.size(Tamanho.icone))
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    "Criar categoria",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = RoxoHero
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
    }
}

/** Linha da lista "Todas as categorias": ícone, nome, check quando escolhida e lápis para editar. */
@Composable
private fun LinhaDaCategoria(
    categoria: Categoria,
    selecionada: Boolean,
    aoEscolher: () -> Unit,
    aoEditar: (() -> Unit)?
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { selected = selecionada },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .height(Tamanho.toque + 4.dp)
                .clip(RoundedCornerShape(14.dp))
                .clickable(role = Role.RadioButton, onClickLabel = "Escolher ${categoria.nome}", onClick = aoEscolher),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(
                        if (selecionada) RoxoHero.copy(alpha = 0.14f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f),
                        RoundedCornerShape(12.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = iconeParaCategoria(categoria.nome, categoria.icone),
                    contentDescription = null,
                    tint = if (selecionada) RoxoHero else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(Tamanho.icone)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = categoria.nome,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (selecionada) FontWeight.Bold else FontWeight.Medium,
                color = if (selecionada) RoxoHero else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (selecionada) {
                Icon(
                    Icons.Outlined.Check,
                    contentDescription = "Escolhida",
                    tint = RoxoHero,
                    modifier = Modifier.size(Tamanho.icone)
                )
            }
        }
        if (aoEditar != null) {
            IconButton(onClick = aoEditar, modifier = Modifier.size(Tamanho.toque)) {
                Icon(
                    Icons.Outlined.Edit,
                    contentDescription = "Editar ${categoria.nome}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(Tamanho.icone)
                )
            }
        }
    }
}
