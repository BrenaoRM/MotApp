package com.example.financacelular.telas.lancamento

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import com.example.financacelular.design.componentes.BotaoPrincipal
import com.example.financacelular.design.componentes.BotaoSecundario
import com.example.financacelular.design.componentes.CabecalhoDeFolha
import com.example.financacelular.design.componentes.CampoApp
import com.example.financacelular.design.componentes.CampoValor
import com.example.financacelular.design.componentes.LocalMensagem
import com.example.financacelular.design.tema.Espaco
import com.example.financacelular.design.tema.cores
import com.example.financacelular.dominio.formato.valorDoTexto
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.TipoTransacao
import java.time.LocalDate

/** Os campos da folha de edição. Os valores moram em [BottomSheetEditarTransacao], para não se perderem ao confirmar. */
@Composable
internal fun FormularioDoLancamento(
    nova: Boolean,
    tipo: TipoTransacao,
    valor: String,
    aoMudarValor: (String) -> Unit,
    descricao: String,
    aoMudarDescricao: (String) -> Unit,
    categorias: List<Categoria>,
    categoria: Categoria?,
    aoEscolherCategoria: (Categoria) -> Unit,
    data: LocalDate,
    aoAbrirData: () -> Unit,
    aoFechar: () -> Unit,
    aoExcluir: () -> Unit,
    aoSalvar: () -> Unit
) {
    // Lido dentro da folha, que é uma janela própria: o de fora não tira o foco dos campos daqui
    val focusManager = LocalFocusManager.current
    val mensagem = LocalMensagem.current
    Column(modifier = Modifier.fillMaxWidth()) {
        CabecalhoDeFolha(
            titulo = if (nova) "Novo lançamento" else "Editar lançamento",
            aoFechar = aoFechar,
            subtitulo = if (tipo == TipoTransacao.DESPESA) "Gasto" else "Ganho"
        )
        Spacer(modifier = Modifier.height(Espaco.md))

        CampoValor(valor = valor, aoMudar = aoMudarValor)
        Spacer(modifier = Modifier.height(Espaco.sm))

        CampoApp(valor = descricao, aoMudar = aoMudarDescricao, rotulo = "Descrição")
        Spacer(modifier = Modifier.height(Espaco.sm))

        MenuDeCategorias(categorias, categoria, aoEscolherCategoria)
        Spacer(modifier = Modifier.height(Espaco.sm))

        CampoData(
            data = data,
            descricao = "Selecionar data",
            aoAbrir = aoAbrirData,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(Espaco.lg))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            BotaoSecundario(
                texto = if (nova) "Cancelar" else "Excluir",
                onClick = {
                    focusManager.clearFocus()
                    if (nova) aoFechar() else aoExcluir()
                },
                modifier = Modifier.weight(1f),
                cor = if (nova) MaterialTheme.colorScheme.onSurface else MaterialTheme.cores.textoGasto,
            )
            BotaoPrincipal(
                texto = "Salvar",
                onClick = {
                    // Com o teclado aberto a folha cobre o aviso do topo
                    if (valorDoTexto(valor) <= 0) {
                        focusManager.clearFocus()
                        mensagem("Informe o valor", erro = true)
                    } else if (descricao.isBlank()) {
                        focusManager.clearFocus()
                        mensagem("Informe a descrição", erro = true)
                    } else {
                        aoSalvar()
                    }
                },
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(Espaco.lg))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MenuDeCategorias(categorias: List<Categoria>, escolhida: Categoria?, aoEscolher: (Categoria) -> Unit) {
    var expandido by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expandido,
        onExpandedChange = { expandido = it }
    ) {
        CampoApp(
            valor = escolhida?.nome ?: "",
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
            categorias.forEach { categoria ->
                DropdownMenuItem(
                    text = { Text(categoria.nome) },
                    onClick = {
                        aoEscolher(categoria)
                        expandido = false
                    }
                )
            }
        }
    }
}
