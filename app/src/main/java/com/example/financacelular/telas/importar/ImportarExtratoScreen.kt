package com.example.financacelular.telas.importar

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.financacelular.design.componentes.BotaoPrincipal
import com.example.financacelular.design.componentes.CabecalhoPadrao
import com.example.financacelular.design.componentes.LocalMensagem
import com.example.financacelular.design.tema.RoxoHero
import com.example.financacelular.design.tema.Tamanho
import com.example.financacelular.design.tema.cores
import com.example.financacelular.design.tema.dimens
import com.example.financacelular.dominio.formato.FORMATO_DIA_MES
import com.example.financacelular.dominio.formato.LocalePtBr
import com.example.financacelular.dominio.importacao.Aviso
import com.example.financacelular.dominio.importacao.NaturezaContabil
import com.example.financacelular.dominio.modelo.TipoTransacao
import com.example.financacelular.telas.categorias.FolhaEditarCategoria
import com.example.financacelular.telas.categorias.FolhaTodasCategorias
import java.text.NumberFormat

internal fun textoDoAviso(aviso: Aviso): String = when (aviso) {
    Aviso.INVESTIMENTO -> "investimento — não é gasto"
    Aviso.FATURA -> "pagamento de fatura — já contado no cartão"
    Aviso.MINHA_CONTA -> "transferência entre suas contas"
    Aviso.JA_IMPORTADO -> "já importado"
    Aviso.POSSIVEL_DUPLICATA -> "possível duplicata"
    Aviso.SINAL_INCONSISTENTE -> "valor e descrição não batem"
    Aviso.PESSOA -> "transferência para pessoa"
}

/** Revisão do extrato escolhido: marca as linhas, ajusta categorias e grava os lançamentos. */
@Composable
fun ImportarExtratoScreen(
    viewModel: ImportarExtratoViewModel = viewModel(factory = ImportarExtratoViewModel.Fabrica),
    aoVoltar: () -> Unit = {}
) {
    val estado by viewModel.estado.collectAsStateWithLifecycle()
    val mensagem = LocalMensagem.current
    val atual = estado

    LaunchedEffect(atual) {
        if (atual is EstadoImportacao.Concluido) {
            mensagem(if (atual.quantidade == 1) "1 lançamento importado" else "${atual.quantidade} lançamentos importados")
            aoVoltar()
        }
    }

    val subtitulo = (atual as? EstadoImportacao.Revisao)?.let {
        "${it.itens.size} linhas · ${it.selecionadas} selecionadas" + when (it.linhasIgnoradas) {
            0 -> ""
            1 -> " · 1 linha ignorada"
            else -> " · ${it.linhasIgnoradas} linhas ignoradas"
        }
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = MaterialTheme.dimens.paddingScreen)
    ) {
        CabecalhoPadrao("Importar extrato", subtitulo = subtitulo, aoVoltar = aoVoltar)
        Spacer(modifier = Modifier.height(8.dp))
        when (atual) {
            EstadoImportacao.Carregando, is EstadoImportacao.Concluido -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) { CircularProgressIndicator(color = RoxoHero) }

            is EstadoImportacao.Erro -> Box(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    atual.mensagem,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }

            is EstadoImportacao.Revisao -> Revisao(atual, viewModel)
        }
    }
}

