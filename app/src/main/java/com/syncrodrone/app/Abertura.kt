package com.syncrodrone.app

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** Abertura que aparece uma única vez, na primeira vez que o app é aberto depois de instalado. */
object Abertura {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("abertura", Context.MODE_PRIVATE)
    fun jaVista(ctx: Context) = prefs(ctx).getBoolean("vista", false)
    fun marcarVista(ctx: Context) = prefs(ctx).edit().putBoolean("vista", true).apply()

    const val BLACK_BLOCK_MS = 5_000L
    const val SYNCRONAG_MS = 2_000L // depois do "Criado por" (só na primeira vez)
    const val RAPIDA_MS = 900L // aberturas seguintes: só a logo no fundo branco
}

/**
 * Primeira vez: "Criado por BLVCK BLOC" (5 s) e a logo SYNCRONAG (2 s).
 * Nas outras: só a logo SYNCRONAG no fundo branco, rápida.
 */
@Composable
fun AberturaApp(primeiraVez: Boolean, terminou: () -> Unit) {
    var etapa by rememberSaveable { mutableIntStateOf(if (primeiraVez) 0 else 1) }
    LaunchedEffect(etapa) {
        when (etapa) {
            0 -> { delay(Abertura.BLACK_BLOCK_MS); etapa = 1 }
            1 -> { delay(if (primeiraVez) Abertura.SYNCRONAG_MS else Abertura.RAPIDA_MS); terminou() }
        }
    }
    Box(Modifier.fillMaxSize().background(Color.White), contentAlignment = Alignment.Center) {
        AnimatedContent(etapa, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "abertura") { e ->
            if (e == 0) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    Image(painterResource(R.drawable.logo_blackblock), contentDescription = "Logo BLVCK BLOC", modifier = Modifier.size(64.dp))
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text("Criado por", color = Color(0xFF5F6368), fontSize = 14.sp)
                        Text("BLVCK BLOC", color = Color.Black, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                Image(painterResource(R.drawable.logo), contentDescription = "SYNCRONAG", modifier = Modifier.size(if (primeiraVez) 140.dp else 96.dp))
            }
        }
    }
}
