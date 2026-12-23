package com.example.financacelular.telas.assistente

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.financacelular.design.componentes.BotaoPrincipal
import com.example.financacelular.design.componentes.BotaoSecundario
import com.example.financacelular.design.componentes.CabecalhoDeFolha
import com.example.financacelular.design.componentes.FolhaApp
import com.example.financacelular.design.componentes.LinhaDeDetalhe
import com.example.financacelular.design.componentes.ValorDoHero
import com.example.financacelular.design.tema.Tamanho
import com.example.financacelular.design.tema.cores
import com.example.financacelular.dominio.formato.LocalePtBr
import com.example.financacelular.ia.calculos.AnaliseDoAssistente
import com.example.financacelular.ia.calculos.AtipicoParaTela
import com.example.financacelular.ia.calculos.Recomendacao
import java.text.NumberFormat
import java.time.format.DateTimeFormatter

@Composable
internal fun FolhaDaRecomendacao(r: Recomendacao, formato: NumberFormat, aoFechar: () -> Unit) {
    FolhaApp(onDismiss = aoFechar) {
        CabecalhoDeFolha(r.titulo, aoFechar)
        Spacer(modifier = Modifier.height(8.dp))
        if (r.economiaMensalCentavos > 0) {
            Row(verticalAlignment = Alignment.Bottom) {
                ValorDoHero("~" + formato.format(r.economiaMensalCentavos / 100.0), Modifier.weight(1f, fill = false))
                Text(
                    " /mês (estimativa)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
        Text(
            protegido(r.detalhe),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text("Por que estou vendo isso?", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(6.dp))
        Text(protegido(r.porQue), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.height(20.dp))
        BotaoSecundario("Entendi", aoFechar, modifier = Modifier.fillMaxWidth())
        Spacer(modifier = Modifier.height(10.dp))
    }
}

@Composable
internal fun FolhaDoAtipico(
    item: AtipicoParaTela,
    formato: NumberFormat,
    aoFechar: () -> Unit,
    aoVerLancamento: () -> Unit,
    aoEstaCerto: () -> Unit,
) {
    val a = item.atipico
    val formatoData = remember { DateTimeFormatter.ofPattern("d MMM yyyy", LocalePtBr) }
    FolhaApp(onDismiss = aoFechar) {
        CabecalhoDeFolha(item.descricao, aoFechar)
        Spacer(modifier = Modifier.height(8.dp))
        ValorDoHero(formato.format(a.valorCentavos / 100.0))
        Spacer(modifier = Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.Top) {
            Icon(
                Icons.Outlined.Warning, contentDescription = null, tint = MaterialTheme.cores.alerta,
                modifier = Modifier.padding(top = 2.dp).size(Tamanho.iconePequeno + 2.dp)
            )
            Spacer(modifier = Modifier.size(8.dp))
            Text(
                AnaliseDoAssistente.textoDoMotivo(a),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.cores.alerta
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        LinhaDeDetalhe("Data", formatoData.format(item.data))
        LinhaDeDetalhe("Categoria", item.nomeCategoria)
        a.valorReferenciaCentavos?.let { LinhaDeDetalhe("Valor típico", formato.format(it / 100.0)) }
        Spacer(modifier = Modifier.height(20.dp))
        BotaoPrincipal("Ver lançamento", aoVerLancamento, modifier = Modifier.fillMaxWidth())
        Spacer(modifier = Modifier.height(8.dp))
        BotaoSecundario("Está certo", aoEstaCerto, modifier = Modifier.fillMaxWidth())
        Spacer(modifier = Modifier.height(10.dp))
    }
}
