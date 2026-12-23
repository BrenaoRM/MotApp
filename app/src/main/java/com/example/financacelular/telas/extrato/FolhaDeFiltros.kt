package com.example.financacelular.telas.extrato

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.financacelular.design.componentes.BotaoPrincipal
import com.example.financacelular.design.componentes.BotaoSecundario
import com.example.financacelular.design.componentes.CabecalhoDeFolha
import com.example.financacelular.design.componentes.CampoApp
import com.example.financacelular.design.componentes.FolhaApp
import com.example.financacelular.design.componentes.SeletorQuadrado
import com.example.financacelular.design.tema.Espaco
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.TipoTransacao

/** Filtros do Extrato; valem na hora, "Aplicar" só fecha. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FolhaDeFiltros(
    tipo: TipoTransacao?,
    aoMudarTipo: (TipoTransacao?) -> Unit,
    categorias: List<Categoria>,
    categoria: Categoria?,
    aoMudarCategoria: (Long?) -> Unit,
    aoFechar: () -> Unit
) {
    var expandido by remember { mutableStateOf(false) }
    FolhaApp(onDismiss = aoFechar) {
        CabecalhoDeFolha(titulo = "Filtros", aoFechar = aoFechar)
        Spacer(modifier = Modifier.height(Espaco.md))

        SeletorQuadrado(
            opcoes = listOf("Todas", "Gastos", "Ganhos"),
            indiceSelecionado = when (tipo) {
                TipoTransacao.DESPESA -> 1
                TipoTransacao.RECEITA -> 2
                else -> 0
            },
            aoSelecionar = { indice ->
                aoMudarTipo(when (indice) {
                    1 -> TipoTransacao.DESPESA
                    2 -> TipoTransacao.RECEITA
                    else -> null
                })
            }
        )

        Spacer(modifier = Modifier.height(Espaco.md))
        ExposedDropdownMenuBox(
            expanded = expandido,
            onExpandedChange = { expandido = it }
        ) {
            CampoApp(
                valor = categoria?.nome ?: "Todas as categorias",
                aoMudar = {},
                rotulo = "Categoria",
                leitura = true,
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandido) },
                modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
            )
            ExposedDropdownMenu(
                expanded = expandido,
                onDismissRequest = { expandido = false }
            ) {
                DropdownMenuItem(
                    text = { Text("Todas as categorias") },
                    onClick = { aoMudarCategoria(null); expandido = false }
                )
                categorias.forEach { opcao ->
                    DropdownMenuItem(
                        text = { Text(opcao.nome) },
                        onClick = { aoMudarCategoria(opcao.id); expandido = false }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(32.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            BotaoSecundario(
                texto = "Limpar filtros",
                onClick = {
                    aoMudarTipo(null)
                    aoMudarCategoria(null)
                },
                modifier = Modifier.weight(1f)
            )
            BotaoPrincipal(
                texto = "Aplicar",
                onClick = aoFechar,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(Espaco.lg))
    }
}