@Composable
private fun Revisao(revisao: EstadoImportacao.Revisao, viewModel: ImportarExtratoViewModel) {
    // Índice da linha cujo seletor de categoria está aberto
    var escolhendo by rememberSaveable { mutableStateOf<Int?>(null) }
    // Índice da linha para a qual uma categoria nova está sendo criada, e o nome digitado na busca
    var criandoPara by rememberSaveable { mutableStateOf<Int?>(null) }
    var nomeNovaCategoria by rememberSaveable { mutableStateOf("") }
    val formato = remember { NumberFormat.getCurrencyInstance(LocalePtBr) }
    val faltaCategoria = revisao.itens.any { it.marcado && it.categoriaId == null }

    Column(modifier = Modifier.fillMaxSize()) {
        if (revisao.linhasIgnoradas > 0) {
            Text(
                "Linhas ignoradas: formato inválido ou identificador repetido",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.cores.alerta,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(bottom = 8.dp)
        ) {
            itemsIndexed(revisao.itens, key = { _, item -> item.sugestao.linha.identificador }) { indice, item ->
                LinhaDeRevisao(
                    item = item,
                    nomeDaCategoria = revisao.categorias.firstOrNull { it.id == item.categoriaId }?.nome,
                    valor = formato.format(item.sugestao.linha.valorCentavos / 100.0),
                    aoAlternar = { viewModel.alternar(indice) },
                    aoEscolherCategoria = { escolhendo = indice },
                    aoMarcarMinhaConta = { viewModel.marcarMinhaConta(indice, it) },
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val aviso = revisao.mensagemDeErro ?: if (faltaCategoria) "Escolha a categoria das linhas marcadas" else null
            if (aviso != null) {
                Text(
                    aviso,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (revisao.mensagemDeErro != null) MaterialTheme.cores.textoGasto else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center
                )
            }
            val m = revisao.selecionadas
            BotaoPrincipal(
                texto = if (revisao.salvando) "Salvando..." else if (m == 1) "Salvar 1 lançamento" else "Salvar $m lançamentos",
                onClick = viewModel::salvar,
                enabled = revisao.podeSalvar,
                cor = RoxoHero,
                modifier = Modifier.fillMaxWidth()
            )
            if (revisao.recalculando) {
                CircularProgressIndicator(color = RoxoHero, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            }
        }
    }

    val indiceAberto = escolhendo
    val aberto = indiceAberto?.let { revisao.itens.getOrNull(it) }
    if (indiceAberto != null && aberto != null && criandoPara == null) {
        FolhaTodasCategorias(
            categorias = revisao.categorias.filter { it.tipo == aberto.sugestao.tipo }.sortedBy { it.nome.lowercase() },
            selecionadaId = aberto.categoriaId,
            aoEscolher = {
                viewModel.escolherCategoria(indiceAberto, it.id)
                escolhendo = null
            },
            aoCriar = { nomeBuscado ->
                nomeNovaCategoria = nomeBuscado
                criandoPara = indiceAberto
                escolhendo = null
            },
            aoFechar = { escolhendo = null }
        )
    }

    val indiceCriando = criandoPara
    val linhaCriando = indiceCriando?.let { revisao.itens.getOrNull(it) }
    if (indiceCriando != null && linhaCriando != null) {
        FolhaEditarCategoria(
            item = null,
            tipoNova = linhaCriando.sugestao.tipo,
            nomesDoTipo = revisao.categorias.filter { it.tipo == linhaCriando.sugestao.tipo }.map { it.nome },
            aoSalvar = { nome, icone ->
                viewModel.criarCategoria(indiceCriando, nome, icone)
                criandoPara = null
            },
            aoExcluir = {},
            aoFechar = { criandoPara = null },
            cor = RoxoHero,
            nomeInicial = nomeNovaCategoria
        )
    }
}

@Composable
private fun LinhaDeRevisao(
    item: ItemDeRevisao,
    nomeDaCategoria: String?,
    valor: String,
    aoAlternar: () -> Unit,
    aoEscolherCategoria: () -> Unit,
    aoMarcarMinhaConta: (Boolean) -> Unit,
) {
    val s = item.sugestao
    val bloqueada = s.bloqueada
    val ehTransferencia = s.estabelecimento != null && s.natureza.natureza.let {
        it == NaturezaContabil.TRANSFERENCIA_ENTRADA || it == NaturezaContabil.TRANSFERENCIA_SAIDA
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (bloqueada) 0.55f else 1f)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.Top
    ) {
        Checkbox(checked = item.marcado, onCheckedChange = { aoAlternar() }, enabled = !bloqueada)
        Column(modifier = Modifier.weight(1f).padding(top = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    s.linha.data.format(FORMATO_DIA_MES),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    s.linha.descricao,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    valor,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (s.tipo == TipoTransacao.DESPESA) MaterialTheme.cores.textoGasto else MaterialTheme.cores.textoGanho
                )
            }
            if (!bloqueada) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = RoxoHero.copy(alpha = 0.12f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(
                                role = Role.Button,
                                onClickLabel = "Escolher categoria",
                                onClick = aoEscolherCategoria
                            )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                nomeDaCategoria ?: "Escolher categoria",
                                style = MaterialTheme.typography.labelMedium,
                                color = RoxoHero,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Icon(
                                Icons.Outlined.ExpandMore,
                                contentDescription = null,
                                tint = RoxoHero,
                                modifier = Modifier.size(Tamanho.iconePequeno)
                            )
                        }
                    }
                    if (s.incerta) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "⚠ confira a categoria",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.cores.alerta
                        )
                    }
                }
            }
            val aviso = s.aviso
            if (aviso != null) {
                Text(
                    textoDoAviso(aviso),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            if (ehTransferencia) {
                val propria = s.aviso == Aviso.MINHA_CONTA
                Text(
                    if (propria) "Não é transferência entre minhas contas" else "Transferência entre minhas contas",
                    style = MaterialTheme.typography.labelMedium,
                    color = RoxoHero,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(role = Role.Button) { aoMarcarMinhaConta(!propria) }
                        .padding(vertical = 6.dp)
                )
            }
        }
    }
}
