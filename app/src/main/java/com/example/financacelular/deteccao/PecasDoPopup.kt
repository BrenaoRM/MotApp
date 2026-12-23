package com.example.financacelular.deteccao

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.example.financacelular.design.tema.cores

@Composable
internal fun TextoDeErro(texto: String) {
    Text(
        texto,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.cores.textoGasto,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    )
}

/** "1234,56" (formato do campo) -> "1.234,56". */
internal fun formatarValorDoPopup(valor: String): String {
    val centavos = valor.replace(",", ".").toDoubleOrNull()?.let { Math.round(it * 100) } ?: return valor
    val reais = (centavos / 100).toString().reversed().chunked(3).joinToString(".").reversed()
    return "$reais,${(centavos % 100).toString().padStart(2, '0')}"
}
