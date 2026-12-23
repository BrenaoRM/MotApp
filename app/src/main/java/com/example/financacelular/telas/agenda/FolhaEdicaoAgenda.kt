package com.example.financacelular.telas.agenda

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.financacelular.data.agenda.CalendarService
import com.example.financacelular.design.componentes.BotaoPrincipal
import com.example.financacelular.design.componentes.CabecalhoDeFolha
import com.example.financacelular.design.componentes.CampoApp
import com.example.financacelular.design.componentes.ConfirmarAcaoConteudo
import com.example.financacelular.design.componentes.FolhaApp
import com.example.financacelular.design.componentes.SeletorDataHora
import com.example.financacelular.design.componentes.TrocaPorData
import com.example.financacelular.design.tema.RoxoHero
import com.example.financacelular.design.tema.Tamanho
import com.example.financacelular.design.tema.cores
import com.example.financacelular.dominio.modelo.AfazerEntity
import com.example.financacelular.dominio.modelo.EventoGoogleAgenda
import com.example.financacelular.dominio.regras.HorarioDoEvento
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Item da aba Agenda que pode ser editado: afazer local ou evento do Google Agenda. */
internal sealed interface ItemAgenda {
    data class Afazer(val afazer: AfazerEntity) : ItemAgenda
    data class Evento(val evento: EventoGoogleAgenda) : ItemAgenda
}

/**
 * Folha para editar (ou excluir) um afazer ou um evento do Google Agenda.
 * Ao tocar em Excluir, a confirmação troca o conteúdo da própria folha (campos preservados ao cancelar).
 */
@Composable
internal fun FolhaEdicaoAgenda(
    item: ItemAgenda,
    onDismiss: () -> Unit,
    onSalvar: (titulo: String, descricao: String?, data: LocalDate, hora: LocalTime, fim: LocalDateTime?, diaInteiro: Boolean) -> Unit,
    onExcluir: () -> Unit
) {
    val evento = (item as? ItemAgenda.Evento)?.evento
    val afazer = (item as? ItemAgenda.Afazer)?.afazer

    var titulo by remember(item) { mutableStateOf(evento?.titulo ?: afazer?.titulo ?: "") }
    var descricao by remember(item) {
        mutableStateOf(evento?.descricao?.takeIf { it != CalendarService.DESCRICAO_EVENTO_APP } ?: "")
    }
    var data by remember(item) { mutableStateOf(evento?.dataInicio ?: afazer?.data ?: LocalDate.now()) }
    val horarioOriginal = remember(item) {
        evento?.takeIf { !it.diaInteiro && it.horaFimMillis > it.horaInicioMillis }
            ?.let { HorarioDoEvento.entre(dataHoraDeMillis(it.horaInicioMillis), dataHoraDeMillis(it.horaFimMillis)) }
    }
    var horario by remember(item) {
        val hora = if (evento != null && !evento.diaInteiro) horaDeMillis(evento.horaInicioMillis) else LocalTime.of(9, 0)
        mutableStateOf(horarioOriginal ?: HorarioDoEvento(hora, hora.plusHours(1)))
    }
    var diaInteiro by remember(item) { mutableStateOf(evento?.diaInteiro ?: false) }
    val horarioInalterado = !diaInteiro && horario == horarioOriginal
    var confirmandoExclusao by remember(item) { mutableStateOf(false) }
    var escolhendoData by remember(item) { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current

    val coresCampo = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = RoxoHero,
        focusedLabelColor = RoxoHero,
        cursorColor = RoxoHero
    )

    FolhaApp(onDismiss = onDismiss) {
        AnimatedContent(
            targetState = confirmandoExclusao,
            transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) using SizeTransform() },
            label = "confirmacaoExclusaoAgenda"
        ) { confirmando ->
            if (confirmando) {
                ConfirmarExclusao(evento, afazer, aoExcluir = onExcluir, aoCancelar = { confirmandoExclusao = false })
            } else {
              TrocaPorData(
                escolhendo = escolhendoData,
                data = data,
                aoEscolher = { data = it },
                aoVoltar = { escolhendoData = false }
              ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    CabecalhoDeFolha(
                        titulo = if (evento != null) "Editar evento" else "Editar afazer",
                        aoFechar = onDismiss
                    )
                    Spacer(modifier = Modifier.height(16.dp))

                    CampoApp(valor = titulo, aoMudar = { titulo = it }, rotulo = "Título")

                    if (evento != null) {
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedTextField(
                            value = descricao,
                            onValueChange = { descricao = it },
                            label = { Text("Descrição") },
                            maxLines = 4,
                            shape = RoundedCornerShape(14.dp),
                            colors = coresCampo,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    if (evento != null) {
                        Spacer(modifier = Modifier.height(12.dp))
                        LinhaDiaInteiro(diaInteiro, aoMudar = { diaInteiro = it })
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    SeletorDataHora(
                        data = data,
                        horario = horario,
                        diaInteiro = diaInteiro,
                        mostrarHorario = evento != null,
                        aoEscolherData = { escolhendoData = true },
                        onHorario = { horario = it }
                    )

                    Spacer(modifier = Modifier.height(20.dp))
                    BotaoPrincipal(
                        texto = "Salvar alterações",
                        onClick = {
                            val descricaoFinal = if (evento != null) {
                                // Mantém a marca interna dos eventos criados pelo app quando o campo fica vazio
                                descricao.trim().ifEmpty {
                                    if (evento.descricao == CalendarService.DESCRICAO_EVENTO_APP) CalendarService.DESCRICAO_EVENTO_APP else ""
                                }
                            } else null
                            onSalvar(titulo.trim(), descricaoFinal, data, horario.inicio, if (horarioInalterado) null else horario.fimEm(data), diaInteiro)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        cor = RoxoHero,
                        corConteudo = Color.White,
                        enabled = titulo.isNotBlank() && !(evento != null && !diaInteiro && horario.duracaoMin == 0L && !horarioInalterado)
                    )

                    Spacer(modifier = Modifier.height(4.dp))
                    TextButton(
                        onClick = {
                            focusManager.clearFocus()
                            confirmandoExclusao = true
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = Tamanho.toque)
                    ) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = MaterialTheme.cores.textoGasto, modifier = Modifier.size(Tamanho.icone))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            if (evento != null) "Excluir evento" else "Excluir afazer",
                            color = MaterialTheme.cores.textoGasto,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
              }
            }
        }
    }
}

/** Troca o conteúdo da folha ao tocar em Excluir. */
@Composable
private fun ConfirmarExclusao(evento: EventoGoogleAgenda?, afazer: AfazerEntity?, aoExcluir: () -> Unit, aoCancelar: () -> Unit) {
    ConfirmarAcaoConteudo(
        titulo = if (evento != null) "Excluir evento?" else "Excluir afazer?",
        texto = if (evento != null) {
            "Ele também será removido do Google Agenda. Essa ação não pode ser desfeita."
        } else {
            "Esse afazer será removido. Essa ação não pode ser desfeita."
        },
        textoConfirmar = "Excluir",
        onConfirmar = aoExcluir,
        onCancelar = aoCancelar,
        resumo = {
            Text(
                evento?.titulo ?: afazer?.titulo ?: "",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
        }
    )
}

/** Linha com a chave "Dia inteiro", na edição e no item novo. */
@Composable
internal fun LinhaDiaInteiro(ligado: Boolean, aoMudar: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text("Dia inteiro", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        Switch(
            checked = ligado,
            onCheckedChange = aoMudar,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = RoxoHero
            )
        )
    }
}
