package com.example.financacelular.telas.assistente

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.Transacao
import com.example.financacelular.ia.calculos.Fato
import com.example.financacelular.ia.conversa.Mensagem
import java.text.NumberFormat

/** As mensagens da conversa e o que vem depois delas ([fim]). Os índices são a posição da mensagem. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ListaDaConversa(
    conversa: List<Mensagem>,
    fim: FimDaConversa,
    pensando: Boolean,
    categorias: List<Categoria>,
    formato: NumberFormat,
    estadoLista: LazyListState,
    sugerirCategoria: suspend (String) -> Categoria?,
    aoRegistrar: (Int, Transacao) -> Unit,
    aoEditar: (Int, Transacao) -> Unit,
    aoNaoEraIsso: (Int) -> Unit,
    aoVerFontes: (List<Fato>) -> Unit,
    aoPerguntar: (String) -> Unit,
    modifier: Modifier
) {
    LazyColumn(
        state = estadoLista,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
    ) {
        itemsIndexed(conversa) { i, m ->
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val aindaEscrevendo = i == conversa.lastIndex && !m.deUsuario && pensando
                if (m.texto.isNotEmpty()) {
                    Balao(
                        m,
                        parcial = if (aindaEscrevendo) fim.parcial else "",
                        aoTocar = m.fontes.takeIf { it.isNotEmpty() }?.let { f -> { aoVerFontes(f) } },
                    )
                }
                if (m.gasto?.valorCentavos != null) {
                    CartaoDoGasto(
                        mensagem = m,
                        categorias = categorias,
                        formato = formato,
                        sugerir = sugerirCategoria,
                        aoRegistrar = { aoRegistrar(i, it) },
                        aoEditar = { aoEditar(i, it) },
                    )
                }
                if (i == conversa.lastIndex && !m.deUsuario && !m.registrado && !pensando) {
                    NaoEraIsso(m.marcada) { aoNaoEraIsso(i) }
                }
            }
        }
        if (fim.consultando != null) item { AvisoDeConsulta(fim.consultando) }
        if (fim.parcialSolta) item { Balao(Mensagem(false, ""), parcial = fim.parcial) }
        if (fim.aPensar) item { BalaoPensando() }
        if (fim.opcoes.isNotEmpty()) {
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    fim.opcoes.forEach { o -> Pilula(o) { aoPerguntar(o) } }
                }
            }
        }
    }
}
