package com.example.financacelular.deteccao

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.financacelular.design.R
import com.example.financacelular.design.componentes.BotaoPrincipal
import com.example.financacelular.design.componentes.BotaoSecundario
import com.example.financacelular.design.componentes.CampoValor
import com.example.financacelular.design.tema.Coral
import com.example.financacelular.design.tema.RoxoHero
import com.example.financacelular.design.tema.Tamanho
import com.example.financacelular.design.tema.Verde
import com.example.financacelular.design.tema.cores
import com.example.financacelular.dominio.deteccao.TransacaoDetectada
import com.example.financacelular.dominio.modelo.FormaPagamento
import com.example.financacelular.dominio.modelo.TipoTransacao
import kotlinx.coroutines.delay

@Composable
internal fun EtapaValor(
    detectada: TransacaoDetectada,
    valor: String,
    corrigindo: Boolean,
    aoCorrigir: () -> Unit,
    aoMudarValor: (String) -> Unit,
    aoConfirmar: () -> Unit,
    erro: String?
) {
    val ehGasto = detectada.tipo == TipoTransacao.DESPESA
    val forma = when (detectada.formaPagamento) {
        FormaPagamento.CARTAO_CREDITO -> "crédito"
        FormaPagamento.DEBITO -> "débito"
        FormaPagamento.DINHEIRO -> "dinheiro"
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        // Pílula do tipo: mesma cor do seletor Gasto/Ganho da Nova Transação
        val corTipo = if (ehGasto) MaterialTheme.cores.textoGasto else MaterialTheme.cores.textoGanho
        Row(
            modifier = Modifier
                .background((if (ehGasto) Coral else Verde).copy(alpha = 0.16f), CircleShape)
                .padding(start = 8.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                if (ehGasto) Icons.Outlined.ArrowDownward else Icons.Outlined.ArrowUpward,
                contentDescription = null,
                tint = corTipo,
                modifier = Modifier.size(Tamanho.iconePequeno)
            )
            Spacer(Modifier.width(4.dp))
            Text(
                if (ehGasto) "Gasto" else "Ganho",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = corTipo
            )
        }
        Text(
            listOfNotNull(detectada.descricao, forma).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
    if (corrigindo) {
        val foco = remember { FocusRequester() }
        LaunchedEffect(Unit) {
            delay(150) // espera a janela ganhar foco para o teclado abrir
            runCatching { foco.requestFocus() }
        }
        CampoValor(valor = valor, aoMudar = aoMudarValor, foco = foco)
    } else {
        // Mesmo molde do CampoValor (R$ pequeno e esmaecido + número grande), para o valor não mudar de forma ao corrigir
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 88.dp).padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "R$ ",
                style = MaterialTheme.typography.displayMedium.copy(fontSize = 20.sp),
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 10.dp)
            )
            Text(
                formatarValorDoPopup(valor),
                style = MaterialTheme.typography.displayMedium.copy(fontSize = 34.sp),
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
    if (erro != null) TextoDeErro(erro)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (!corrigindo) BotaoSecundario("Corrigir", aoCorrigir, modifier = Modifier.weight(0.8f))
        BotaoPrincipal("Confirmar valor", aoConfirmar, modifier = Modifier.weight(1f), cor = RoxoHero)
    }
}
