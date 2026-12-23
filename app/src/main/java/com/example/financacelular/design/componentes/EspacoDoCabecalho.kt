package com.example.financacelular.design.componentes

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Altura do cabeçalho; as telas com cabeçalho a usam como espaço no topo da lista para ele subir junto com elas. */
val LocalEspacoCabecalho = compositionLocalOf { 0.dp }

/** Primeiro item das listas das abas: reserva exatamente a altura do cabeçalho que fica sobre a lista. */
fun LazyListScope.espacoDoCabecalho() {
    item(key = "espaco_cabecalho", contentType = "espaco_cabecalho") {
        Spacer(Modifier.height(LocalEspacoCabecalho.current))
    }
}
