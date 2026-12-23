package com.example.financacelular.telas.assistente

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.financacelular.design.componentes.BotaoPrincipal
import com.example.financacelular.design.componentes.BotaoSecundario
import com.example.financacelular.design.tema.Tamanho
import com.example.financacelular.design.tema.cores
import com.example.financacelular.dominio.formato.rotuloDaData
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.dominio.modelo.Transacao
import com.example.financacelular.ia.conversa.GastoPedido
import com.example.financacelular.ia.conversa.Mensagem
import java.text.NumberFormat
import java.time.LocalDate

/** O lançamento que o cartão do gasto grava: sem data dita na conversa, vale [hoje]. */
internal fun transacaoDoGasto(gasto: GastoPedido, centavos: Long, categoria: Categoria?, hoje: LocalDate) = Transacao(
    valorCentavos = centavos,
    data = gasto.data ?: hoje,
    categoriaId = categoria?.id ?: 0L,
    tipo = TipoTransacao.DESPESA,
    descricao = gasto.descricao.ifEmpty { null },
)

/** Gasto anotado pelo chat: nada é gravado antes de "Registrar" (ou de salvar na folha). */
@Composable
internal fun CartaoDoGasto(
    mensagem: Mensagem,
    categorias: List<Categoria>,
    formato: NumberFormat,
    sugerir: suspend (String) -> Categoria?,
    aoRegistrar: (Transacao) -> Unit,
    aoEditar: (Transacao) -> Unit,
) {
    val gasto = mensagem.gasto ?: return
    val centavos = gasto.valorCentavos ?: return
    // A categoria dita no pedido vence a sugestão
    val categoria by produceState<Categoria?>(null, gasto, categorias) {
        value = categorias.firstOrNull { it.id == gasto.categoriaId } ?: sugerir(gasto.descricao)
    }
    val transacao = transacaoDoGasto(gasto, centavos, categoria, LocalDate.now())
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.widthIn(max = 300.dp).fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            if (!mensagem.registrado) {
                Text(
                    (categoria?.nome ?: "Sem categoria") + " · " + rotuloDaData(transacao.data, LocalDate.now()),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(formato.format(centavos / 100.0), fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text(gasto.descricao.ifEmpty { "Gasto" }, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(12.dp))
            if (mensagem.registrado) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(
                        Icons.Outlined.Check, contentDescription = null, tint = MaterialTheme.cores.textoGanho,
                        modifier = Modifier.size(Tamanho.iconePequeno + 2.dp)
                    )
                    Text("Gasto registrado", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.cores.textoGanho)
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Sem categoria sugerida ou sem descrição, "Registrar" abre a folha para completar
                    BotaoPrincipal(
                        "Registrar",
                        { if (categoria == null || gasto.descricao.isBlank()) aoEditar(transacao) else aoRegistrar(transacao) },
                        Modifier.weight(1f),
                    )
                    BotaoSecundario("Editar", { aoEditar(transacao) }, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}
