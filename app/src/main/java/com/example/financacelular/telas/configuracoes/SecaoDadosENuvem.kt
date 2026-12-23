package com.example.financacelular.telas.configuracoes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.financacelular.design.componentes.BotaoPrincipal
import com.example.financacelular.design.componentes.BotaoSecundario
import com.example.financacelular.design.componentes.CartaoUnicoDeLinhas
import com.example.financacelular.design.componentes.IconeDeLinha
import com.example.financacelular.design.componentes.LinhaDePagina
import com.example.financacelular.design.tema.CorConfiguracoes

/** Conta do Google Drive, o que ela diz do backup e os botões de cada fluxo. */
@Composable
internal fun CartaoDoDrive(
    viewModel: ContaDriveViewModel,
    aoEntrarOuTrocar: () -> Unit,
    aoFazerBackup: () -> Unit,
    aoRestaurar: () -> Unit,
    aoDesconectar: () -> Unit
) {
    val logado = viewModel.estaLogadoGoogle
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconeDeLinha(Icons.Outlined.CloudSync)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Google Drive",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        if (logado) viewModel.emailUtilizador else "Desconectado",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (logado) {
                        Text(
                            "Último backup: ${viewModel.ultimaDataBackup}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (viewModel.bancoDanificado) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    "O arquivo de dados deste celular foi danificado e recomeçou vazio. " +
                        if (logado) "Restaure o backup para recuperar seus lançamentos. Até lá, o backup automático fica pausado."
                        else "Se você tem backup, entre com a conta dele para recuperar seus lançamentos.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (!logado) {
                BotaoPrincipal(
                    texto = "Entrar com a Conta Google",
                    onClick = aoEntrarOuTrocar,
                    modifier = Modifier.fillMaxWidth(),
                    cor = CorConfiguracoes,
                    corConteudo = Color.White,
                )
            } else {
                BotaoPrincipal(
                    texto = "Fazer Backup Agora",
                    onClick = aoFazerBackup,
                    modifier = Modifier.fillMaxWidth(),
                    cor = CorConfiguracoes,
                    corConteudo = Color.White,
                )
                Spacer(modifier = Modifier.height(10.dp))
                BotaoSecundario(
                    texto = "Restaurar Backup do Google Drive",
                    onClick = aoRestaurar,
                    modifier = Modifier.fillMaxWidth(),
                    cor = CorConfiguracoes,
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    BotaoSecundario(
                        texto = "Trocar de conta",
                        onClick = aoEntrarOuTrocar,
                        modifier = Modifier.weight(1f)
                    )
                    BotaoSecundario(
                        texto = "Desconectar",
                        onClick = aoDesconectar,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (viewModel.statusBackupMessage.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = viewModel.statusBackupMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
internal fun LinhasDaPlanilha(aoExportar: () -> Unit, aoImportar: () -> Unit) {
    Spacer(modifier = Modifier.height(10.dp))
    CartaoUnicoDeLinhas {
        LinhaDePagina(
            inicio = { IconeDeLinha(Icons.Outlined.FileDownload) },
            titulo = "Exportar lançamentos",
            valor = "",
            subtitulo = "Planilha para Excel ou Google Planilhas",
            fim = { SetaDeLinha() },
            onClick = aoExportar
        )
    }

    Spacer(modifier = Modifier.height(10.dp))
    CartaoUnicoDeLinhas {
        LinhaDePagina(
            inicio = { IconeDeLinha(Icons.Outlined.FileUpload) },
            titulo = "Importar lançamentos",
            valor = "",
            subtitulo = "Importar seus extratos bancários em formato .CSV",
            fim = { SetaDeLinha() },
            onClick = aoImportar
        )
    }
}
