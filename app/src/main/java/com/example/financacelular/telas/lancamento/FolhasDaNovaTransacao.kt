package com.example.financacelular.telas.lancamento

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.example.financacelular.design.componentes.FolhaData
import com.example.financacelular.design.componentes.LocalMensagem
import com.example.financacelular.design.tema.RoxoHero
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.telas.categorias.CategoriasViewModel
import com.example.financacelular.telas.categorias.FolhaEditarCategoria
import com.example.financacelular.telas.categorias.FolhaTodasCategorias
import com.example.financacelular.telas.categorias.ItemCategoria
import com.example.financacelular.telas.categorias.destinosDe
import com.example.financacelular.telas.categorias.nomesDoTipo

/** O que está aberto por cima da Nova Transação, uma folha por vez; sobrevive ao giro da tela. */
internal class FolhasAbertas(
    todas: MutableState<Boolean>,
    categoriaEditandoId: MutableState<Long?>,
    criando: MutableState<Boolean>,
    nomeDaNova: MutableState<String>,
    escolherPorNome: MutableState<String?>,
    data: MutableState<Boolean>
) {
    var todas by todas
    var categoriaEditandoId by categoriaEditandoId
    var criando by criando
    var nomeDaNova by nomeDaNova

    /** Nome da categoria recém-criada: quando ela chegar na lista, fica escolhida. */
    var escolherPorNome by escolherPorNome
    var data by data
}

@Composable
internal fun rememberFolhasAbertas(): FolhasAbertas {
    val todas = rememberSaveable { mutableStateOf(false) }
    val categoriaEditandoId = rememberSaveable { mutableStateOf<Long?>(null) }
    val criando = rememberSaveable { mutableStateOf(false) }
    val nomeDaNova = rememberSaveable { mutableStateOf("") }
    val escolherPorNome = rememberSaveable { mutableStateOf<String?>(null) }
    val data = rememberSaveable { mutableStateOf(false) }
    return remember { FolhasAbertas(todas, categoriaEditandoId, criando, nomeDaNova, escolherPorNome, data) }
}

/** Lista completa, edição e criação de categoria, e o calendário. */
@Composable
internal fun FolhasDaNovaTransacao(
    abertas: FolhasAbertas,
    viewModel: NovaTransacaoViewModel,
    categoriasViewModel: CategoriasViewModel,
    categoriasDoTipo: List<Categoria>,
    itensCategoria: List<ItemCategoria>?
) {
    val mensagem = LocalMensagem.current
    val avisarErro: (String) -> Unit = { mensagem(it, erro = true) }

    if (abertas.todas && abertas.categoriaEditandoId == null && !abertas.criando) {
        FolhaTodasCategorias(
            categorias = categoriasDoTipo,
            selecionadaId = viewModel.categoriaSelecionada?.id,
            aoEscolher = {
                viewModel.onCategoriaChange(it)
                abertas.todas = false
            },
            aoEditar = {
                abertas.todas = false
                abertas.categoriaEditandoId = it.id
            },
            aoCriar = { nomeBuscado ->
                abertas.nomeDaNova = nomeBuscado
                abertas.todas = false
                abertas.criando = true
            },
            aoFechar = { abertas.todas = false }
        )
    }

    itensCategoria?.find { it.categoria.id == abertas.categoriaEditandoId }?.let { item ->
        FolhaEditarCategoria(
            item = item,
            tipoNova = item.categoria.tipo,
            nomesDoTipo = itensCategoria.orEmpty().nomesDoTipo(item.categoria.tipo),
            aoSalvar = { nome, icone ->
                categoriasViewModel.salvar(item.categoria.id, nome, item.categoria.tipo, icone, aoErro = avisarErro) {
                    mensagem("Categoria salva")
                }
                // mantém a categoria já escolhida com o nome e o ícone novos
                if (viewModel.categoriaSelecionada?.id == item.categoria.id) {
                    viewModel.onCategoriaChange(item.categoria.copy(nome = nome, icone = icone))
                }
                abertas.categoriaEditandoId = null
            },
            aoExcluir = {
                if (viewModel.categoriaSelecionada?.id == item.categoria.id) viewModel.onCategoriaChange(null)
                categoriasViewModel.excluir(item.categoria, aoErro = avisarErro) { mensagem("Categoria excluída") }
                abertas.categoriaEditandoId = null
            },
            aoFechar = { abertas.categoriaEditandoId = null },
            cor = RoxoHero,
            destinos = itensCategoria.orEmpty().destinosDe(item.categoria),
            aoMoverEExcluir = { destino ->
                if (viewModel.categoriaSelecionada?.id == item.categoria.id) viewModel.onCategoriaChange(destino)
                categoriasViewModel.moverEExcluir(item.categoria, destino, aoErro = avisarErro) {
                    mensagem("Lançamentos movidos para ${destino.nome}")
                }
                abertas.categoriaEditandoId = null
            }
        )
    }

    if (abertas.criando) {
        FolhaEditarCategoria(
            item = null,
            tipoNova = viewModel.tipo,
            nomesDoTipo = categoriasDoTipo.map { it.nome },
            aoSalvar = { nome, icone ->
                abertas.escolherPorNome = nome.trim()
                categoriasViewModel.salvar(
                    null, nome, viewModel.tipo, icone,
                    aoErro = {
                        abertas.escolherPorNome = null
                        avisarErro(it)
                    }
                ) { mensagem("Categoria criada") }
                abertas.criando = false
            },
            aoExcluir = {},
            aoFechar = { abertas.criando = false },
            cor = RoxoHero,
            nomeInicial = abertas.nomeDaNova
        )
    }

    if (abertas.data) {
        FolhaData(
            data = viewModel.data,
            aoEscolher = { viewModel.onDataChange(it) },
            aoFechar = { abertas.data = false }
        )
    }
}
