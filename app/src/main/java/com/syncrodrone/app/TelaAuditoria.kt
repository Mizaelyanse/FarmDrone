package com.syncrodrone.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Locale

private const val MOSTRAR_ATE = 300

/** Auditoria do ADM: tudo o que foi feito no app, quem fez e quando. Só leitura. */
@Composable
fun TelaAuditoria(servidor: Servidor, sessao: Sessao, voltar: () -> Unit, abrirOs: (Int) -> Unit) {
    val todos = remember { servidor.auditoria(sessao) }
    var busca by rememberSaveable { mutableStateOf("") }
    val achados = remember(busca) { filtrarAuditoria(todos, busca) }
    val dh = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("pt", "BR")) }
    ProtegerTela()
    TelaComVoltar("Auditoria", voltar) {
        Text(
            "Tudo o que é feito no app fica registrado aqui, com data, hora e quem fez. Nada pode ser alterado ou apagado.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
            value = busca,
            onValueChange = { busca = it },
            label = { Text("Buscar (pessoa, ação, nº da OS, data)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        )
        // A data também entra na busca (ex.: "18/12")
        val lista = if (busca.contains('/')) {
            val partes = busca.split(Regex("\\s+")).partition { it.contains('/') }
            filtrarAuditoria(todos, partes.second.joinToString(" ")).filter { r -> partes.first.all { dh.format(r.em).contains(it) } }
        } else achados
        Text(
            if (lista.isEmpty()) "Nada encontrado." else "${lista.size} registro(s)" + if (lista.size > MOSTRAR_ATE) " · mostrando os $MOSTRAR_ATE mais recentes" else "",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        lista.take(MOSTRAR_ATE).forEach { r ->
            Column(
                Modifier.fillMaxWidth()
                    .then(if (r.os > 0) Modifier.clickable { abrirOs(r.os) } else Modifier)
                    .padding(vertical = 10.dp),
            ) {
                Text(
                    "${dh.format(r.em)} · ${r.porNome}" + if (r.papel.isNotBlank()) " (${r.papel})" else "",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    (if (r.os > 0) "OS nº %04d · ".format(r.os) else "") + r.acao,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            HorizontalDivider()
        }
    }
}
