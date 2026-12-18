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
enum class Tela { Inicio, OrdemServico, Andamento, Registros, Configuracoes, Equipe }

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
    val servidor = remember { Servidor(context.applicationContext) }
    var sessao by remember { mutableStateOf(servidor.sessaoAtual()) }
    var tela by rememberSaveable { mutableStateOf(Tela.Inicio) }
    // Guarda o que foi digitado numa tela enquanto se vai a outra
    val estados = rememberSaveableStateHolder()

    val s = sessao
    if (s == null) {
        TelaLogin(servidor) {
            tela = Tela.Inicio
            sessao = it
        }
        return
    }

    fun ir(destino: Tela) {
        // Voltando ao início, a OS começa limpa da próxima vez
        if (destino == Tela.Inicio) estados.removeState(Tela.OrdemServico.name)
        tela = destino
    }
    val voltar = { ir(if (tela == Tela.Equipe) Tela.Configuracoes else Tela.Inicio) }
    BackHandler(enabled = tela != Tela.Inicio) { voltar() }

    estados.SaveableStateProvider(tela.name) {
        when (tela) {
            Tela.Inicio -> TelaInicio(
                s,
                pendentes = if (s.adm) servidor.ordens(s).count { it.pendente } else 0,
                abertas = servidor.ordens(s).filter { it.status.aberta },
                abrir = { ir(it) },
            )
            Tela.OrdemServico -> TelaOrdemServico(servidor, s, voltar)
            Tela.Andamento -> TelaRegistros(servidor, s, voltar, andamento = true)
            Tela.Registros -> TelaRegistros(servidor, s, voltar)
            Tela.Configuracoes -> TelaConfiguracoes(
                sessao = s,
                voltar = voltar,
                abrirEquipe = { ir(Tela.Equipe) },
                trocarLogo = { servidor.definirLogo(s, it) },
                sair = {
                    servidor.sair()
                    // Nada do que foi digitado (buscas, formulários) passa para o próximo login
                    Tela.entries.forEach { estados.removeState(it.name) }
                    sessao = null
                },
            )
            Tela.Equipe -> TelaEquipe(servidor, s, voltar)
        }
    }
}
