package com.example.financacelular.telas.lancamento

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.financacelular.design.componentes.BlocoDeEscolha
import com.example.financacelular.design.componentes.iconeParaCategoria
import com.example.financacelular.design.tema.RoxoHero
import com.example.financacelular.design.tema.Tamanho
import com.example.financacelular.dominio.modelo.Categoria

private const val COLUNAS_DA_GRADE = 4

/** Grade de categorias com o ladrilho "Todas" no fim; o ✦ marca a que a IA sugeriu. */
@Composable
internal fun SecaoDeCategorias(
    categorias: List<Categoria>,
    escolhidaId: Long?,
    sugeridaPelaIaId: Long?,
    aoEscolher: (Categoria) -> Unit,
    aoVerTodas: () -> Unit
) {
    SecaoCard {
        Text("Categoria", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        val ladrilhos = categorias.size + 1
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            (0 until ladrilhos).chunked(COLUNAS_DA_GRADE).forEach { linha ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    linha.forEach { posicao ->
                        if (posicao < categorias.size) {
                            val categoria = categorias[posicao]
                            LadrilhoDeEscolha(
                                texto = categoria.nome,
                                icone = iconeParaCategoria(categoria.nome, categoria.icone),
                                selecionado = escolhidaId == categoria.id,
                                sugeridaPelaIa = sugeridaPelaIaId == categoria.id,
                                aoClicar = { aoEscolher(categoria) },
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            LadrilhoDeEscolha(
                                texto = "Todas",
                                icone = Icons.Outlined.MoreHoriz,
                                selecionado = false,
                                aoClicar = aoVerTodas,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    repeat(COLUNAS_DA_GRADE - linha.size) { Spacer(modifier = Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** Ladrilho da grade de categorias: ícone em cima, nome embaixo, 76dp de altura. */
@Composable
private fun LadrilhoDeEscolha(
    texto: String,
    icone: ImageVector,
    selecionado: Boolean,
    aoClicar: () -> Unit,
    modifier: Modifier = Modifier,
    sugeridaPelaIa: Boolean = false
) {
    BlocoDeEscolha(
        selecionado = selecionado,
        onClick = aoClicar,
        modifier = modifier.height(76.dp)
    ) {
      Box(modifier = Modifier.fillMaxSize()) {
        // ✦ no canto de cima à direita do ladrilho (5dp do topo, 6dp da direita; o bloco já tem 9dp e 12dp de respiro)
        if (sugeridaPelaIa) {
            Icon(
                imageVector = EstrelaSugerida,
                contentDescription = "Sugerida",
                tint = RoxoHero,
                modifier = Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-4).dp).size(12.dp)
            )
        }
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icone,
                contentDescription = null,
                tint = if (selecionado) RoxoHero else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(Tamanho.iconeGrande)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = texto,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (selecionado) FontWeight.Bold else FontWeight.Medium,
                color = if (selecionado) RoxoHero else MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                // Uma palavra só fica em 1 linha e encolhe para caber, em vez de quebrar no meio ("Alimentaçã/o")
                maxLines = if (' ' in texto) 2 else 1,
                autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = MaterialTheme.typography.labelMedium.fontSize),
                overflow = TextOverflow.Ellipsis
            )
        }
      }
    }
}

/** Estrela de 4 pontas (✦) que marca a categoria sugerida pela IA. */
private val EstrelaSugerida: ImageVector = ImageVector.Builder(
    defaultWidth = 12.dp, defaultHeight = 12.dp, viewportWidth = 24f, viewportHeight = 24f
).apply {
    path(fill = SolidColor(Color.Black)) {
        moveTo(12f, 2f); lineTo(14.4f, 9.6f); lineTo(22f, 12f); lineTo(14.4f, 14.4f)
        lineTo(12f, 22f); lineTo(9.6f, 14.4f); lineTo(2f, 12f); lineTo(9.6f, 9.6f); close()
    }
}.build()
