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
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen

/** Telas do app. Novos menus entram aqui. */
enum class Tela { Inicio, OrdemServico, Registros, Configuracoes, Tecnicos }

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

    val repo = remember { Repositorio(context.applicationContext) }
    // Guarda o que foi digitado numa tela enquanto se vai a outra (ex.: OS -> Técnicos -> OS)
    val estados = rememberSaveableStateHolder()
    var origemTecnicos by rememberSaveable { mutableStateOf(Tela.Configuracoes) }

    fun ir(destino: Tela) {
        // Voltando ao início, a OS começa limpa da próxima vez
        if (destino == Tela.Inicio) estados.removeState(Tela.OrdemServico.name)
        tela = destino
    }
    fun abrirTecnicos(de: Tela) {
        origemTecnicos = de
        tela = Tela.Tecnicos
    }
    val voltar = { ir(if (tela == Tela.Tecnicos) origemTecnicos else Tela.Inicio) }
    BackHandler(enabled = tela != Tela.Inicio) { voltar() }

    estados.SaveableStateProvider(tela.name) {
        when (tela) {
            Tela.Inicio -> TelaInicio(abrir = { ir(it) })
            Tela.OrdemServico -> TelaOrdemServico(
                repo = repo,
                voltar = voltar,
                abrirTecnicos = { abrirTecnicos(Tela.OrdemServico) },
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
                abrirTecnicos = { abrirTecnicos(Tela.Configuracoes) },
                sair = {
                    auth.sair()
                    usuario = null
                },
            )
            Tela.Tecnicos -> TelaTecnicos(repo, voltar)
        }
    }
}
