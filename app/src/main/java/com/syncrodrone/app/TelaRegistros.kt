package com.syncrodrone.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.activity.compose.BackHandler

/** Lista das OS da empresa. Técnico vê; administrador também pode excluir. */
@Composable
fun TelaRegistros(servidor: Servidor, sessao: Sessao, voltar: () -> Unit) {
    var ordens by remember { mutableStateOf(servidor.ordens(sessao)) }
    var aberta by rememberSaveable { mutableStateOf<Int?>(null) }
    var busca by rememberSaveable { mutableStateOf("") }
    var excluindo by remember { mutableStateOf(false) }

    val os = ordens.firstOrNull { it.numero == aberta }
    if (os != null) {
        BackHandler { aberta = null }
        TelaComVoltar("OS nº %04d".format(os.numero), { aberta = null }) {
            DetalheOs(os)
            if (sessao.adm) {
                Spacer(Modifier.height(20.dp))
                OutlinedButton(onClick = { excluindo = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Excluir OS", color = MaterialTheme.colorScheme.error)
                }
            }
        }
        if (excluindo) {
            AlertDialog(
                onDismissRequest = { excluindo = false },
                title = { Text("Excluir OS nº %04d?".format(os.numero)) },
                text = { Text("Essa ação não pode ser desfeita.") },
                confirmButton = {
                    TextButton(onClick = {
                        servidor.excluirOrdem(sessao, os.numero)
                        ordens = servidor.ordens(sessao)
                        excluindo = false
                        aberta = null
                    }) { Text("Excluir") }
                },
                dismissButton = { TextButton(onClick = { excluindo = false }) { Text("Cancelar") } },
            )
        }
        return
    }

    TelaComVoltar("Registros", voltar) {
        OutlinedTextField(
            value = busca,
            onValueChange = { busca = it },
            label = { Text("Buscar (cliente, aeronave, técnico ou nº)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        val b = normalizar(busca)
        val lista = ordens.filter {
            b.isEmpty() || listOf(it.cliente, it.aeronave, it.tecnicoNome, "%04d".format(it.numero))
                .any { campo -> normalizar(campo).contains(b) }
        }
        if (ordens.isEmpty()) Text("Nenhuma ordem de serviço registrada ainda.")
        else if (lista.isEmpty()) Text("Nada encontrado.")
        lista.forEach { o ->
            Card(onClick = { aberta = o.numero }, modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                Column(Modifier.padding(14.dp)) {
                    Text(
                        "OS nº %04d · %s".format(o.numero, formatarData(o.data)),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text("${o.cliente} — ${o.aeronave}")
                    Text(
                        "${o.tipo.rotulo} · ${o.tecnicoNome}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (o.tipo == TipoManutencao.Corretiva) Color(0xFFB3261E)
                        else MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}
