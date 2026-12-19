package com.syncrodrone.app

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen

/** Telas do app. Novos menus entram aqui. */
enum class Tela { Inicio, OrdemServico, Andamento, Registros, Graficos, Financeiro, Estoque, Plugins, Configuracoes, Equipe, Regras, Avisos, Auditoria }

class MainActivity : ComponentActivity() {
    // OS pedida pela notificação tocada
    private val osParaAbrir = mutableStateOf<Int?>(null)
    // Conta as voltas ao app, para checar avisos novos
    private val retomadas = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        lerIntent(intent)
        setContent {
            TemaSyncroDrone {
                // Abertura: na primeira vez "Criado por BLVCK BLOC" + logo; depois, só a logo (rápida)
                val primeiraVez = rememberSaveable { !Abertura.jaVista(this) }
                var abertura by rememberSaveable { mutableStateOf(true) }
                if (abertura) {
                    AberturaApp(primeiraVez) { Abertura.marcarVista(this); abertura = false }
                } else {
                    App(osParaAbrir.value, { osParaAbrir.value = null }, retomadas.intValue)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        lerIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        retomadas.intValue++
    }

    private fun lerIntent(i: Intent?) {
        val n = i?.getIntExtra(Notificacoes.EXTRA_OS, -1) ?: -1
        if (n > 0) osParaAbrir.value = n
    }
}

@Composable
fun App(osParaAbrir: Int? = null, consumirOs: () -> Unit = {}, retomadas: Int = 0) {
    val context = LocalContext.current
    val servidor = remember { Servidor.doApp(context) }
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

    // Suporte SYNCRONAG: só a tela de pedidos de plugins (prévia do nosso painel)
    if (s.suporte) {
        TelaSuporte(servidor, s) {
            servidor.sair()
            sessao = null
        }
        return
    }
    var versaoPlugins by remember { mutableIntStateOf(0) }
    val estoqueAtivo = remember(versaoPlugins, tela) { servidor.pluginAtivo(s.empresa, "estoque") }

    // ---------- Notificações do ADM ----------
    var avisosNovos by remember { mutableIntStateOf(0) }
    fun checarAvisos() {
        if (!s.adm) return
        servidor.verificarAtrasos(s)
        if (Notificacoes.permitido(context)) {
            Notificacoes.mostrar(context, servidor.avisosParaNotificar(s), s.empresaNome)
        }
        avisosNovos = servidor.avisos(s.empresa).count { !it.lido }
    }
    val pedirPermissao = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { checarAvisos() }
    LaunchedEffect(s.usuarioId) {
        if (s.adm && Build.VERSION.SDK_INT >= 33 && !Notificacoes.permitido(context)) {
            pedirPermissao.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    LaunchedEffect(s.usuarioId, retomadas, tela) { checarAvisos() }
    // Pedido de avaliação na Play Store: só ADM, na tela inicial, depois de um bom uso
    LaunchedEffect(s.usuarioId, tela) {
        if (s.adm && tela == Tela.Inicio) {
            val activity = context as? android.app.Activity
            if (activity != null) {
                runCatching {
                    Avaliacao.talvezPedir(activity, servidor.ordens(s).count { it.status == StatusOs.Entregue })
                }
            }
        }
    }

    // Notificação tocada: abre a OS nos Registros
    var abrirNosRegistros by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(osParaAbrir) {
        if (osParaAbrir != null) {
            abrirNosRegistros = osParaAbrir
            estados.removeState(Tela.Registros.name)
            tela = Tela.Registros
            consumirOs()
        }
    }

    fun sairDaConta() {
        servidor.sair()
        // Nada do que foi digitado (buscas, formulários) passa para o próximo login
        Tela.entries.forEach { estados.removeState(it.name) }
        sessao = null
    }

    fun ir(destino: Tela) {
        abrirNosRegistros = null
        // Voltando ao início, a OS começa limpa da próxima vez
        if (destino == Tela.Inicio) estados.removeState(Tela.OrdemServico.name)
        tela = destino
    }
    val voltar = { ir(if (tela == Tela.Equipe || tela == Tela.Regras) Tela.Configuracoes else Tela.Inicio) }
    BackHandler(enabled = tela != Tela.Inicio) { voltar() }

    // Regras da oficina (prazos, categorias, checklist) para todas as telas
    var versaoRegras by remember { mutableIntStateOf(0) }
    val regras = remember(s.empresa, versaoRegras) { servidor.regras(s.empresa) }
    CompositionLocalProvider(LocalRegras provides regras) {
        estados.SaveableStateProvider(tela.name) {
            when (tela) {
                Tela.Inicio -> TelaInicio(
                    s,
                    pendentes = if (s.adm) servidor.ordens(s).count { it.pendente } else 0,
                    abertas = servidor.ordens(s).filter { it.status.aberta },
                    avisosNovos = avisosNovos,
                    estoqueAtivo = estoqueAtivo,
                    abrir = { ir(it) },
                    sair = { sairDaConta() },
                )
                Tela.OrdemServico -> TelaOrdemServico(servidor, s, voltar)
                Tela.Andamento -> TelaRegistros(servidor, s, voltar, abaInicial = "andamento")
                Tela.Registros -> TelaRegistros(servidor, s, voltar, abrirInicial = abrirNosRegistros)
                Tela.Graficos -> TelaGraficos(servidor, s, voltar)
                Tela.Regras -> TelaRegras(servidor, s, { ir(Tela.Configuracoes) }) { versaoRegras++ }
                Tela.Plugins -> TelaPlugins(servidor, s, voltar) { versaoPlugins++ }
                Tela.Estoque -> TelaEstoque(servidor, s, voltar)
                Tela.Financeiro -> TelaFinanceiro(servidor, s, voltar) { n ->
                    abrirNosRegistros = n
                    estados.removeState(Tela.Registros.name)
                    tela = Tela.Registros
                }
                Tela.Auditoria -> TelaAuditoria(servidor, s, voltar) { n ->
                    abrirNosRegistros = n
                    estados.removeState(Tela.Registros.name)
                    tela = Tela.Registros
                }
                Tela.Avisos -> TelaAvisos(servidor, s, voltar) { n ->
                    abrirNosRegistros = n
                    estados.removeState(Tela.Registros.name)
                    tela = Tela.Registros
                }
                Tela.Configuracoes -> TelaConfiguracoes(
                    sessao = s,
                    voltar = voltar,
                    abrirEquipe = { ir(Tela.Equipe) },
                    abrirRegras = { ir(Tela.Regras) },
                    trocarLogo = { servidor.definirLogo(context, s, it) },
                    pedirExclusao = { contato, motivo ->
                        try { servidor.pedirExclusaoConta(s, contato, motivo); null } catch (e: ErroServidor) { e.message }
                    },
                    renomearEmpresa = { n ->
                        try { sessao = servidor.renomearEmpresa(s, n); null } catch (e: ErroServidor) { e.message }
                    },
                    mudarMeuNome = { n ->
                        try { sessao = servidor.mudarMeuNome(s, n); null } catch (e: ErroServidor) { e.message }
                    },
                    trocarSenha = { atual, nova, repetir ->
                        try { servidor.trocarMinhaSenha(s, atual, nova, repetir); null } catch (e: ErroServidor) { e.message }
                    },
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
}
