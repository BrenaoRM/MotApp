package com.example.financacelular.design.componentes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.financacelular.design.tema.RoxoHero

@Composable
internal fun BarraDeProgresso(progresso: Float, descricao: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .background(MaterialTheme.colorScheme.outline, RoundedCornerShape(3.dp))
            .semantics { contentDescription = "Download $descricao" }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(progresso.coerceIn(0f, 1f))
                .height(6.dp)
                .background(RoxoHero, RoundedCornerShape(3.dp))
        )
    }
}
