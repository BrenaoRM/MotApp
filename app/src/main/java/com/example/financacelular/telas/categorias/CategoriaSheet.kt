package com.example.financacelular.telas.categorias

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import com.example.financacelular.design.componentes.FolhaApp
import com.example.financacelular.design.tema.RoxoHero
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.TipoTransacao

/**
 * Folha para criar ou editar uma categoria (nome e ícone). Com [item] nulo cria uma nova do tipo [tipoNova].
 * Excluir apaga também os lançamentos e as recorrências da categoria, por isso a confirmação (no mesmo sheet)
 * avisa quantos são antes de apagar. A categoria "Fatura" é do sistema: só o ícone muda.
 * [nomesDoTipo] são os nomes já usados no mesmo tipo, para não repetir.
 */
@Composable
fun FolhaEditarCategoria(
    item: ItemCategoria?,
    tipoNova: TipoTransacao,
    nomesDoTipo: List<String>,
    aoSalvar: (nome: String, icone: String?) -> Unit,
    aoExcluir: () -> Unit,
    aoFechar: () -> Unit,
    cor: Color = RoxoHero,
    /** Outras categorias do mesmo tipo; com [item] em uso e ao menos uma, a exclusão oferece "Mover para". */
    destinos: List<Categoria> = emptyList(),
    aoMoverEExcluir: (Categoria) -> Unit = {},
    /** Nome já preenchido ao criar (ex.: o texto buscado). */
    nomeInicial: String = ""
) {
    val categoria = item?.categoria
    val tipo = categoria?.tipo ?: tipoNova
    var nome by rememberSaveable(categoria?.id) { mutableStateOf(categoria?.nome ?: nomeInicial) }
    var icone by rememberSaveable(categoria?.id) { mutableStateOf(categoria?.icone) }
    var confirmando by rememberSaveable(categoria?.id) { mutableStateOf(false) }
    var destinoId by rememberSaveable(categoria?.id) { mutableStateOf<Long?>(null) }

    val nomeTratado = nome.trim()
    val repetido = nomeJaUsado(nomeTratado, nomesDoTipo, categoria?.nome)

    FolhaApp(onDismiss = aoFechar) {
        AnimatedContent(
            targetState = confirmando,
            transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) using SizeTransform() },
            label = "confirmarExclusaoCategoria"
        ) { pedindoConfirmacao ->
            if (pedindoConfirmacao && item != null && item.emUso && destinos.isNotEmpty()) {
                ConfirmarMoverCategoria(
                    item = item,
                    destinos = destinos,
                    destinoId = destinoId,
                    aoEscolher = { destinoId = it },
                    aoMover = { destino -> aoMoverEExcluir(destino) },
                    aoExcluirTudo = aoExcluir
                )
            } else if (pedindoConfirmacao && item != null) {
                ConfirmarExclusaoDeCategoria(item, aoExcluir = aoExcluir, aoCancelar = { confirmando = false })
            } else {
                FormularioDeCategoria(
                    item = item,
                    tipo = tipo,
                    nome = nome,
                    aoMudarNome = { nome = it },
                    repetido = repetido,
                    icone = icone,
                    aoMudarIcone = { icone = it },
                    cor = cor,
                    aoFechar = aoFechar,
                    aoExcluir = { confirmando = true },
                    aoSalvar = { aoSalvar(nomeTratado, icone) }
                )
            }
        }
    }
}
