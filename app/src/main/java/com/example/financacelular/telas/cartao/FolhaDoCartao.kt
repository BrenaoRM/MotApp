package com.example.financacelular.telas.cartao

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.financacelular.design.componentes.BotaoPrincipal
import com.example.financacelular.design.componentes.BotaoSecundario
import com.example.financacelular.design.componentes.CabecalhoDeFolha
import com.example.financacelular.design.componentes.CampoApp
import com.example.financacelular.design.componentes.ConfirmarAcaoConteudo
import com.example.financacelular.design.componentes.FolhaApp
import com.example.financacelular.design.componentes.LocalMensagem
import com.example.financacelular.design.tema.AzulCartao
import com.example.financacelular.design.tema.Espaco
import com.example.financacelular.design.tema.cores
import com.example.financacelular.dominio.modelo.CartaoEntity

/**
 * Criar ([cartaoParaEditar] null) ou configurar um cartão; a confirmação de exclusão troca o conteúdo da folha.
 * O que foi digitado vive aqui, fora da [FolhaApp]: some ao fechar, mas não ao trancar o app.
 */
@Composable
internal fun FolhaDoCartao(
    viewModel: CartaoViewModel,
    cartaoParaEditarId: Long?,
    cartaoParaEditar: CartaoEntity?,
    confirmandoExclusao: Boolean,
    aoConfirmarExclusao: (Boolean) -> Unit,
    aoExcluir: () -> Unit,
    aoFechar: () -> Unit
) {
    val mensagem = LocalMensagem.current
    val focusManager = LocalFocusManager.current
    var nomeCartao by rememberSaveable(cartaoParaEditarId) { mutableStateOf(cartaoParaEditar?.nome ?: "") }
    var diaFechamento by rememberSaveable(cartaoParaEditarId) { mutableStateOf(cartaoParaEditar?.diaFechamento?.toString() ?: "") }
    var diaVencimento by rememberSaveable(cartaoParaEditarId) { mutableStateOf(cartaoParaEditar?.diaVencimento?.toString() ?: "") }

    fun diaInvalido(valor: String): Boolean {
        val n = valor.toIntOrNull()
        return valor.isNotEmpty() && (n == null || n !in 1..31)
    }

    LaunchedEffect(confirmandoExclusao) {
        if (confirmandoExclusao) focusManager.clearFocus()
    }

    FolhaApp(onDismiss = { aoFechar() }) {
        val focoDaFolha = LocalFocusManager.current
        AnimatedContent(
            targetState = confirmandoExclusao,
            transitionSpec = {
                (fadeIn(tween(200)) togetherWith fadeOut(tween(150))) using SizeTransform()
            },
            label = "confirmarExclusaoCartao"
        ) { confirmando ->
            if (confirmando) {
                ConfirmarAcaoConteudo(
                    titulo = "Excluir cartão?",
                    texto = "O cartão \"${cartaoParaEditar?.nome.orEmpty()}\" será excluído junto com todas as compras, parcelas e " +
                            "assinaturas lançadas nele. Os pagamentos de fatura já registrados no extrato " +
                            "são mantidos. Essa ação não pode ser desfeita.",
                    textoConfirmar = "Excluir",
                    onConfirmar = {
                        cartaoParaEditar?.let { cartao ->
                            viewModel.excluirCartao(
                                cartao,
                                onSucesso = {
                                    aoExcluir()
                                    aoFechar()
                                    mensagem("Cartão excluído")
                                },
                                aoErro = { mensagem(it, erro = true) }
                            )
                        }
                    },
                    onCancelar = { aoConfirmarExclusao(false) }
                )
            } else {
                Column(modifier = Modifier.fillMaxWidth()) {
                    CabecalhoDeFolha(
                        titulo = if (cartaoParaEditar == null) "Novo cartão" else "Configurar cartão",
                        aoFechar = { aoFechar() },
                        subtitulo = if (cartaoParaEditar == null) "Defina as datas da fatura"
                        else cartaoParaEditar.nome
                    )

                    Spacer(modifier = Modifier.height(24.dp))

                    CampoApp(valor = nomeCartao, aoMudar = { nomeCartao = it }, rotulo = "Nome")

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CampoApp(
                            valor = diaFechamento,
                            aoMudar = { diaFechamento = it.filter { c -> c.isDigit() }.take(2) },
                            rotulo = "Fecha dia",
                            textoApoio = if (diaInvalido(diaFechamento)) "Dia de 1 a 31" else null,
                            isError = diaInvalido(diaFechamento),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        CampoApp(
                            valor = diaVencimento,
                            aoMudar = { diaVencimento = it.filter { c -> c.isDigit() }.take(2) },
                            rotulo = "Vence dia",
                            textoApoio = if (diaInvalido(diaVencimento)) "Dia de 1 a 31" else null,
                            isError = diaInvalido(diaVencimento),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    BotaoPrincipal(
                        texto = "Salvar cartão",
                        onClick = {
                            val fechamentoInt = diaFechamento.toIntOrNull()?.takeIf { it in 1..31 }
                            val vencimentoInt = diaVencimento.toIntOrNull()?.takeIf { it in 1..31 }
                            if (nomeCartao.isNotBlank() && fechamentoInt != null && vencimentoInt != null) {
                                viewModel.criarOuAtualizarCartao(
                                    cartaoId = cartaoParaEditar?.id,
                                    nome = nomeCartao.trim(),
                                    diaFechamento = fechamentoInt,
                                    diaVencimento = vencimentoInt,
                                    aoErro = {
                                        // Com o teclado aberto a folha cobre o aviso do topo
                                        focoDaFolha.clearFocus()
                                        mensagem(it, erro = true)
                                    }
                                ) {
                                    aoFechar()
                                    mensagem("Cartão salvo")
                                }
                            } else {
                                mensagem("Dias devem ser de 1 a 31", erro = true)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        cor = AzulCartao,
                        corConteudo = Color.White,
                    )

                    if (cartaoParaEditar != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        BotaoSecundario(
                            texto = "Excluir cartão",
                            onClick = { aoConfirmarExclusao(true) },
                            modifier = Modifier.fillMaxWidth(),
                            cor = MaterialTheme.cores.textoGasto,
                        )
                    }
                    Spacer(modifier = Modifier.height(Espaco.sm))
                }
            }
        }
    }
}
