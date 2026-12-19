package com.syncrodrone.app

import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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

/** Escolher o novo status e dizer o que falta. */
@Composable
internal fun DialogoStatus(atual: StatusOs, opcoes: List<StatusOs>, cancelar: () -> Unit, salvar: (StatusOs, String) -> Unit) {
    var st by remember { mutableStateOf(atual) }
    var obs by remember { mutableStateOf("") }
    var erro by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = cancelar,
        title = { Text("Mudar status") },
        text = {
            Column {
                if (opcoes == StatusOs.antesDaAutorizacao) {
                    Text("Aguardando o cliente aprovar o orçamento: só triagem até lá.", style = MaterialTheme.typography.bodySmall)
                }
                opcoes.forEach { s ->
                    Row(
                        Modifier.fillMaxWidth().clickable { st = s }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.material3.RadioButton(selected = st == s, onClick = { st = s })
                        Text(s.rotulo)
                    }
                }
                OutlinedTextField(
                    value = obs,
                    onValueChange = { obs = it },
                    label = { Text("O que falta / observação") },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
                erro?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = { erro = try { salvar(st, obs); null } catch (e: ErroServidor) { e.message } }) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = cancelar) { Text("Cancelar") } },
    )
}

@Composable
internal fun DetalheRegistro(
    os: OrdemServico,
    sessao: Sessao,
    aviso: String?,
    voltar: () -> Unit,
    editar: () -> Unit,
    mudarStatus: () -> Unit,
    finalizar: () -> Unit,
    entregar: () -> Unit,
    historico: Int,
    abrirHistorico: () -> Unit,
    confirmar: () -> Unit,
    recusar: () -> Unit,
    transferir: () -> Unit,
    financeiro: @Composable () -> Unit = {},
    /** Grava na auditoria um acesso a dado sensível (CPF, PDF). */
    registrar: (String) -> Unit = {},
    /** Mudança rápida de status (botões grandes): null = ok; senão, o erro. */
    rapido: (StatusOs, String) -> String? = { _, _ -> null },
) {
    ProtegerTela()
    TelaComVoltar("OS nº %04d".format(os.numero), voltar) {
        aviso?.let {
            Text(it, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(bottom = 12.dp))
        }
        val p = os.proposta
        if (p != null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF0D9)),
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Edição pendente", fontWeight = FontWeight.Bold, color = Laranja)
                    Text(
                        "Enviada por ${os.propostaPorNome} em ${dataHora(os.propostaEm)}, " +
                            "assinada por ${p.tecnicoNome}.",
                        color = Color(0xFF3D2600),
                    )
                    Text("O que muda:", fontWeight = FontWeight.SemiBold, color = Color(0xFF3D2600))
                    mudancas(os, p).forEach { Text("• $it", color = Color(0xFF3D2600)) }
                    if (sessao.adm) {
                        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = confirmar) { Text("Confirmar edição") }
                            OutlinedButton(onClick = recusar) { Text("Recusar") }
                        }
                    } else {
                        Text(
                            "Aguardando o administrador confirmar. Abaixo, a OS como está valendo.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF3D2600),
                        )
                    }
                }
            }
        }
        CartaoAcoes(os, sessao, historico, editar, mudarStatus, finalizar, entregar, abrirHistorico, transferir, registrar, rapido)
        DetalheOs(os, cabecalho = false, verCpfCompleto = if (sessao.adm) ({ registrar("Viu o CPF completo da retirada") }) else null)
        financeiro()
        if (os.editadaPorNome.isNotBlank()) {
            Item(
                "Última edição",
                "${os.editadaPorNome} em ${dataHora(os.editadaEm)}" +
                    if (os.confirmadaPorNome.isNotBlank()) "\nConfirmada por ${os.confirmadaPorNome}" else "",
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

/**
 * Topo da OS: o andamento em 3 botões grandes (Em trabalho, Aguardando, Finalizar/Entregar)
 * e o resto na engrenagem — o técnico muda o status com um toque, sem menus.
 */
@Composable
private fun CartaoAcoes(
    os: OrdemServico,
    sessao: Sessao,
    historico: Int,
    editar: () -> Unit,
    mudarStatus: () -> Unit,
    finalizar: () -> Unit,
    entregar: () -> Unit,
    abrirHistorico: () -> Unit,
    transferir: () -> Unit,
    registrar: (String) -> Unit,
    rapido: (StatusOs, String) -> String?,
) {
    val pdf = rememberAcoesPdf(os, sessao, registrar)
    var menu by remember { mutableStateOf(false) }
    var escolhendo by remember { mutableStateOf<GrupoAndamento?>(null) }
    val prazo = LocalRegras.current.prazoAtraso
    val grupo = GrupoAndamento.entries.firstOrNull { os.status in it.status }

    Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        SeloStatus(os.status)
        Text(
            "  ${os.unidadeNome}" + if (os.status.aberta && Inteligencia.atrasada(os, prazo = prazo)) "  ·  atrasada" else "",
            style = MaterialTheme.typography.bodyMedium,
            color = if (os.status.aberta && Inteligencia.atrasada(os, prazo = prazo)) MaterialTheme.colorScheme.error
            else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        // Engrenagem: tudo o que não é do dia a dia
        Box {
            IconButton(onClick = { menu = true }, modifier = Modifier.size(52.dp)) {
                Icon(Icons.Filled.Settings, contentDescription = "Mais opções da OS", modifier = Modifier.size(30.dp))
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                val itens = buildList<Pair<String, () -> Unit>> {
                    if (os.status.aberta && os.status != StatusOs.Pronto) add("Mudar status (com detalhe)" to mudarStatus)
                    if (os.status.aberta) add("Transferir de unidade" to transferir)
                    if (os.serie.isNotBlank()) add("Histórico desta aeronave ($historico OS)" to abrirHistorico)
                    if (os.status.aberta) add((if (os.pendente) "Editar dados de entrada de novo" else "Editar dados de entrada") to editar)
                    add("Baixar PDF" to pdf.baixar)
                    add("Compartilhar PDF" to pdf.compartilhar)
                }
                itens.forEach { (t, f) -> DropdownMenuItem(text = { Text(t, style = MaterialTheme.typography.bodyLarge) }, onClick = { menu = false; f() }) }
            }
        }
    }

    if (!os.status.aberta) {
        Text(
            "Registro encerrado: só consulta.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 12.dp),
        )
        return
    }

    // Os 3 botões do andamento (o atual fica cheio)
    Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BotaoAndamento("Em trabalho", GrupoAndamento.Trabalhando, grupo == GrupoAndamento.Trabalhando, Modifier.weight(1f)) {
            escolhendo = GrupoAndamento.Trabalhando
        }
        BotaoAndamento("Aguardando", GrupoAndamento.Aguardando, grupo == GrupoAndamento.Aguardando, Modifier.weight(1f)) {
            escolhendo = GrupoAndamento.Aguardando
        }
        if (os.status == StatusOs.Pronto) {
            BotaoAndamento("Entregar", GrupoAndamento.Saida, true, Modifier.weight(1f), onClick = entregar)
        } else {
            BotaoAndamento("Finalizar", GrupoAndamento.Saida, false, Modifier.weight(1f), habilitado = os.autorizada, onClick = finalizar)
        }
    }
    if (!os.autorizada) {
        Text(
            "Aguardando o cliente aprovar o orçamento para começar a manutenção.",
            color = Color(0xFF6B4E00),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(bottom = 6.dp),
        )
    }
    Spacer(Modifier.height(6.dp))

    escolhendo?.let { g ->
        DialogoRapido(g, os, fechar = { escolhendo = null }) { st, obs -> rapido(st, obs).also { if (it == null) escolhendo = null } }
    }
}

/** Botão grande e colorido do andamento (fácil de tocar com luva/mão suja). */
@Composable
private fun BotaoAndamento(
    texto: String,
    g: GrupoAndamento,
    atual: Boolean,
    modifier: Modifier,
    habilitado: Boolean = true,
    onClick: () -> Unit,
) {
    val fundo = when {
        !habilitado -> MaterialTheme.colorScheme.surfaceVariant
        atual -> g.cor
        else -> g.fundo
    }
    val cor = when {
        !habilitado -> MaterialTheme.colorScheme.onSurfaceVariant
        atual -> Color.White
        else -> g.cor
    }
    Box(
        modifier
            .height(64.dp)
            .background(fundo, RoundedCornerShape(14.dp))
            .border(2.dp, if (habilitado) g.cor else Color.Transparent, RoundedCornerShape(14.dp))
            .clickable(enabled = habilitado, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = texto + if (atual) " (atual)" else "" },
        contentAlignment = Alignment.Center,
    ) {
        Text(texto, color = cor, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
    }
}

/** Um toque escolhe o motivo; a observação é opcional. */
@Composable
private fun DialogoRapido(g: GrupoAndamento, os: OrdemServico, fechar: () -> Unit, salvar: (StatusOs, String) -> String?) {
    var obs by remember { mutableStateOf("") }
    var erro by remember { mutableStateOf<String?>(null) }
    val opcoes: List<Triple<String, StatusOs, String>> = if (g == GrupoAndamento.Trabalhando) {
        listOfNotNull(
            Triple("Diagnóstico", StatusOs.EmDiagnostico, "Em diagnóstico"),
            if (os.autorizada) Triple("Manutenção", StatusOs.EmManutencao, "Em manutenção") else null,
        )
    } else {
        if (os.autorizada) listOf(
            Triple("Peça", StatusOs.AguardandoPeca, "Aguardando peça"),
            Triple("Cliente", StatusOs.Aguardando, "Aguardando o cliente"),
            Triple("Outro", StatusOs.Aguardando, "Aguardando"),
        ) else listOf(Triple("Aprovação do orçamento", StatusOs.AguardandoAutorizacao, "Aguardando aprovação do orçamento"))
    }
    AlertDialog(
        onDismissRequest = fechar,
        title = { Text(g.titulo, color = g.cor, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = obs,
                    onValueChange = { obs = it },
                    label = { Text("Observação (opcional)") },
                    modifier = Modifier.fillMaxWidth(),
                )
                opcoes.forEach { (rotulo, st, padrao) ->
                    Button(
                        onClick = { erro = salvar(st, if (obs.isBlank()) padrao else "$padrao: ${obs.trim()}") },
                        colors = ButtonDefaults.buttonColors(containerColor = g.cor, contentColor = Color.White),
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                    ) { Text(rotulo, style = MaterialTheme.typography.titleMedium) }
                }
                erro?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = fechar) { Text("Cancelar") } },
    )
}

/** Lista legível do que a edição pendente altera. */
internal fun mudancas(a: OrdemServico, b: OrdemServico): List<String> {
    fun pecas(o: OrdemServico) =
        if (o.pecas.isEmpty()) "nenhuma" else o.pecas.joinToString(", ") { "${it.quantidade}× ${it.nome}" }
    val l = mutableListOf<String>()
    if (a.data != b.data) l += "Data: ${formatarData(a.data)} → ${formatarData(b.data)}"
    if (a.aeronave != b.aeronave) l += "Aeronave: ${a.aeronave} → ${b.aeronave}"
    if (a.cliente != b.cliente) l += "Cliente: ${a.cliente} → ${b.cliente}"
    if (a.tipo != b.tipo) l += "Manutenção: ${a.tipo.rotulo} → ${b.tipo.rotulo}"
    if (a.problema != b.problema) l += "Problema: ${a.problema.ifBlank { "—" }} → ${b.problema.ifBlank { "—" }}"
    if (pecas(a) != pecas(b)) l += "Peças: ${pecas(a)} → ${pecas(b)}"
    if (a.tecnicoNome != b.tecnicoNome) l += "Mecânico: ${a.tecnicoNome} → ${b.tecnicoNome}"
    if (l.isEmpty()) l += "Nenhum campo alterado (apenas nova assinatura)"
    return l
}

/** Transferir o drone para outra unidade (motivo obrigatório). */
@Composable
internal fun DialogoTransferir(
    unidades: List<Unidade>,
    atual: String,
    cancelar: () -> Unit,
    salvar: (String, String) -> Unit,
) {
    var destino by remember { mutableStateOf(unidades.firstOrNull { it.id != atual }?.id ?: "") }
    var obs by remember { mutableStateOf("") }
    var erro by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = cancelar,
        title = { Text("Transferir de unidade") },
        text = {
            Column {
                unidades.filter { it.id != atual }.forEach { u ->
                    Row(
                        Modifier.fillMaxWidth().clickable { destino = u.id }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.material3.RadioButton(selected = destino == u.id, onClick = { destino = u.id })
                        Text(u.nome)
                    }
                }
                OutlinedTextField(
                    value = obs,
                    onValueChange = { obs = it },
                    label = { Text("Motivo da transferência") },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
                erro?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                erro = try { salvar(destino, obs); null } catch (e: ErroServidor) { e.message }
            }) { Text("Transferir") }
        },
        dismissButton = { TextButton(onClick = cancelar) { Text("Cancelar") } },
    )
}
