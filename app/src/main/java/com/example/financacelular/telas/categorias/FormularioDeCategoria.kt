package com.example.financacelular.telas.categorias

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.financacelular.design.componentes.BotaoPrincipal
import com.example.financacelular.design.componentes.BotaoSecundario
import com.example.financacelular.design.componentes.CabecalhoDeFolha
import com.example.financacelular.design.componentes.CampoApp
import com.example.financacelular.design.componentes.iconeParaCategoria
import com.example.financacelular.design.tema.Espaco
import com.example.financacelular.design.tema.Tamanho
import com.example.financacelular.design.tema.cores
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.TipoTransacao

/** Nome e ícone. Os valores moram em [FolhaEditarCategoria], para não se perderem ao confirmar a exclusão. */
@Composable
internal fun FormularioDeCategoria(
    item: ItemCategoria?,
    tipo: TipoTransacao,
    nome: String,
    aoMudarNome: (String) -> Unit,
    repetido: Boolean,
    icone: String?,
    aoMudarIcone: (String?) -> Unit,
    cor: Color,
    aoFechar: () -> Unit,
    aoExcluir: () -> Unit,
    aoSalvar: () -> Unit
) {
    val sistema = item?.sistema == true
    Column(modifier = Modifier.fillMaxWidth()) {
        CabecalhoDeFolha(
            titulo = if (item == null) "Nova categoria" else "Editar categoria",
            aoFechar = aoFechar,
            subtitulo = if (tipo == TipoTransacao.DESPESA) "Gasto" else "Ganho"
        )
        Spacer(modifier = Modifier.height(Espaco.lg))

        CampoApp(
            valor = nome,
            aoMudar = aoMudarNome,
            rotulo = "Nome",
            habilitado = !sistema,
            isError = repetido,
            textoApoio = if (repetido) "Já existe uma categoria com esse nome" else null,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done)
        )

        Spacer(modifier = Modifier.height(Espaco.md))
        Text(
            "Ícone",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(Espaco.xs))
        GradeDeIcones(selecionado = icone, aoSelecionar = aoMudarIcone, cor = cor)

        if (icone == null) {
            Spacer(modifier = Modifier.height(Espaco.sm))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    iconeParaCategoria(nome.trim()),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(Tamanho.iconePequeno)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    "Automático: o ícone sugerido pelo nome",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (sistema) {
            Spacer(modifier = Modifier.height(Espaco.sm))
            Text(
                "Categoria do sistema: o pagamento de cartão usa o nome, então só o ícone pode mudar.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else if (item != null && item.emUso) {
            Spacer(modifier = Modifier.height(Espaco.sm))
            Text(
                "Em uso por ${item.usoEmTexto()}.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(Espaco.xl))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Espaco.md)
        ) {
            if (item != null && !sistema) {
                BotaoSecundario(
                    texto = "Excluir",
                    onClick = aoExcluir,
                    modifier = Modifier.weight(1f),
                    cor = MaterialTheme.cores.textoGasto
                )
            }
            BotaoPrincipal(
                texto = "Salvar",
                onClick = aoSalvar,
                modifier = Modifier.weight(1f),
                cor = cor,
                corConteudo = Color.White,
                enabled = nome.isNotBlank() && !repetido
            )
        }
        Spacer(modifier = Modifier.height(Espaco.sm))
    }
}
