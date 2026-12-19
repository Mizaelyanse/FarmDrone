package com.syncrodrone.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Azul da marca (fixo, para o topo ficar igual no modo claro e escuro). */
val AzulMarca = Color(0xFF1877F2)

/** Topo azul com a logo e o nome SYNCRONAG (tela de login e tela inicial). */
@Composable
fun CabecalhoSyncronag() {
    Column(
        Modifier
            .fillMaxWidth()
            .background(AzulMarca)
            .statusBarsPadding()
            .padding(top = 20.dp, bottom = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(painterResource(R.drawable.ic_logo_desenho), contentDescription = null, modifier = Modifier.size(64.dp))
        Text(
            "SYNCRONAG",
            color = Color.White,
            fontSize = 30.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 2.sp,
        )
    }
}

/** Área branca de cantos arredondados que sobe por cima do topo azul. */
@Composable
fun FolhaBranca(topo: androidx.compose.ui.unit.Dp = 24.dp, conteudo: @Composable () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.background,
        shape = RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp),
        modifier = Modifier.fillMaxWidth().offset(y = (-36).dp),
    ) {
        Column(Modifier.padding(start = 24.dp, end = 24.dp, top = topo, bottom = 24.dp)) { conteudo() }
    }
}

/** Botão flutuante no canto inferior direito, acima da barra do celular: abre a política de privacidade. */
@Composable
fun BoxScope.BotaoPrivacidade(abrir: () -> Unit) {
    Box(
        Modifier
            .align(Alignment.BottomEnd)
            .navigationBarsPadding()
            .padding(bottom = 20.dp)
            .size(52.dp)
            .background(AzulMarca, RoundedCornerShape(topStart = 12.dp, bottomStart = 12.dp))
            .clickable(role = Role.Button, onClickLabel = "Abrir política de privacidade") { abrir() }
            .semantics { contentDescription = "Política de privacidade" },
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Filled.Lock, contentDescription = null, tint = Color.White, modifier = Modifier.size(26.dp))
    }
}

/** Título de seção com linhas dos dois lados ("—— Menu ——"). */
@Composable
fun TituloComLinhas(texto: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        HorizontalDivider(Modifier.weight(1f))
        Text(
            texto,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
        HorizontalDivider(Modifier.weight(1f))
    }
}

private class Atalho(val tela: Tela, val titulo: String, val icone: ImageVector, val detalhe: String = "")

