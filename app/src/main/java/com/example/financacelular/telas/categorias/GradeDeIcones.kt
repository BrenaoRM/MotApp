package com.example.financacelular.telas.categorias

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.financacelular.design.componentes.IconesDeCategoria
import com.example.financacelular.design.tema.Tamanho

private const val ICONES_POR_LINHA = 6

/** Grade de ícones: "Automático" primeiro, depois os de [IconesDeCategoria], [ICONES_POR_LINHA] por linha. */
@Composable
internal fun GradeDeIcones(selecionado: String?, aoSelecionar: (String?) -> Unit, cor: Color) {
    val opcoes: List<Triple<String?, ImageVector, String>> =
        listOf(Triple(null, Icons.Outlined.AutoAwesome, "Automático")) +
            IconesDeCategoria.map { Triple<String?, ImageVector, String>(it.chave, it.icone, it.rotulo) }
    val forma = RoundedCornerShape(12.dp)

    Column(modifier = Modifier.fillMaxWidth()) {
        opcoes.chunked(ICONES_POR_LINHA).forEach { linha ->
            Row(modifier = Modifier.fillMaxWidth()) {
                linha.forEach { (chave, icone, rotulo) ->
                    val ativo = chave == selecionado
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(Tamanho.toque)
                            .clip(forma)
                            .then(if (ativo) Modifier.border(1.dp, cor, forma) else Modifier)
                            .selectable(selected = ativo, role = Role.RadioButton, onClick = { aoSelecionar(chave) }),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            icone,
                            contentDescription = rotulo,
                            tint = if (ativo) cor else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(Tamanho.iconeGrande)
                        )
                    }
                }
                // completa a última linha para as células manterem a mesma largura
                repeat(ICONES_POR_LINHA - linha.size) { Spacer(modifier = Modifier.weight(1f)) }
            }
        }
    }
}
