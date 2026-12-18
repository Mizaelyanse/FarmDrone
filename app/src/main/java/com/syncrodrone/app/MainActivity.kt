package com.syncrodrone.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen

/** Telas do app. Novos menus entram aqui. */
enum class Tela { Inicio, OrdemServico, Registros, Configuracoes }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TemaSyncroDrone { App() }
        }
    }
}

@Composable
fun App() {
    val context = LocalContext.current
    val auth = remember { Autenticacao.criar(context.applicationContext) }
    var usuario by remember { mutableStateOf(auth.usuarioAtual()) }
    var tela by rememberSaveable { mutableStateOf(Tela.Inicio) }

    val logado = usuario
    if (logado == null) {
        TelaLogin(auth) {
            tela = Tela.Inicio
            usuario = auth.usuarioAtual()
        }
        return
    }

    BackHandler(enabled = tela != Tela.Inicio) { tela = Tela.Inicio }
    val voltar = { tela = Tela.Inicio }

    when (tela) {
        Tela.Inicio -> TelaInicio(abrir = { tela = it })
        Tela.OrdemServico -> TelaEmConstrucao(
            titulo = "Registrar ordem de serviço",
            texto = "Aqui vai o formulário da ordem de serviço: cliente, drone, defeito e serviço.",
            voltar = voltar,
        )
        Tela.Registros -> TelaEmConstrucao(
            titulo = "Registros",
            texto = "Aqui vão aparecer as ordens de serviço salvas, com busca e filtros.",
            voltar = voltar,
        )
        Tela.Configuracoes -> TelaConfiguracoes(
            email = logado,
            modoTeste = auth.modoTeste,
            voltar = voltar,
            sair = {
                auth.sair()
                usuario = null
            },
        )
    }
}
