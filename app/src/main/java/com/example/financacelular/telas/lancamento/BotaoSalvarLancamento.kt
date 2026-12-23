package com.example.financacelular.telas.lancamento

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.financacelular.design.componentes.BotaoPrincipal
import com.example.financacelular.design.tema.RoxoHero
import com.example.financacelular.design.tema.dimens
import com.example.financacelular.dominio.formato.LocalePtBr

/** Texto do campo de valor ("1.234,56") em reais; null se não for um número. */
internal fun valorDigitado(texto: String): Double? = texto.replace(".", "").replace(',', '.').toDoubleOrNull()

/** O botão já diz o que vai gravar: "Salvar R$ 12,00". Sem valor, só "Salvar". */
internal fun textoDoBotaoSalvar(valor: String, recorrente: Boolean): String {
    val valorTexto = valorDigitado(valor)
        ?.takeIf { it > 0.0 }
        ?.let { "R$ " + "%,.2f".format(LocalePtBr, it) }
    return when {
        valorTexto == null -> if (recorrente) "Salvar recorrência" else "Salvar"
        recorrente -> "Salvar recorrência de $valorTexto"
        else -> "Salvar $valorTexto"
    }
}

/** Rodapé fixo da Nova Transação. */
@Composable
internal fun BotaoSalvarLancamento(viewModel: NovaTransacaoViewModel, avisarErro: (String) -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = MaterialTheme.dimens.paddingScreen)
            .padding(top = 6.dp, bottom = 10.dp)
    ) {
        BotaoPrincipal(
            texto = textoDoBotaoSalvar(viewModel.valor, viewModel.ehRecorrente),
            onClick = {
                viewModel.salvar(
                    nomeCategoriaDigitada = "",
                    aoErro = avisarErro,
                    aoSalvarComSucesso = {} // a tela reage a `concluido`
                )
            },
            modifier = Modifier.fillMaxWidth(),
            cor = RoxoHero,
            corConteudo = Color.White
        )
    }
}
