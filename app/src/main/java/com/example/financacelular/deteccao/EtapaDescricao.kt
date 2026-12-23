package com.example.financacelular.deteccao

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.example.financacelular.design.componentes.BotaoPrincipal
import com.example.financacelular.design.componentes.CampoApp
import com.example.financacelular.design.tema.RoxoHero

@Composable
internal fun EtapaDescricao(descricao: String, aoMudar: (String) -> Unit, aoContinuar: () -> Unit) {
    CampoApp(valor = descricao, aoMudar = aoMudar, rotulo = "Descrição", modifier = Modifier.fillMaxWidth())
    BotaoPrincipal(
        "Continuar",
        aoContinuar,
        modifier = Modifier.fillMaxWidth(),
        cor = RoxoHero,
        enabled = descricao.isNotBlank()
    )
}
