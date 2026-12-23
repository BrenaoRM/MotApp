package com.example.financacelular.telas.metas

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import com.example.financacelular.design.componentes.BotaoPrincipal
import com.example.financacelular.design.componentes.BotaoSecundario
import com.example.financacelular.design.componentes.CabecalhoDeFolha
import com.example.financacelular.design.componentes.CampoApp
import com.example.financacelular.design.componentes.CampoValor
import com.example.financacelular.design.componentes.ConfirmarAcaoConteudo
import com.example.financacelular.design.componentes.FolhaApp
import com.example.financacelular.design.componentes.LocalMensagem
import com.example.financacelular.design.tema.Coral
import com.example.financacelular.design.tema.Espaco
import com.example.financacelular.design.tema.RoxoMeta
import com.example.financacelular.dominio.formato.valorDoTexto
import com.example.financacelular.dominio.modelo.Meta

/**
 * Criar ([meta] null) ou editar uma meta; a confirmação de excluir troca o conteúdo da folha.
 * [aoSalvar] só é chamado com valor e nome preenchidos.
 */
@Composable
internal fun FolhaDaMeta(
    meta: Meta?,
    nome: String,
    aoMudarNome: (String) -> Unit,
    valorAlvo: String,
    aoMudarValorAlvo: (String) -> Unit,
    aoSalvar: (Double) -> Unit,
    aoExcluir: (Meta) -> Unit,
    aoFechar: () -> Unit
) {
    val mensagem = LocalMensagem.current
    var confirmandoExclusao by rememberSaveable { mutableStateOf(false) }
    FolhaApp(onDismiss = aoFechar) {
        val focusManager = LocalFocusManager.current
        AnimatedContent(
            targetState = confirmandoExclusao,
            transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) using SizeTransform() },
            label = "confirmarExclusaoMeta"
        ) { confirmando ->
            if (confirmando && meta != null) {
                ConfirmarAcaoConteudo(
                    titulo = "Excluir meta?",
                    texto = "A meta \"${meta.nome}\" e o valor já guardado nela serão removidos. Essa ação não pode ser desfeita.",
                    textoConfirmar = "Excluir",
                    onConfirmar = { aoExcluir(meta) },
                    onCancelar = { confirmandoExclusao = false }
                )
            } else {
                Column(modifier = Modifier.fillMaxWidth()) {
                    CabecalhoDeFolha(
                        titulo = if (meta == null) "Nova Meta" else "Editar Meta",
                        aoFechar = aoFechar
                    )

                    Spacer(modifier = Modifier.height(Espaco.md))

                    CampoValor(valor = valorAlvo, aoMudar = aoMudarValorAlvo, legenda = "Valor alvo")

                    Spacer(modifier = Modifier.height(Espaco.sm))

                    CampoApp(valor = nome, aoMudar = aoMudarNome, rotulo = "Nome")

                    Spacer(modifier = Modifier.height(Espaco.lg))

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (meta != null) {
                            BotaoSecundario(
                                texto = "Excluir",
                                onClick = {
                                    focusManager.clearFocus()
                                    confirmandoExclusao = true
                                },
                                modifier = Modifier.weight(1f),
                                cor = Coral,
                            )
                        }

                        BotaoPrincipal(
                            texto = if (meta == null) "Criar" else "Salvar",
                            onClick = {
                                val valorDouble = valorDoTexto(valorAlvo)
                                if (valorDouble <= 0) {
                                    // Com o teclado aberto a folha cobre o aviso do topo
                                    focusManager.clearFocus()
                                    mensagem("Informe o valor", erro = true)
                                } else if (nome.isBlank()) {
                                    focusManager.clearFocus()
                                    mensagem("Informe o nome", erro = true)
                                } else {
                                    aoSalvar(valorDouble)
                                }
                            },
                            modifier = Modifier.weight(1f),
                            cor = RoxoMeta,
                            corConteudo = Color.White
                        )
                    }
                }
            }
        }
    }
}
