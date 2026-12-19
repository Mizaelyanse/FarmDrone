package com.syncrodrone.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Locale

internal val dataHoraCurta = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("pt", "BR"))

/** Plugins da empresa: o ADM mostra interesse e a SYNCRONAG libera. */
@Composable
fun TelaPlugins(servidor: Servidor, sessao: Sessao, voltar: () -> Unit, mudou: () -> Unit) {
    var versao by remember { mutableStateOf(0) }
    var aviso by remember { mutableStateOf<String?>(null) }
    TelaComVoltar("Plugins", voltar) {
        Text(
            "Recursos extras que a SYNCRONAG libera para a sua empresa. Toque em \"Tenho interesse\": " +
                "o pedido chega para nós e, aprovado, o menu do plugin aparece no app.",
            style = MaterialTheme.typography.bodyMedium,
        )
        aviso?.let { Text(it, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp)) }
        PLUGINS.forEach { p ->
            val st = remember(versao) { servidor.statusPlugin(sessao.empresa, p.id) }
            Card(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(p.nome, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text(
                            if (!p.pronto) "Em breve" else st.rotulo,
                            style = MaterialTheme.typography.labelMedium,
                            color = when {
                                !p.pronto -> MaterialTheme.colorScheme.onSurfaceVariant
                                st == StatusPlugin.Ativo -> Color(0xFF14532D)
                                st == StatusPlugin.Pendente -> Color(0xFF7A3E00)
                                else -> MaterialTheme.colorScheme.primary
                            },
                        )
                    }
                    Text(p.descricao, style = MaterialTheme.typography.bodyMedium)
                    if (p.pronto && (st == StatusPlugin.Disponivel || st == StatusPlugin.Recusado)) {
                        Button(onClick = {
                            aviso = try {
                                servidor.pedirPlugin(sessao, p.id)
                                versao++
                                mudou()
                                "Pedido de \"${p.nome}\" enviado para a SYNCRONAG."
                            } catch (e: ErroServidor) {
                                e.message
                            }
                        }) { Text("Tenho interesse") }
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** Tela do suporte SYNCRONAG (prévia do nosso painel): pedidos de plugins. */
@Composable
fun TelaSuporte(servidor: Servidor, sessao: Sessao, sair: () -> Unit) {
    var pedidos by remember { mutableStateOf(servidor.pedidos()) }
    TelaComVoltar("Suporte SYNCRONAG", sair) {
        Text(
            "Prévia do painel da SYNCRONAG. Aqui chegam os pedidos de plugins das empresas.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Titulo("Pedidos aguardando")
        val pend = pedidos.filter { it.status == StatusPlugin.Pendente }
        if (pend.isEmpty()) Text("Nenhum pedido aguardando.")
        pend.forEach { p ->
            val nome = PLUGINS.firstOrNull { it.id == p.plugin }?.nome ?: p.plugin
            Card(
                Modifier.fillMaxWidth().padding(top = 10.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF0D9), contentColor = Color(0xFF3D2600)),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${p.empresaNome} · $nome", fontWeight = FontWeight.Bold)
                    Text("Pedido por ${p.pedidoPor} em ${dataHoraCurta.format(p.em)}")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            servidor.responderPedido(sessao, p.empresa, p.plugin, true)
                            pedidos = servidor.pedidos()
                        }) { Text("Aprovar") }
                        OutlinedButton(onClick = {
                            servidor.responderPedido(sessao, p.empresa, p.plugin, false)
                            pedidos = servidor.pedidos()
                        }) { Text("Recusar") }
                    }
                }
            }
        }
        Titulo("Pedidos de exclusão de conta")
        var exclusoes by remember { mutableStateOf(servidor.pedidosExclusao()) }
        val abertas = exclusoes.filter { it.concluidoEm == 0L }
        if (abertas.isEmpty()) Text("Nenhum pedido aguardando.")
        abertas.forEach { p ->
            Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Text("${p.nome} · ${p.empresaNome}", fontWeight = FontWeight.SemiBold)
                Text("Contato: ${p.contato}" + if (p.motivo.isNotBlank()) " · ${p.motivo}" else "", style = MaterialTheme.typography.bodySmall)
                Text("Pedido em ${dataHoraCurta.format(p.em)}. Confirme com a pessoa antes de concluir.", style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { servidor.concluirExclusao(sessao, p.id); exclusoes = servidor.pedidosExclusao() }) {
                    Text("Concluir exclusão", color = MaterialTheme.colorScheme.error)
                }
            }
            HorizontalDivider()
        }
        Titulo("Administradores travados")
        var travados by remember { mutableStateOf(servidor.admsTravados()) }
        if (travados.isEmpty()) Text("Nenhum administrador travado.")
        travados.forEach { u ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${u.nome} · empresa ${u.empresa}", modifier = Modifier.weight(1f))
                TextButton(onClick = { servidor.destravarAdm(sessao, u.empresa, u.id); travados = servidor.admsTravados() }) { Text("Destravar") }
            }
        }
        Titulo("Respondidos")
        pedidos.filter { it.status != StatusPlugin.Pendente }.forEach { p ->
            val nome = PLUGINS.firstOrNull { it.id == p.plugin }?.nome ?: p.plugin
            Column(Modifier.padding(vertical = 8.dp)) {
                Text("${p.empresaNome} · $nome · ${p.status.rotulo}", fontWeight = FontWeight.SemiBold)
                Text("por ${p.respondidoPor} em ${dataHoraCurta.format(p.respondidoEm)}", style = MaterialTheme.typography.bodySmall)
            }
            HorizontalDivider()
        }
        Spacer(Modifier.height(24.dp))
        OutlinedButton(onClick = sair, modifier = Modifier.fillMaxWidth()) { Text("Sair da conta") }
    }
}
