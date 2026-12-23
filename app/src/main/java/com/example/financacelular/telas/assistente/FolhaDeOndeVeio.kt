package com.example.financacelular.telas.assistente

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.financacelular.design.componentes.BotaoSecundario
import com.example.financacelular.design.componentes.CabecalhoDeFolha
import com.example.financacelular.design.componentes.FolhaApp
import com.example.financacelular.ia.calculos.Fato

/** "De onde veio": os resultados que o app calculou e que a resposta usou. */
@Composable
internal fun FolhaDeOndeVeio(fatos: List<Fato>, aoFechar: () -> Unit, aoVerLancamentos: () -> Unit) {
    FolhaApp(onDismiss = aoFechar) {
        CabecalhoDeFolha("De onde veio", aoFechar)
        fatos.forEach { fato ->
            Spacer(Modifier.height(12.dp))
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    fato.frase.lines().forEach { Text(protegido(it), style = MaterialTheme.typography.bodyMedium) }
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        BotaoSecundario("Ver lançamentos", aoVerLancamentos, Modifier.fillMaxWidth())
    }
}
