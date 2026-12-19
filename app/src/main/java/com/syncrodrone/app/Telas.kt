package com.syncrodrone.app

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.AlertDialog
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private class ItemMenu(
    val tela: Tela,
    val titulo: String,
    val descricao: String,
    val icone: ImageVector,
)

// Menus da tela inicial. Para um menu novo: some um item aqui e uma tela no enum Tela.
/** Ícone de gráfico de barras (desenhado aqui, o pacote básico de ícones não tem). */
private val IconeGrafico: ImageVector by lazy {
    ImageVector.Builder("grafico", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = androidx.compose.ui.graphics.SolidColor(Color.Black)) {
            moveTo(4f, 20f); lineTo(4f, 12f); lineTo(8f, 12f); lineTo(8f, 20f); close()
            moveTo(10f, 20f); lineTo(10f, 4f); lineTo(14f, 4f); lineTo(14f, 20f); close()
            moveTo(16f, 20f); lineTo(16f, 9f); lineTo(20f, 9f); lineTo(20f, 20f); close()
        }
    }.build()
}

/** Ícone de cifrão/moeda (desenhado aqui). */
private val IconeFinanceiro: ImageVector by lazy {
    ImageVector.Builder("financeiro", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = androidx.compose.ui.graphics.SolidColor(Color.Black)) {
            // Cédula: retângulo com um círculo no meio
            moveTo(2f, 6f); lineTo(22f, 6f); lineTo(22f, 18f); lineTo(2f, 18f); close()
            moveTo(4f, 8f); lineTo(4f, 16f); lineTo(20f, 16f); lineTo(20f, 8f); close()
            moveTo(12f, 9f); arcTo(3f, 3f, 0f, true, true, 12f, 15f); arcTo(3f, 3f, 0f, true, true, 12f, 9f); close()
        }
    }.build()
}

