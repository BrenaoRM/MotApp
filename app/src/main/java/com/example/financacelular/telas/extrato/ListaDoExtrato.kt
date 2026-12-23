package com.example.financacelular.telas.extrato

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.financacelular.design.componentes.EstadoVazio
import com.example.financacelular.design.componentes.espacoParaBarraFlutuante
import com.example.financacelular.design.tema.Tamanho
import com.example.financacelular.design.tema.dimens
import com.example.financacelular.dominio.formato.LocalePtBr
import com.example.financacelular.dominio.modelo.CartaoEntity
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao
import java.text.NumberFormat

/** Cabeçalho com o período, filtros ligados e as três partes: realizados, na fatura em aberto e próximos. */
@Composable
internal fun ListaDoExtrato(
    /** null = ainda carregando. */
    secoes: SecoesDoExtrato?,
    categorias: List<Categoria>,
    cartoes: List<CartaoEntity>,
    textoPesquisa: String,
    cabecalho: @Composable () -> Unit,
    /** Os chips dos filtros ligados; null se não há nenhum. */
    filtrosAtivos: (@Composable () -> Unit)?,
    aoTocar: (Transacao) -> Unit
) {
    val formato = remember { NumberFormat.getCurrencyInstance(LocalePtBr) }
    val realizados = secoes?.realizados.orEmpty()
    val naFatura = secoes?.naFatura.orEmpty()
    val proximos = secoes?.proximos.orEmpty()

    fun LazyListScope.dias(prefixo: String, dias: List<DiaDoExtrato>, pendente: Boolean) {
        items(dias, key = { "$prefixo-${it.data}" }) { dia ->
            GrupoDia(dia = dia, categorias = categorias, cartoes = cartoes, formato = formato, pendente = pendente, aoClicar = aoTocar)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = MaterialTheme.dimens.paddingScreen),
        contentPadding = PaddingValues(
            top = 16.dp,
            bottom = espacoParaBarraFlutuante()
        )
    ) {
        item(key = "cabecalho") { cabecalho() }
        filtrosAtivos?.let { filtros -> item(key = "filtros-ativos") { filtros() } }

        item(key = "titulo-realizados") {
            Spacer(modifier = Modifier.height(28.dp))
            TituloSecao(titulo = "Lançamentos realizados", quantidade = realizados.quantidade())
        }

        if (secoes != null && realizados.isEmpty()) {
            item(key = "vazio") {
                EstadoVazio(
                    icone = Icons.Outlined.SearchOff,
                    mensagem = if (textoPesquisa.isBlank()) {
                        "Nenhuma transação realizada encontrada."
                    } else {
                        "Nenhuma transação encontrada para \"$textoPesquisa\"."
                    }
                )
            }
        }

        dias("r", realizados, pendente = false)

        // ---------- Crédito com a fatura em aberto ----------
        if (naFatura.isNotEmpty()) {
            item(key = "titulo-fatura") {
                Spacer(modifier = Modifier.height(36.dp))
                TituloSecao(
                    titulo = "Na fatura em aberto",
                    quantidade = naFatura.quantidade(),
                    icone = Icons.Outlined.CreditCard
                )
            }

            dias("a", naFatura, pendente = true)
        }

        // ---------- Futuros (data depois de hoje) ----------
        if (proximos.isNotEmpty()) {
            item(key = "titulo-futuros") {
                Spacer(modifier = Modifier.height(36.dp))
                TituloSecao(
                    titulo = "Próximos lançamentos",
                    quantidade = proximos.quantidade(),
                    icone = Icons.Outlined.Schedule
                )
            }

            dias("f", proximos, pendente = true)
        }
    }
}

/** Um chip por filtro ligado; tocar nele tira o filtro. */
@Composable
internal fun ChipsDeFiltro(tipo: TipoTransacao?, categoria: Categoria?, aoTirarTipo: () -> Unit, aoTirarCategoria: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 14.dp)
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (tipo != null) {
            ChipFiltroAtivo(
                texto = if (tipo == TipoTransacao.DESPESA) "Gastos" else "Ganhos",
                aoRemover = aoTirarTipo
            )
        }
        if (categoria != null) {
            ChipFiltroAtivo(
                texto = categoria.nome,
                aoRemover = aoTirarCategoria
            )
        }
    }
}

@Composable
private fun ChipFiltroAtivo(texto: String, aoRemover: () -> Unit) {
    FilterChip(
        selected = true,
        onClick = aoRemover,
        label = { Text(texto, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        trailingIcon = {
            Icon(
                Icons.Outlined.Close,
                contentDescription = "Remover filtro $texto",
                modifier = Modifier.size(Tamanho.iconePequeno)
            )
        },
        shape = RoundedCornerShape(12.dp)
    )
}

@Composable
private fun TituloSecao(
    titulo: String,
    quantidade: Int,
    icone: ImageVector? = null
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (icone != null) {
            Icon(
                icone,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(Tamanho.icone)
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            titulo,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                .padding(horizontal = 9.dp, vertical = 2.dp)
        ) {
            Text(
                quantidade.toString(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
