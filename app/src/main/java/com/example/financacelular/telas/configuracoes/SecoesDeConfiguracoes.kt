package com.example.financacelular.telas.configuracoes

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.RateReview
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.financacelular.design.componentes.CartaoUnicoDeLinhas
import com.example.financacelular.design.componentes.DivisorDeLinha
import com.example.financacelular.design.componentes.IconeDeLinha
import com.example.financacelular.design.componentes.LinhaDePagina
import com.example.financacelular.design.componentes.SeletorQuadrado
import com.example.financacelular.design.tema.RoxoHero
import com.example.financacelular.design.tema.Tamanho
import com.example.financacelular.dominio.deteccao.BancosMonitorados
import com.example.financacelular.dominio.modelo.TemaPreferencia

private data class OpcaoDeTema(
    val tema: TemaPreferencia,
    val rotulo: String
)

private val OpcoesDeTema = listOf(
    OpcaoDeTema(TemaPreferencia.SISTEMA, "Sistema"),
    OpcaoDeTema(TemaPreferencia.CLARO, "Claro"),
    OpcaoDeTema(TemaPreferencia.ESCURO, "Escuro")
)

@Composable
internal fun SetaDeLinha() {
    Icon(
        Icons.Outlined.ChevronRight,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(Tamanho.iconeGrande)
    )
}

/** Os dois primeiros bancos e quantos faltam mostrar. */
internal fun resumoDosBancos(nomes: List<String>): String = when {
    nomes.isEmpty() -> "Nenhum banco"
    nomes.size <= 2 -> nomes.joinToString(", ")
    else -> nomes.take(2).joinToString(", ") + " +${nomes.size - 2}"
}

@Composable
internal fun SecaoGeral(aoAbrirCategorias: () -> Unit, aoAbrirPermissoes: () -> Unit) {
    Text("Geral", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    Spacer(modifier = Modifier.height(8.dp))
    CartaoUnicoDeLinhas {
        LinhaDePagina(
            inicio = { IconeDeLinha(Icons.Outlined.Category) },
            titulo = "Categorias",
            valor = "",
            subtitulo = "Nome e ícone de cada categoria",
            fim = { SetaDeLinha() },
            onClick = aoAbrirCategorias
        )
        DivisorDeLinha()
        LinhaDePagina(
            inicio = { IconeDeLinha(Icons.Outlined.Shield) },
            titulo = "Permissões",
            valor = "",
            fim = { SetaDeLinha() },
            onClick = aoAbrirPermissoes
        )
    }
    Spacer(modifier = Modifier.height(24.dp))
}

@Composable
internal fun SecaoDeteccao(acessoLiberado: Boolean, bancosAtivos: Set<String>, aoAbrirBancos: () -> Unit) {
    Text("Detectar transações", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    Spacer(modifier = Modifier.height(8.dp))
    CartaoUnicoDeLinhas {
        LinhaDePagina(
            inicio = { IconeDeLinha(Icons.Outlined.NotificationsActive) },
            titulo = "Bancos monitorados",
            valor = "",
            subtitulo = if (acessoLiberado) resumoDosBancos(BancosMonitorados.nomes(bancosAtivos)) else "Toque para liberar o acesso às notificações",
            fim = { SetaDeLinha() },
            onClick = aoAbrirBancos
        )
    }
    Spacer(modifier = Modifier.height(24.dp))
}

/** Só em aparelho com suporte. */
@Composable
internal fun SecaoIa(estado: String, aoAbrirIa: () -> Unit, aoAbrirErrosDaIa: () -> Unit) {
    Text("IA", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    Spacer(modifier = Modifier.height(8.dp))
    CartaoUnicoDeLinhas {
        LinhaDePagina(
            inicio = { IconeDeLinha(Icons.Outlined.AutoAwesome) },
            titulo = "IA avançada",
            valor = "",
            subtitulo = estado,
            fim = { SetaDeLinha() },
            onClick = aoAbrirIa
        )
        DivisorDeLinha()
        LinhaDePagina(
            inicio = { IconeDeLinha(Icons.Outlined.RateReview) },
            titulo = "O que a IA errou",
            valor = "",
            fim = { SetaDeLinha() },
            onClick = aoAbrirErrosDaIa
        )
    }
    Spacer(modifier = Modifier.height(24.dp))
}

@Composable
internal fun SecaoAparencia(tema: TemaPreferencia, aoDefinirTema: (TemaPreferencia) -> Unit) {
    Text("Aparência", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    Spacer(modifier = Modifier.height(8.dp))
    SeletorQuadrado(
        opcoes = OpcoesDeTema.map { it.rotulo },
        indiceSelecionado = OpcoesDeTema.indexOfFirst { it.tema == tema }.coerceAtLeast(0),
        aoSelecionar = { aoDefinirTema(OpcoesDeTema[it].tema) }
    )
    Spacer(modifier = Modifier.height(24.dp))
}

@Composable
internal fun SecaoSeguranca(bloquearApp: Boolean, aoAlternarBloqueio: (Boolean) -> Unit) {
    Text("Segurança", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    Spacer(modifier = Modifier.height(8.dp))
    CartaoUnicoDeLinhas {
        LinhaDePagina(
            inicio = { IconeDeLinha(Icons.Outlined.Lock) },
            titulo = "Bloquear o app",
            valor = "",
            subtitulo = "Pede a digital ou a senha do celular",
            fim = {
                Switch(
                    checked = bloquearApp,
                    onCheckedChange = aoAlternarBloqueio,
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = RoxoHero)
                )
            },
            onClick = { aoAlternarBloqueio(!bloquearApp) }
        )
    }
    Spacer(modifier = Modifier.height(24.dp))
}