private val menus = listOf(
    ItemMenu(Tela.OrdemServico, "Registrar ordem de serviço", "Nova entrada de drone na oficina", Icons.Filled.Add),
    ItemMenu(Tela.Andamento, "OS em andamento", "Drones na oficina e o que falta", Icons.Filled.Build),
    ItemMenu(Tela.Registros, "Registros", "Arquivo de todas as OS por ano e mês", Icons.AutoMirrored.Filled.List),
    ItemMenu(Tela.Graficos, "Gráficos", "Como estão as manutenções (só ADM)", IconeGrafico),
    ItemMenu(Tela.Financeiro, "Financeiro", "Orçamentos, cobranças e faturamento (plugin)", IconeFinanceiro),
    ItemMenu(Tela.Estoque, "Estoque", "Peças de cada unidade (plugin)", Icons.Filled.ShoppingCart),
    ItemMenu(Tela.Plugins, "Plugins", "Recursos extras da SYNCRONAG", Icons.Filled.Star),
    ItemMenu(Tela.Configuracoes, "Configurações", "Conta e preferências do app", Icons.Filled.Settings),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelaInicio(
    sessao: Sessao,
    pendentes: Int,
    abertas: List<OrdemServico>,
    avisosNovos: Int,
    estoqueAtivo: Boolean,
    abrir: (Tela) -> Unit,
) {
    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // Logo da empresa (sem logo cadastrada, a da SYNCRONAG)
                        Box(
                            Modifier
                                .size(40.dp)
                                .background(Color.White, RoundedCornerShape(10.dp))
                                .padding(3.dp),
                        ) { LogoEmpresa(sessao.empresa, 34.dp) }
                        Spacer(Modifier.width(10.dp))
                        Text(sessao.empresaNome, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            )
        },
    ) { margens ->
        Column(
            Modifier
                .padding(margens)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column {
                Text("Olá, ${sessao.nome.substringBefore(' ')}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text("${sessao.nome} · ${sessao.papel.rotulo}", style = MaterialTheme.typography.bodyMedium)
            }
            if (sessao.adm) {
                Card(
                    onClick = { abrir(Tela.Avisos) },
                    colors = CardDefaults.cardColors(
                        containerColor = if (avisosNovos > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = if (avisosNovos > 0) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Notifications, contentDescription = null)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            when (avisosNovos) {
                                0 -> "Avisos · nenhum novo"
                                1 -> "1 aviso novo"
                                else -> "$avisosNovos avisos novos"
                            },
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
            if (sessao.adm && pendentes > 0) {
                Card(
                    onClick = { abrir(Tela.Registros) },
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF0D9), contentColor = Color(0xFF3D2600)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        if (pendentes == 1) "1 edição de OS aguardando sua confirmação"
                        else "$pendentes edições de OS aguardando sua confirmação",
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
            menus.filter {
                when (it.tela) {
                    Tela.Graficos, Tela.Plugins -> sessao.adm
                    Tela.Estoque -> estoqueAtivo
                    Tela.Financeiro -> estoqueAtivo && sessao.adm
                    else -> true
                }
            }.forEach { item ->
                Card(
                    onClick = { abrir(item.tela) },
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        Modifier.padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(item.icone, contentDescription = null, Modifier.size(32.dp))
                        Spacer(Modifier.width(16.dp))
                        Column {
                            Text(
                                item.titulo,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                if (item.tela == Tela.Andamento && abertas.isNotEmpty())
                                    "${abertas.size} na oficina · ${abertas.count { it.status == StatusOs.Pronto }} prontas"
                                else item.descricao,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Tela com barra de título e botão de voltar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelaComVoltar(
    titulo: String,
    voltar: () -> Unit,
    conteudo: @Composable () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(titulo) },
                navigationIcon = {
                    IconButton(onClick = voltar) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                    }
                },
            )
        },
    ) { margens ->
        Column(
            Modifier
                .padding(margens)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
        ) { conteudo() }
    }
}

@Composable
fun TelaEmConstrucao(titulo: String, texto: String, voltar: () -> Unit) {
    TelaComVoltar(titulo, voltar) {
        Text("Em construção", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        Text(texto, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
fun TelaConfiguracoes(
    sessao: Sessao,
    voltar: () -> Unit,
    abrirEquipe: () -> Unit,
    abrirRegras: () -> Unit,
    trocarLogo: (android.net.Uri) -> Boolean,
    /** Troca a própria senha (atual, nova, repetir): null = ok; senão, a mensagem de erro. */
    trocarSenha: (String, String, String) -> String?,
    pedirExclusao: (String, String) -> String?,
    sair: () -> Unit,
) {
    var vendoPolitica by remember { mutableStateOf(false) }
    var excluindo by remember { mutableStateOf(false) }
    var trocandoSenha by remember { mutableStateOf(false) }
    var avisoSenha by remember { mutableStateOf<String?>(null) }
    var versaoLogo by remember { mutableIntStateOf(0) }
    var avisoLogo by remember { mutableStateOf<String?>(null) }
    val escolherLogo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            avisoLogo = if (trocarLogo(uri)) { versaoLogo++; "Logo atualizada." } else "Não foi possível usar essa imagem."
        }
    }
    TelaComVoltar("Configurações", voltar) {
        Row(Modifier.padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            LogoEmpresa(sessao.empresa, 64.dp, versao = versaoLogo)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(sessao.empresaNome, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    "Logo usada no app e nos PDFs. Cadastrada pelo suporte SYNCRONAG.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        if (sessao.adm) {
            OutlinedButton(
                onClick = { escolherLogo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
            ) { Text("Trocar logo (modo de teste)") }
            avisoLogo?.let { Text(it, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(bottom = 8.dp)) }
        }
        if (sessao.adm) {
            Card(
                onClick = abrirEquipe,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("Técnicos e unidades", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("Unidades, técnicos, senhas e bloqueio", style = MaterialTheme.typography.bodyMedium)
                }
            }
            Card(
                onClick = abrirRegras,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("Regras da oficina", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("Prazos, categorias de problema e checklist", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        Linha("Empresa", sessao.empresaNome)
        Linha("Nome", sessao.nome)
        Linha("Usuário", sessao.login)
        Linha("Perfil", sessao.papel.rotulo)
        Linha("Servidor", "Modo de teste (só neste celular)")
        val ctx = LocalContext.current
        val versao = ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "-"
        Linha("Versão", versao)
        Spacer(Modifier.height(24.dp))
        avisoSenha?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        OutlinedButton(onClick = { trocandoSenha = true }, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
            Text("Trocar minha senha")
        }
        TextButton(onClick = { vendoPolitica = true }) { Text("Política de privacidade") }
        TextButton(onClick = { excluindo = true }) { Text("Solicitar exclusão da minha conta", color = MaterialTheme.colorScheme.error) }
        OutlinedButton(onClick = sair, modifier = Modifier.fillMaxWidth()) {
            Text("Sair da conta")
        }
    }
    if (vendoPolitica) TelaPrivacidade { vendoPolitica = false }
    if (excluindo) {
        DialogoExclusaoConta(pedirExclusao) { enviado ->
            excluindo = false
            if (enviado) avisoSenha = "Pedido de exclusão enviado à SYNCRONAG."
        }
    }
    if (trocandoSenha) {
        var atual by remember { mutableStateOf("") }
        var nova by remember { mutableStateOf("") }
        var repetir by remember { mutableStateOf("") }
        var erro by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { trocandoSenha = false },
            title = { Text("Trocar minha senha") },
            text = {
                Column {
                    Text("A senha também é a sua assinatura nas ordens de serviço.", style = MaterialTheme.typography.bodySmall)
                    listOf(
                        Triple("Senha atual", atual) { v: String -> atual = v },
                        Triple("Nova senha", nova) { v: String -> nova = v },
                        Triple("Repetir nova senha", repetir) { v: String -> repetir = v },
                    ).forEach { (rotulo, valor, mudar) ->
                        OutlinedTextField(
                            value = valor, onValueChange = { mudar(it); erro = null },
                            label = { Text(rotulo) }, singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                    erro?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    erro = trocarSenha(atual, nova, repetir)
                    if (erro == null) { trocandoSenha = false; avisoSenha = "Senha alterada." }
                }) { Text("Salvar") }
            },
            dismissButton = { TextButton(onClick = { trocandoSenha = false }) { Text("Cancelar") } },
        )
    }
}

@Composable
fun Linha(rotulo: String, valor: String) {
    Column(Modifier.padding(vertical = 10.dp)) {
        Text(rotulo, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Text(valor, style = MaterialTheme.typography.bodyLarge)
    }
    HorizontalDivider()
}

/** Avisos do ADM: o que os técnicos fizeram. Toque abre a OS. */
@Composable
fun TelaAvisos(servidor: Servidor, sessao: Sessao, voltar: () -> Unit, abrirOs: (Int) -> Unit) {
    val avisos = remember { servidor.avisos(sessao.empresa).sortedByDescending { it.em } }
    // Ao abrir a tela, todos ficam lidos
    androidx.compose.runtime.LaunchedEffect(Unit) { servidor.marcarAvisosLidos(sessao) }
    val dh = java.text.SimpleDateFormat("dd/MM 'às' HH:mm", java.util.Locale("pt", "BR"))
    TelaComVoltar("Avisos", voltar) {
        if (avisos.isEmpty()) Text("Nenhum aviso ainda. Quando um técnico registrar, mudar o status, finalizar ou entregar uma OS, aparece aqui e no celular.")
        avisos.forEach { a ->
            Card(
                onClick = { abrirOs(a.numero) },
                colors = CardDefaults.cardColors(
                    containerColor = if (a.lido) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.primaryContainer,
                ),
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
            ) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            a.titulo,
                            fontWeight = if (a.lido) FontWeight.Normal else FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        Text(dh.format(a.em), style = MaterialTheme.typography.bodySmall)
                    }
                    Text(a.texto, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
