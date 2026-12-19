package com.syncrodrone.app

import androidx.compose.foundation.clickable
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
) {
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
        DetalheOs(os)
        financeiro()
        if (os.editadaPorNome.isNotBlank()) {
            Item(
                "Última edição",
                "${os.editadaPorNome} em ${dataHora(os.editadaEm)}" +
                    if (os.confirmadaPorNome.isNotBlank()) "\nConfirmada por ${os.confirmadaPorNome}" else "",
            )
        }
        if (os.status.aberta) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Andamento", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        SeloStatus(os.status)
                    }
                    Text("Unidade: ${os.unidadeNome}", style = MaterialTheme.typography.bodyMedium)
                    val prazo = LocalRegras.current.prazoAtraso
                    if (Inteligencia.atrasada(os, prazo = prazo)) {
                        Text(
                            "Atrasada: ${Inteligencia.diasNaOficina(os)} dias úteis na oficina " +
                                "(limite $prazo). Causa provável: ${Inteligencia.causaAtraso(os)}.",
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    OutlinedButton(onClick = transferir, modifier = Modifier.fillMaxWidth()) { Text("Transferir de unidade") }
                    if (os.status != StatusOs.Pronto) {
                        OutlinedButton(onClick = mudarStatus, modifier = Modifier.fillMaxWidth()) { Text("Mudar status") }
                        if (os.autorizada) {
                            Button(onClick = finalizar, modifier = Modifier.fillMaxWidth()) { Text("Finalizar serviço") }
                        } else {
                            Text(
                                "Na fila: a manutenção começa depois que o cliente aprovar o orçamento.",
                                color = Color(0xFF6B4E00),
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    } else {
                        Button(onClick = entregar, modifier = Modifier.fillMaxWidth()) {
                            Text("Entregar ao cliente (assinatura)")
                        }
                    }
                }
            }
        }
        if (os.serie.isNotBlank()) {
            OutlinedButton(onClick = abrirHistorico, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                Text("Histórico desta aeronave ($historico OS)")
            }
        }
        Spacer(Modifier.height(12.dp))
        BotoesPdf(os, sessao)
        Spacer(Modifier.height(12.dp))
        OutlinedButton(onClick = editar, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Text(if (os.pendente) "Editar dados de entrada de novo" else "Editar dados de entrada")
        }
        Spacer(Modifier.height(24.dp))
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
