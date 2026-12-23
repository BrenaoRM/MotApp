package com.example.financacelular.navegacao

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Home
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector

internal enum class DestinoPrincipal(
    val rota: String,
    val titulo: String,
    val rotulo: String,
    val icone: ImageVector,
    val iconeSelecionado: ImageVector
) {
    INICIO("inicio", "Início", "Início", Icons.Outlined.Home, Icons.Filled.Home),
    ANALISE("analise", "Análise", "Análise", Icons.Outlined.Analytics, Icons.Filled.Analytics),
    CALENDARIO("calendario", "Calendário", "Agenda", Icons.Outlined.CalendarMonth, Icons.Filled.CalendarMonth),
    ASSISTENTE("assistente", "Assistente", "Assistente", Icons.Outlined.AutoAwesome, Icons.Filled.AutoAwesome)
}
