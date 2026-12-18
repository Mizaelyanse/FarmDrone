package com.syncrodrone.app

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Azul da logo
private val Azul = Color(0xFF1877F2)
private val AzulClaro = Color(0xFFA2C8FA)

private val Claro = lightColorScheme(
    primary = Azul,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE9FD),
    onPrimaryContainer = Color(0xFF002A5C),
    background = Color(0xFFF7F9FC),
    surface = Color(0xFFF7F9FC),
)

private val Escuro = darkColorScheme(
    primary = AzulClaro,
    onPrimary = Color(0xFF002A5C),
    primaryContainer = Color(0xFF0B4FA8),
    onPrimaryContainer = Color(0xFFDCE9FD),
)

@Composable
fun TemaSyncroDrone(conteudo: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) Escuro else Claro,
        content = conteudo,
    )
}
