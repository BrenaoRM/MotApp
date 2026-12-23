package com.example.financacelular.telas.configuracoes

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.financacelular.design.componentes.BotaoPrincipal
import com.example.financacelular.design.componentes.BotaoSecundario
import com.example.financacelular.design.componentes.CabecalhoDeFolha
import com.example.financacelular.design.componentes.FolhaApp
import com.example.financacelular.design.tema.CorConfiguracoes
import java.io.File

/** Conta nova que já tem backup no Drive enquanto este aparelho também tem dados: o usuário escolhe qual vale. */
class EscolhaBackup(
    val conta: String,
    val token: String,
    val arquivo: File,
    /** O banco deste aparelho já estava marcado como danificado quando a pergunta apareceu. */
    val bancoDanificado: Boolean
)

/**
 * Conta nova que já tem backup enquanto este aparelho tem dados: o usuário escolhe qual vale.
 * Fechar o sheet cancela e nada muda. Usado nas Configurações e na tela de boas-vindas.
 * Com o banco danificado, o aparelho recomeçou vazio: a ação principal passa a ser restaurar.
 */
@Composable
fun EscolhaBackupSheet(viewModel: ContaDriveViewModel) {
    val escolha = viewModel.escolhaBackup ?: return
    FolhaApp(onDismiss = viewModel::cancelarEscolhaBackup) {
        CabecalhoDeFolha(
            "Qual backup manter?",
            aoFechar = viewModel::cancelarEscolhaBackup,
            subtitulo = escolha.conta
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            if (escolha.bancoDanificado) {
                "O arquivo de dados deste celular foi danificado e recomeçou vazio. O backup da conta pode ter os lançamentos que sumiram."
            } else {
                "Essa conta já tem um backup e este aparelho já tem dados."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(16.dp))
        val manter = Triple("Manter os dados do aparelho", "O backup da conta é substituído.", viewModel::manterDadosDoAparelho)
        val restaurar = Triple("Restaurar o backup da conta", "Os dados deste aparelho são substituídos.", viewModel::restaurarBackupDaContaNova)
        val (principal, secundaria) = if (escolha.bancoDanificado) restaurar to manter else manter to restaurar
        BotaoPrincipal(
            texto = principal.first,
            onClick = principal.third,
            modifier = Modifier.fillMaxWidth(),
            cor = CorConfiguracoes,
            corConteudo = Color.White
        )
        Text(
            principal.second,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp, bottom = 12.dp)
        )
        BotaoSecundario(
            texto = secundaria.first,
            onClick = secundaria.third,
            modifier = Modifier.fillMaxWidth(),
            cor = CorConfiguracoes
        )
        Text(
            secundaria.second,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp, bottom = 16.dp)
        )
    }
}
