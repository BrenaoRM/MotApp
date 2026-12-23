package com.example.financacelular.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.example.financacelular.design.componentes.BotaoPrincipal
import com.example.financacelular.design.componentes.BotaoSecundario
import com.example.financacelular.design.componentes.CabecalhoDeFolha
import com.example.financacelular.design.componentes.CabecalhoPadrao
import com.example.financacelular.design.componentes.CampoApp
import com.example.financacelular.design.componentes.ConfirmarAcaoSheet
import com.example.financacelular.design.componentes.EstadoVazio
import com.example.financacelular.design.componentes.FolhaApp
import com.example.financacelular.design.componentes.LocalMensagem
import com.example.financacelular.design.tema.dimens
import com.example.financacelular.ia.conversa.ErroDaIa
import com.example.financacelular.ia.conversa.ErrosDaIa
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** As respostas marcadas com "Não era isso": ver, exportar e apagar. */
@Composable
fun ErrosDaIaScreen(aoVoltar: () -> Unit) {
    val context = LocalContext.current
    val mensagem = LocalMensagem.current
    var erros by remember { mutableStateOf<List<ErroDaIa>?>(null) }
    var confirmarApagar by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { erros = withContext(Dispatchers.IO) { ErrosDaIa.doApp(context).listar() } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = MaterialTheme.dimens.paddingScreen)
            .padding(vertical = 16.dp)
    ) {
        CabecalhoPadrao("O que a IA errou", aoVoltar = aoVoltar)
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 24.dp),
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) {
            items(erros.orEmpty()) { ItemDoErro(it) }
            if (erros?.isEmpty() == true) item { EstadoVazio(Icons.Outlined.AutoAwesome, "Nada guardado") }
        }
        if (!erros.isNullOrEmpty()) {
            BotaoPrincipal(
                "Exportar",
                { runCatching { ErrosDaIa.compartilhar(context) }.onFailure { mensagem("Não foi possível exportar", erro = true) } },
                Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            BotaoSecundario("Apagar tudo", { confirmarApagar = true }, Modifier.fillMaxWidth())
        }
    }
    if (confirmarApagar) {
        ConfirmarAcaoSheet(
            titulo = "Apagar tudo?",
            texto = "Essa ação não pode ser desfeita.",
            textoConfirmar = "Apagar",
            onConfirmar = {
                ErrosDaIa.apagarTudo(context)
                erros = emptyList()
            },
            onDismiss = { confirmarApagar = false },
        )
    }
}

@Composable
private fun ItemDoErro(erro: ErroDaIa) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(erro.pergunta, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            if (erro.queria.isNotEmpty()) {
                Text(erro.queria, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** "Não era isso": a pessoa pode escrever o que queria, sem ser obrigada. */
@Composable
internal fun FolhaNaoEraIsso(aoFechar: () -> Unit, aoSalvar: (String) -> Unit) {
    var queria by rememberSaveable { mutableStateOf("") }
    FolhaApp(onDismiss = aoFechar) {
        CabecalhoDeFolha("O que você queria?", aoFechar)
        Spacer(Modifier.height(12.dp))
        CampoApp(
            queria, { queria = it }, "Opcional",
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "Fica só neste celular.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(16.dp))
        BotaoPrincipal("Salvar", { aoSalvar(queria.trim()) }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
    }
}
