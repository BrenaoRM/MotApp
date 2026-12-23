package com.example.financacelular.deteccao

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.financacelular.design.R
import com.example.financacelular.design.componentes.BotaoPrincipal
import com.example.financacelular.design.componentes.BotaoSecundario
import com.example.financacelular.design.tema.RoxoHero
import com.example.financacelular.design.tema.Tamanho
import com.example.financacelular.design.tema.cores
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.FormaPagamento
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.telas.lancamento.NovaTransacaoViewModel

/** Resumo antes de gravar; tocar numa linha volta à etapa dela. */
@Composable
internal fun EtapaConfirmar(
    viewModel: NovaTransacaoViewModel,
    cartao: String?,
    escolheuCartao: Boolean,
    erro: String?,
    salvando: Boolean,
    aoEditar: (EtapaDoPopup) -> Unit,
    aoCancelar: () -> Unit,
    aoSalvar: () -> Unit
) {
    val ehGasto = viewModel.tipo == TipoTransacao.DESPESA
    val pagamento = when (viewModel.formaPagamento) {
        // Quando há uma linha própria para o cartão, o subtítulo só diz "Crédito"
        FormaPagamento.CARTAO_CREDITO -> "Crédito" + (if (escolheuCartao) "" else cartao?.let { " · $it" } ?: "")
        FormaPagamento.DEBITO -> "Débito"
        FormaPagamento.DINHEIRO -> "Dinheiro"
    }
    Text("Confirmar lançamento", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
    ) {
        LinhaDoResumo(
            "Valor",
            (if (ehGasto) "− " else "+ ") + "R$ ${formatarValorDoPopup(viewModel.valor)}",
            if (ehGasto) MaterialTheme.cores.textoGasto else MaterialTheme.cores.textoGanho,
            subtitulo = pagamento
        ) { aoEditar(EtapaDoPopup.VALOR) }
        DivisorDoResumo()
        LinhaDoResumo("Descrição", viewModel.descricao) { aoEditar(EtapaDoPopup.DESCRICAO) }
        DivisorDoResumo()
        LinhaDoResumo("Categoria", viewModel.categoriaSelecionada?.nome ?: "Escolher") { aoEditar(EtapaDoPopup.CATEGORIA) }
        if (escolheuCartao) {
            DivisorDoResumo()
            LinhaDoResumo("Cartão", cartao ?: "Escolher") { aoEditar(EtapaDoPopup.CARTAO) }
        }
    }
    if (erro != null) TextoDeErro(erro)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        BotaoSecundario("Cancelar", aoCancelar, modifier = Modifier.weight(0.8f))
        BotaoPrincipal(
            "Salvar R$ ${formatarValorDoPopup(viewModel.valor)}",
            aoSalvar,
            modifier = Modifier.weight(1f),
            cor = RoxoHero,
            enabled = !salvando
        )
    }
}

@Composable
private fun DivisorDoResumo() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outline))
}

@Composable
private fun LinhaDoResumo(
    rotulo: String,
    valor: String,
    corValor: Color = Color.Unspecified,
    subtitulo: String? = null,
    onClick: (() -> Unit)?
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 46.dp)
            .then(
                if (onClick != null) Modifier.clickable(onClickLabel = "Editar $rotulo", role = Role.Button, onClick = onClick)
                else Modifier
            )
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            rotulo,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(80.dp)
        )
        Column(modifier = Modifier.weight(1f).padding(vertical = 8.dp)) {
            Text(
                valor,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = corValor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitulo != null) {
                Text(
                    subtitulo,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (onClick != null) {
            Icon(
                Icons.Outlined.ChevronRight,
                contentDescription = "Editar",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(Tamanho.iconePequeno)
            )
        }
    }
}
