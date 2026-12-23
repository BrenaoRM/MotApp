package com.example.financacelular.telas.recorrentes

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.example.financacelular.design.componentes.BotaoSecundario
import com.example.financacelular.design.componentes.CabecalhoDeFolha
import com.example.financacelular.design.componentes.LinhaDeDetalhe
import com.example.financacelular.design.componentes.ValorDoHero
import com.example.financacelular.design.tema.Espaco
import com.example.financacelular.design.tema.cores
import com.example.financacelular.dominio.modelo.DespesaRecorrente
import com.example.financacelular.dominio.modelo.FormaPagamento
import com.example.financacelular.dominio.modelo.TipoTransacao
import java.text.NumberFormat
import java.time.LocalDate

@Composable
internal fun DetalheDaRecorrencia(
    item: DespesaRecorrente,
    cartaoNome: String?,
    formatoMoeda: NumberFormat,
    aoFechar: () -> Unit,
    aoCancelar: () -> Unit
) {
    val ehReceita = item.tipo == TipoTransacao.RECEITA
    val hoje = remember { LocalDate.now() }

    Column(modifier = Modifier.fillMaxWidth()) {
        CabecalhoDeFolha(
            titulo = item.nome,
            aoFechar = aoFechar,
            subtitulo = if (ehReceita) "Receita fixa mensal" else "Cobrança mensal"
        )
        Spacer(modifier = Modifier.height(Espaco.lg))
        ValorDoHero(formatoMoeda.format(item.valor))
        Text(
            "por mês",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(Espaco.md))

        LinhaDeDetalhe("Dia do mês", "Todo dia ${item.diaDoMes}")
        LinhaDeDetalhe("Ativa há", tempoAtivo(item.dataCriacao, hoje))
        LinhaDeDetalhe(
            if (ehReceita) "Total já recebido (estimado)" else "Total já pago (estimado)",
            formatoMoeda.format(totalEstimado(item, hoje))
        )
        if (cartaoNome != null) {
            LinhaDeDetalhe(if (item.formaPagamento == FormaPagamento.DEBITO) "Pagamento" else "Cartão", cartaoNome)
        }

        Spacer(modifier = Modifier.height(Espaco.xl))
        BotaoSecundario(
            texto = "Cancelar recorrência",
            onClick = aoCancelar,
            modifier = Modifier.fillMaxWidth(),
            cor = MaterialTheme.cores.textoGasto,
        )
        Spacer(modifier = Modifier.height(Espaco.lg))
    }
}
