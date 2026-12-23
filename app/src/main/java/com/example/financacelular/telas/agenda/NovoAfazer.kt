package com.example.financacelular.telas.agenda

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.financacelular.data.agenda.CalendarService
import com.example.financacelular.design.componentes.BotaoPrincipal
import com.example.financacelular.design.componentes.CabecalhoDeFolha
import com.example.financacelular.design.componentes.CampoApp
import com.example.financacelular.design.componentes.FolhaApp
import com.example.financacelular.design.componentes.SeletorDataHora
import com.example.financacelular.design.componentes.TrocaPorData
import com.example.financacelular.design.tema.RoxoHero
import com.example.financacelular.design.tema.Tamanho
import com.example.financacelular.dominio.regras.HorarioDoEvento
import com.example.financacelular.permissoes.Permissao
import com.example.financacelular.permissoes.marcarPedida
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime

/** Dados de um item novo, guardados enquanto o usuário responde ao pedido de permissão. */
internal data class NovoItemAgenda(
    val titulo: String,
    val data: LocalDate,
    val hora: LocalTime,
    val horaFim: LocalTime,
    val diaInteiro: Boolean
)

/**
 * Folha "Adicionar Afazer" e o que ela precisa lembrar: fica sempre composto na tela, para o item que espera a permissão
 * do calendário não se perder quando a folha fecha.
 */
@Composable
internal fun NovoAfazer(
    mostrar: Boolean,
    texto: String,
    aoMudarTexto: (String) -> Unit,
    dataSelecionada: LocalDate,
    aoFechar: () -> Unit,
    aoLiberarLeitura: () -> Unit,
    aoSalvar: (novo: NovoItemAgenda, sincronizar: Boolean) -> Unit
) {
    val context = LocalContext.current
    // Só começa ligado se o app já tem permissão; ao ligar sem permissão, ela é pedida
    var sincronizarGoogle by rememberSaveable { mutableStateOf(CalendarService.temPermissaoEscrita(context)) }

    // Afazer aguardando o usuário responder ao pedido de permissão do calendário
    var afazerPendente by remember { mutableStateOf<NovoItemAgenda?>(null) }

    // Opções do novo item quando ele é salvo no Google Agenda
    var diaInteiroNovo by remember { mutableStateOf(false) }
    var horaNovo by remember { mutableStateOf(LocalTime.of(9, 0)) }
    var horaFimNovo by remember { mutableStateOf(LocalTime.of(10, 0)) }
    // Data do novo item: começa no dia selecionado ao abrir a folha e pode ser trocada no seletor
    var dataNovo by remember(mostrar) { mutableStateOf(dataSelecionada) }

    val launcherPermissaoCalendario = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { resultado ->
        Permissao.CALENDARIO.marcarPedida(context)
        val leitura = resultado[Manifest.permission.READ_CALENDAR] == true
        val escrita = resultado[Manifest.permission.WRITE_CALENDAR] == true
        if (leitura) {
            aoLiberarLeitura()
        }
        afazerPendente?.let { novo ->
            aoSalvar(novo, leitura && escrita)
        }
        afazerPendente = null
    }
    val pedirPermissao = {
        launcherPermissaoCalendario.launch(
            arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
        )
    }

    if (mostrar) {
        FolhaNovoAfazer(
            texto = texto,
            aoMudarTexto = aoMudarTexto,
            sincronizar = sincronizarGoogle,
            aoMudarSincronizar = { ativar ->
                sincronizarGoogle = ativar
                if (ativar && !CalendarService.temPermissaoEscrita(context)) pedirPermissao()
            },
            data = dataNovo,
            aoMudarData = { dataNovo = it },
            diaInteiro = diaInteiroNovo,
            aoMudarDiaInteiro = { diaInteiroNovo = it },
            horario = HorarioDoEvento(horaNovo, horaFimNovo),
            aoMudarHorario = { horaNovo = it.inicio; horaFimNovo = it.fim },
            aoFechar = aoFechar,
            aoSalvar = {
                if (texto.isNotBlank()) {
                    val novo = NovoItemAgenda(
                        titulo = texto.trim(),
                        data = dataNovo,
                        hora = horaNovo,
                        horaFim = horaFimNovo,
                        diaInteiro = diaInteiroNovo
                    )

                    if (sincronizarGoogle && !CalendarService.temPermissaoEscrita(context)) {
                        // Pede a permissão e salva o item assim que o usuário responder
                        afazerPendente = novo
                        pedirPermissao()
                    } else {
                        aoSalvar(novo, sincronizarGoogle)
                    }

                    aoMudarTexto("")
                    diaInteiroNovo = false
                    horaNovo = LocalTime.of(9, 0)
                    horaFimNovo = LocalTime.of(10, 0)
                    aoFechar()
                }
            }
        )
    }
}

@Composable
private fun FolhaNovoAfazer(
    texto: String,
    aoMudarTexto: (String) -> Unit,
    sincronizar: Boolean,
    aoMudarSincronizar: (Boolean) -> Unit,
    data: LocalDate,
    aoMudarData: (LocalDate) -> Unit,
    diaInteiro: Boolean,
    aoMudarDiaInteiro: (Boolean) -> Unit,
    horario: HorarioDoEvento,
    aoMudarHorario: (HorarioDoEvento) -> Unit,
    aoFechar: () -> Unit,
    aoSalvar: () -> Unit
) {
    var escolhendoData by remember { mutableStateOf(false) }
    FolhaApp(onDismiss = aoFechar) {
        TrocaPorData(
            escolhendo = escolhendoData,
            data = data,
            aoEscolher = aoMudarData,
            aoVoltar = { escolhendoData = false }
        ) {
            Column(Modifier.fillMaxWidth()) {
                CabecalhoDeFolha(titulo = "Adicionar Afazer", aoFechar = aoFechar)
                Spacer(modifier = Modifier.height(16.dp))
                CampoApp(valor = texto, aoMudar = aoMudarTexto, rotulo = "Tarefa")
                Spacer(modifier = Modifier.height(16.dp))
                LinhaSalvarNoGoogle(sincronizar, aoMudarSincronizar)

                // Horário ou dia inteiro (só vale para o que vai para o Google Agenda)
                if (sincronizar) {
                    Spacer(modifier = Modifier.height(8.dp))
                    LinhaDiaInteiro(diaInteiro, aoMudarDiaInteiro)
                }

                Spacer(modifier = Modifier.height(8.dp))
                SeletorDataHora(
                    data = data,
                    horario = horario,
                    diaInteiro = diaInteiro,
                    mostrarHorario = sincronizar,
                    aoEscolherData = { escolhendoData = true },
                    onHorario = aoMudarHorario
                )

                Spacer(modifier = Modifier.height(24.dp))
                BotaoPrincipal(
                    texto = "Salvar na Agenda",
                    onClick = aoSalvar,
                    modifier = Modifier.fillMaxWidth(),
                    cor = RoxoHero,
                    corConteudo = Color.White,
                    enabled = texto.isNotBlank() &&
                            !(sincronizar && !diaInteiro && horario.fim == horario.inicio)
                )
            }
        }
    }
}

@Composable
private fun LinhaSalvarNoGoogle(ligado: Boolean, aoMudar: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Outlined.CalendarMonth,
                contentDescription = null,
                tint = RoxoHero,
                modifier = Modifier.size(Tamanho.icone)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                "Salvar no Google Agenda",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
        }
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
