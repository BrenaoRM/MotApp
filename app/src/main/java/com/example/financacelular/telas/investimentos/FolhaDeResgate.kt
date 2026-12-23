package com.example.financacelular.telas.investimentos

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.example.financacelular.design.componentes.AtalhosDeValor
import com.example.financacelular.design.componentes.BotaoPrincipal
import com.example.financacelular.design.componentes.CabecalhoDeFolha
import com.example.financacelular.design.componentes.CampoValor
import com.example.financacelular.design.componentes.FolhaApp
import com.example.financacelular.design.componentes.rememberFocoValorAutomatico
import com.example.financacelular.design.tema.Coral
import com.example.financacelular.design.tema.Espaco
import com.example.financacelular.dominio.formato.valorDoTexto
import java.text.NumberFormat

private val PARTES = listOf("25%" to 0.25, "50%" to 0.50, "75%" to 0.75, "Tudo" to 1.0)

/** Resgate de um ativo. O valor digitado fica na tela, para não se perder ao girar. */
@Composable
internal fun FolhaDeResgate(
    ativo: InvestimentoAgrupado,
    valor: String,
    aoMudarValor: (String) -> Unit,
    formatoMoeda: NumberFormat,
    aoResgatar: (Double) -> Unit,
    aoFechar: () -> Unit
) {
    var atalhoResgate by remember { mutableIntStateOf(-1) }
    val valorDigitado = valorDoTexto(valor)

    val focoResgate = rememberFocoValorAutomatico()
    FolhaApp(onDismiss = aoFechar) {
        CabecalhoDeFolha(
            titulo = "Resgatar",
            aoFechar = aoFechar,
            subtitulo = "${ativo.nome} · disponível ${formatoMoeda.format(ativo.valorTotal)}"
        )
        Spacer(modifier = Modifier.height(Espaco.md))
        CampoValor(
            valor = valor,
            aoMudar = { aoMudarValor(it); atalhoResgate = -1 },
            destrutivo = true,
            foco = focoResgate
        )
        Spacer(modifier = Modifier.height(Espaco.md))
        AtalhosDeValor(
            opcoes = PARTES.map { it.first },
            selecionado = atalhoResgate,
            aoSelecionar = { i ->
                atalhoResgate = i
                aoMudarValor(textoDaParte(ativo.valorTotal, PARTES[i].second))
            }
        )
        Spacer(modifier = Modifier.height(Espaco.lg))
        BotaoPrincipal(
            texto = if (valorDigitado > 0) "Resgatar ${formatoMoeda.format(valorDigitado)}" else "Resgatar",
            onClick = { if (valorDigitado > 0) aoResgatar(valorDigitado) },
            modifier = Modifier.fillMaxWidth(),
            cor = Coral,
            corConteudo = Color.White,
        )
        Spacer(modifier = Modifier.height(Espaco.sm))
    }
}