/** Caixinha do menu: ícone azul e nome, borda fina, como no modelo. */
@Composable
private fun CaixaMenu(a: Atalho, modifier: Modifier, abrir: () -> Unit) {
    Surface(
        onClick = abrir,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.heightIn(min = 96.dp),
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(a.icone, contentDescription = null, tint = AzulMarca, modifier = Modifier.size(30.dp))
            Spacer(Modifier.width(12.dp))
            Column {
                Text(a.titulo, style = MaterialTheme.typography.bodyLarge)
                if (a.detalhe.isNotBlank()) {
                    Text(a.detalhe, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** Tela inicial: topo azul, empresa e usuário, menu em caixinhas, privacidade na lateral e "Mais opções". */
@Composable
fun TelaInicio(
    sessao: Sessao,
    pendentes: Int,
    abertas: List<OrdemServico>,
    avisosNovos: Int,
    estoqueAtivo: Boolean,
    abrir: (Tela) -> Unit,
    sair: () -> Unit,
) {
    var vendoPolitica by rememberSaveable { mutableStateOf(false) }
    var maisOpcoes by rememberSaveable { mutableStateOf(false) }

    val prontas = abertas.count { it.status == StatusOs.Pronto }
    val atalhos = buildList {
        add(Atalho(Tela.OrdemServico, "Registrar OS", Icons.Filled.Add))
        add(Atalho(Tela.Andamento, "OS em andamento", Icons.Filled.Build, if (abertas.isEmpty()) "" else "${abertas.size} na oficina · $prontas prontas"))
        // Gráficos à esquerda e Registros à direita: "Registros" não fica embaixo de "Registrar OS"
        if (sessao.adm) add(Atalho(Tela.Graficos, "Gráficos", IconeGrafico))
        if (!sessao.adm && estoqueAtivo) add(Atalho(Tela.Estoque, "Estoque", Icons.Filled.ShoppingCart)) // técnico: Estoque | Registros
        add(Atalho(Tela.Registros, "Registros", Icons.AutoMirrored.Filled.List))
        if (sessao.adm && estoqueAtivo) add(Atalho(Tela.Financeiro, "Financeiro", IconeFinanceiro))
        if (sessao.adm && estoqueAtivo) add(Atalho(Tela.Estoque, "Estoque", Icons.Filled.ShoppingCart))
        if (sessao.adm) add(Atalho(Tela.Avisos, "Avisos", Icons.Filled.Notifications, if (avisosNovos > 0) "$avisosNovos novo(s)" else ""))
        if (sessao.adm) add(Atalho(Tela.Plugins, "Plugins", Icons.Filled.Star))
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding()) {
            CabecalhoSyncronag()
            FolhaBranca(topo = 16.dp) {
                // Empresa e usuário: logo à esquerda, nomes à direita
                Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    LogoEmpresa(sessao.empresa, 64.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(sessao.empresaNome, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(
                            "${sessao.nome} · ${sessao.papel.rotulo}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                // Avisos importantes em faixas discretas
                if (sessao.adm && pendentes > 0) {
                    Faixa(
                        if (pendentes == 1) "1 edição de OS aguardando sua confirmação" else "$pendentes edições de OS aguardando sua confirmação",
                        Color(0xFFFFF0D9), Color(0xFF3D2600),
                    ) { abrir(Tela.Registros) }
                }
                if (sessao.adm && avisosNovos > 0) {
                    Faixa(if (avisosNovos == 1) "1 aviso novo" else "$avisosNovos avisos novos", AzulMarca.copy(alpha = 0.12f), AzulMarca) {
                        abrir(Tela.Avisos)
                    }
                }

                TituloComLinhas("Menu")
                atalhos.chunked(2).forEach { linha ->
                    Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        linha.forEach { a -> CaixaMenu(a, Modifier.weight(1f)) { abrir(a.tela) } }
                        if (linha.size == 1) Spacer(Modifier.weight(1f))
                    }
                }

                // Mais opções (como no modelo): configurações do usuário e auditoria (ADM)
                Spacer(Modifier.height(24.dp))
                Row(
                    Modifier.fillMaxWidth().clickable { maisOpcoes = !maisOpcoes }.padding(vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Mais opções", style = MaterialTheme.typography.titleMedium, color = AzulMarca, modifier = Modifier.weight(1f))
                    Icon(if (maisOpcoes) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, contentDescription = null, tint = AzulMarca)
                }
                if (maisOpcoes) {
                    OpcaoLista("Configurações") { abrir(Tela.Configuracoes) }
                    if (sessao.adm) OpcaoLista("Auditoria") { abrir(Tela.Auditoria) }
                }
                Spacer(Modifier.height(72.dp)) // espaço para o cadeado não cobrir nada
            }
        }
        BotaoPrivacidade { vendoPolitica = true }
    }
    if (vendoPolitica) TelaPrivacidade { vendoPolitica = false }
}

@Composable
private fun Faixa(texto: String, fundo: Color, cor: Color, abrir: () -> Unit) {
    Text(
        texto,
        color = cor,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .background(fundo, RoundedCornerShape(10.dp))
            .clickable { abrir() }
            .padding(14.dp),
    )
}

@Composable
private fun OpcaoLista(texto: String, cor: Color = MaterialTheme.colorScheme.onSurface, abrir: () -> Unit) {
    Text(
        texto,
        color = cor,
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.fillMaxWidth().clickable { abrir() }.padding(vertical = 12.dp, horizontal = 4.dp),
    )
    HorizontalDivider()
}
