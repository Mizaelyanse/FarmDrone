package com.syncodrone.app

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Cores provisórias até termos logo e identidade visual
private val Azul = Color(0xFF0B5FA5)
private val AzulClaro = Color(0xFF9CCBFF)

private val Claro = lightColorScheme(
    primary = Azul,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD3E4FF),
    onPrimaryContainer = Color(0xFF001C38),
    background = Color(0xFFF7F9FC),
    surface = Color(0xFFF7F9FC),
)

private val Escuro = darkColorScheme(
    primary = AzulClaro,
    onPrimary = Color(0xFF00315B),
    primaryContainer = Color(0xFF004881),
    onPrimaryContainer = Color(0xFFD3E4FF),
)

@Composable
fun TemaSyncoDrone(conteudo: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) Escuro else Claro,
        content = conteudo,
    )
}
