package com.example.financacelular.telas.lancamento

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.example.financacelular.design.componentes.ConfirmarAcaoConteudo
import com.example.financacelular.design.componentes.FolhaApp
import com.example.financacelular.design.componentes.TrocaPorData
import com.example.financacelular.dominio.modelo.CartaoEntity
import com.example.financacelular.dominio.modelo.Categoria
import com.example.financacelular.dominio.modelo.Transacao

/** Folha de edição de um lançamento já gravado, ou de um novo que ainda espera confirmação ([nova]). */
@Composable
internal fun BottomSheetEditarTransacao(
    transacao: Transacao,
    categorias: List<Categoria>,
    onDismiss: () -> Unit,
    cartoes: List<CartaoEntity> = emptyList(),
    /** Ainda não gravado: "Cancelar" no lugar de "Excluir", sem confirmação. */
    nova: Boolean = false,
    onSalvar: (Transacao) -> Unit,
    onExcluir: () -> Unit
) {
    var valor by rememberSaveable { mutableStateOf(transacao.valor.toString()) }
    var descricao by rememberSaveable { mutableStateOf(transacao.descricao ?: "") }
    var dataSelecionada by rememberSaveable { mutableStateOf(transacao.data) }
    var categoriaSelecionadaId by rememberSaveable { mutableLongStateOf(transacao.categoriaId) }
    val categoriaSelecionada = categorias.find { it.id == categoriaSelecionadaId }
    var mostrarDatePicker by rememberSaveable { mutableStateOf(false) }
    // Confirmação de exclusão troca o conteúdo deste mesmo sheet (um sheet por vez)
    var confirmando by rememberSaveable { mutableStateOf(false) }

    FolhaApp(onDismiss = onDismiss) {
        AnimatedContent(
            targetState = confirmando,
            transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) using SizeTransform() },
            label = "confirmarExclusaoLancamento"
        ) { emConfirmacao ->
            if (emConfirmacao) {
                ConfirmarAcaoConteudo(
                    titulo = "Excluir lançamento?",
                    texto = "Esse lançamento será removido do extrato. Essa ação não pode ser desfeita.",
                    textoConfirmar = "Excluir",
                    onConfirmar = onExcluir,
                    onCancelar = { confirmando = false }
                )
            } else {
                TrocaPorData(
                    escolhendo = mostrarDatePicker,
                    data = dataSelecionada,
                    aoEscolher = { dataSelecionada = it },
                    aoVoltar = { mostrarDatePicker = false }
                ) {
                    FormularioDoLancamento(
                        nova = nova,
                        tipo = transacao.tipo,
                        valor = valor,
                        aoMudarValor = { valor = it },
                        descricao = descricao,
                        aoMudarDescricao = { descricao = it },
                        categorias = categorias.filter { it.tipo == transacao.tipo },
                        categoria = categoriaSelecionada,
                        aoEscolherCategoria = { categoriaSelecionadaId = it.id },
                        data = dataSelecionada,
                        aoAbrirData = { mostrarDatePicker = true },
                        aoFechar = onDismiss,
                        aoExcluir = { confirmando = true },
                        aoSalvar = {
                            categoriaSelecionada
                                ?.let { lancamentoEditado(transacao, valor, descricao, dataSelecionada, it.id, cartoes) }
                                ?.let(onSalvar)
                        }
                    )
                }
            }
        }
    }
}
