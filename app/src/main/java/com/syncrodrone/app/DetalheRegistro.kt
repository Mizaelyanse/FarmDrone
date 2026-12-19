package com.syncrodrone.app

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
        CartaoAcoes(os, sessao, historico, editar, mudarStatus, finalizar, entregar, abrirHistorico, transferir, registrar)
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
 * Topo da OS: status, unidade e atraso numa linha, UMA ação principal (finalizar / entregar)
 * e o resto em "Mais ações" — para a tela não ficar poluída de botões.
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
) {
    val pdf = rememberAcoesPdf(os, sessao, registrar)
    var menu by remember { mutableStateOf(false) }
    val prazo = LocalRegras.current.prazoAtraso
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SeloStatus(os.status)
                Text(
                    "  ${os.unidadeNome}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
            }
            if (os.status.aberta && Inteligencia.atrasada(os, prazo = prazo)) {
                Text(
                    "Atrasada: ${Inteligencia.diasNaOficina(os)} dias úteis (limite $prazo) · ${Inteligencia.causaAtraso(os)}",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            if (!os.status.aberta) {
                Text(
                    "Registro encerrado: só consulta, não pode mais ser alterado.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (os.status.aberta && os.status != StatusOs.Pronto && !os.autorizada) {
                Text(
                    "Na fila: a manutenção começa depois que o cliente aprovar o orçamento.",
                    color = Color(0xFF6B4E00),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                when {
                    os.status == StatusOs.Pronto ->
                        Button(onClick = entregar, modifier = Modifier.weight(1f)) { Text("Entregar ao cliente") }
                    os.status.aberta && os.autorizada ->
                        Button(onClick = finalizar, modifier = Modifier.weight(1f)) { Text("Finalizar serviço") }
                    os.status.aberta ->
                        Button(onClick = mudarStatus, modifier = Modifier.weight(1f)) { Text("Mudar status") }
                    else ->
                        Button(onClick = pdf.baixar, modifier = Modifier.weight(1f)) { Text("Baixar PDF") }
                }
                Box {
                    OutlinedButton(onClick = { menu = true }) { Text("Mais ações ▾") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        val itens = buildList<Pair<String, () -> Unit>> {
                            if (os.status.aberta && os.status != StatusOs.Pronto && os.autorizada) add("Mudar status" to mudarStatus)
                            if (os.status.aberta) add("Transferir de unidade" to transferir)
                            if (os.serie.isNotBlank()) add("Histórico desta aeronave ($historico OS)" to abrirHistorico)
                            if (os.status.aberta) add((if (os.pendente) "Editar dados de entrada de novo" else "Editar dados de entrada") to editar)
                            if (os.status.aberta) add("Baixar PDF" to pdf.baixar)
                            add("Compartilhar PDF" to pdf.compartilhar)
                        }
                        itens.forEach { (t, f) -> DropdownMenuItem(text = { Text(t) }, onClick = { menu = false; f() }) }
                    }
                }
            }
        }
    }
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
