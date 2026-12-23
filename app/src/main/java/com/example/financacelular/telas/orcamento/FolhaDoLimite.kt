package com.example.financacelular.telas.orcamento

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.financacelular.design.componentes.BlocoDeEscolha
import com.example.financacelular.design.componentes.BotaoPrincipal
import com.example.financacelular.design.componentes.CabecalhoDeFolha
import com.example.financacelular.design.componentes.CampoValor
import com.example.financacelular.design.componentes.FolhaApp
import com.example.financacelular.design.componentes.iconeParaCategoria
import com.example.financacelular.design.componentes.rememberFocoValorAutomatico
import com.example.financacelular.design.tema.Espaco
import com.example.financacelular.design.tema.Tamanho
import com.example.financacelular.design.tema.VerdeOrcamento

/** Definir o limite de [item]; com [escolherCategoria], a pessoa troca de categoria na própria folha. */
@Composable
internal fun FolhaDoLimite(
    itens: List<ItemOrcamento>,
    item: ItemOrcamento?,
    escolherCategoria: Boolean,
    nomeMes: String,
    valor: String,
    aoMudarValor: (String) -> Unit,
    aoEscolher: (ItemOrcamento) -> Unit,
    aoDefinir: () -> Unit,
    aoFechar: () -> Unit
) {
    val focoLimite = rememberFocoValorAutomatico()
    FolhaApp(onDismiss = aoFechar) {
        CabecalhoDeFolha(
            titulo = if (escolherCategoria) "Limite de gastos" else item?.categoria?.nome.orEmpty(),
            aoFechar = aoFechar,
            subtitulo = if (escolherCategoria) nomeMes else "Limite de $nomeMes"
        )
        if (escolherCategoria) {
            Spacer(modifier = Modifier.height(Espaco.md))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(itens) { opcao ->
                    BlocoDeEscolha(
                        selecionado = item?.categoria == opcao.categoria,
                        onClick = { aoEscolher(opcao) }
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = iconeParaCategoria(opcao.categoria.nome, opcao.categoria.icone),
                                contentDescription = null,
                                tint = VerdeOrcamento,
                                modifier = Modifier.size(Tamanho.icone)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                opcao.categoria.nome,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(Espaco.md))
        CampoValor(valor = valor, aoMudar = aoMudarValor, legenda = "Zero remove o limite", foco = focoLimite)
        Spacer(modifier = Modifier.height(Espaco.lg))
        BotaoPrincipal(
            texto = "Definir limite",
            onClick = aoDefinir,
            modifier = Modifier.fillMaxWidth(),
            cor = VerdeOrcamento,
            corConteudo = Color.White,
        )
        Spacer(modifier = Modifier.height(Espaco.sm))
    }
}
