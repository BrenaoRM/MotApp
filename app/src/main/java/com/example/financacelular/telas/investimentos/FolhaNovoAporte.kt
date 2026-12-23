package com.example.financacelular.telas.investimentos

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.financacelular.design.componentes.BlocoDeEscolha
import com.example.financacelular.design.componentes.BotaoPrincipal
import com.example.financacelular.design.componentes.CabecalhoDeFolha
import com.example.financacelular.design.componentes.CampoApp
import com.example.financacelular.design.componentes.CampoValor
import com.example.financacelular.design.componentes.FolhaApp
import com.example.financacelular.design.componentes.LocalMensagem
import com.example.financacelular.design.componentes.TrocaPorData
import com.example.financacelular.design.componentes.rememberFocoValorAutomatico
import com.example.financacelular.design.tema.AmareloInvestimento
import com.example.financacelular.design.tema.Espaco
import com.example.financacelular.dominio.formato.FORMATO_DATA
import com.example.financacelular.dominio.formato.valorDoTexto
import java.time.LocalDate

private val TIPOS_SUGERIDOS = listOf("Renda Fixa", "Ações", "FIIs", "Tesouro Direto", "Criptomoedas", "Previdência", "Outros")

/** O que está digitado em "Novo aporte"; sobrevive ao giro da tela. */
@Stable
internal class RascunhoDeAporte(
    nome: String = "",
    categoria: String = TIPOS_SUGERIDOS.first(),
    valor: String = "",
    data: LocalDate = LocalDate.now(),
    escolhendoData: Boolean = false
) {
    var nome by mutableStateOf(nome)
    var categoria by mutableStateOf(categoria)
    var valor by mutableStateOf(valor)
    var data by mutableStateOf(data)
    var escolhendoData by mutableStateOf(escolhendoData)

    /** Aporte novo, de hoje; vindo de um ativo, já com o nome e o tipo dele. */
    fun recomecar(ativo: InvestimentoAgrupado? = null) {
        nome = ativo?.nome.orEmpty()
        categoria = ativo?.categoria ?: TIPOS_SUGERIDOS.first()
        valor = ""
        data = LocalDate.now()
    }

    companion object {
        val Salvador = listSaver<RascunhoDeAporte, Any>(
            save = { listOf(it.nome, it.categoria, it.valor, it.data.toEpochDay(), it.escolhendoData) },
            restore = {
                RascunhoDeAporte(it[0] as String, it[1] as String, it[2] as String, LocalDate.ofEpochDay(it[3] as Long), it[4] as Boolean)
            }
        )
    }
}

/** [aoAportar] só é chamado com valor e ativo preenchidos. */
@Composable
internal fun FolhaNovoAporte(rascunho: RascunhoDeAporte, aoAportar: (Double) -> Unit, aoFechar: () -> Unit) {
    val mensagem = LocalMensagem.current
    var outraCategoria by remember {
        mutableStateOf(rascunho.categoria.isNotBlank() && TIPOS_SUGERIDOS.none { it.equals(rascunho.categoria, ignoreCase = true) })
    }
    val focoValor = rememberFocoValorAutomatico()
    FolhaApp(onDismiss = aoFechar) {
        val focusManager = LocalFocusManager.current
        TrocaPorData(
            escolhendo = rascunho.escolhendoData,
            data = rascunho.data,
            aoEscolher = { rascunho.data = it },
            aoVoltar = { rascunho.escolhendoData = false }
        ) {
            Column(Modifier.fillMaxWidth()) {
                CabecalhoDeFolha(titulo = "Novo aporte", aoFechar = aoFechar)
                Spacer(modifier = Modifier.height(Espaco.md))
                CampoValor(valor = rascunho.valor, aoMudar = { rascunho.valor = it }, foco = focoValor)
                Spacer(modifier = Modifier.height(Espaco.sm))
                CampoApp(valor = rascunho.nome, aoMudar = { rascunho.nome = it }, rotulo = "Ativo")
                Spacer(modifier = Modifier.height(Espaco.md))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TIPOS_SUGERIDOS.forEach { sugestao ->
                        BlocoDeEscolha(
                            selecionado = !outraCategoria && rascunho.categoria.equals(sugestao, ignoreCase = true),
                            onClick = { outraCategoria = false; rascunho.categoria = sugestao }
                        ) {
                            Text(sugestao, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }
                    BlocoDeEscolha(
                        selecionado = outraCategoria,
                        onClick = { outraCategoria = true; rascunho.categoria = "" }
                    ) {
                        Text("Outra", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
                if (outraCategoria) {
                    Spacer(modifier = Modifier.height(Espaco.md))
                    CampoApp(valor = rascunho.categoria, aoMudar = { rascunho.categoria = it }, rotulo = "Categoria")
                }
                Spacer(modifier = Modifier.height(Espaco.sm))
                Box {
                    CampoApp(
                        valor = rascunho.data.format(FORMATO_DATA),
                        aoMudar = {},
                        rotulo = "Data",
                        leitura = true,
                        trailingIcon = {
                            Icon(Icons.Outlined.CalendarToday, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .clickable(role = Role.Button, onClickLabel = "Selecionar data") { rascunho.escolhendoData = true }
                    )
                }
                Spacer(modifier = Modifier.height(Espaco.lg))
                BotaoPrincipal(
                    texto = "Aportar",
                    onClick = {
                        val valorDouble = valorDoTexto(rascunho.valor)
                        if (valorDouble <= 0) {
                            // Com o teclado aberto a folha cobre o aviso do topo
                            focusManager.clearFocus()
                            mensagem("Informe o valor", erro = true)
                        } else if (rascunho.nome.isBlank()) {
                            focusManager.clearFocus()
                            mensagem("Informe o ativo", erro = true)
                        } else {
                            aoAportar(valorDouble)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    cor = AmareloInvestimento,
                    corConteudo = Color.White,
                )
                Spacer(modifier = Modifier.height(Espaco.sm))
            }
        }
    }
}
