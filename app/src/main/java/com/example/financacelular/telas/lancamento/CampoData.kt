package com.example.financacelular.telas.lancamento

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import com.example.financacelular.design.componentes.CampoApp
import com.example.financacelular.design.tema.Tamanho
import com.example.financacelular.dominio.formato.FORMATO_DATA
import java.time.LocalDate

/** Campo somente leitura que abre um seletor de data ao toque; [descricao] diz a ação ao leitor de tela. */
@Composable
internal fun CampoData(
    data: LocalDate,
    descricao: String,
    aoAbrir: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        CampoApp(
            valor = data.format(FORMATO_DATA),
            aoMudar = {},
            rotulo = "Data",
            leitura = true,
            trailingIcon = {
                Icon(
                    Icons.Outlined.CalendarToday,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(Tamanho.icone)
                )
            }
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .clickable(role = Role.Button, onClickLabel = descricao, onClick = aoAbrir)
        )
    }
}
