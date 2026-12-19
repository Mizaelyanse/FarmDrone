package com.syncrodrone.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** Política de privacidade (o mesmo texto do PRIVACIDADE.md do repositório). */
@Composable
fun TelaPrivacidade(fechar: () -> Unit) {
    val ctx = LocalContext.current
    val texto = remember { ctx.resources.openRawResource(R.raw.privacidade).bufferedReader().use { it.readText() } }
    Dialog(onDismissRequest = fechar, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            TelaComVoltar("Política de privacidade", fechar) {
                texto.lines().forEach { l ->
                    val limpa = l.replace("**", "")
                    when {
                        l.startsWith("# ") -> Text(limpa.removePrefix("# "), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        l.startsWith("## ") -> Text(
                            limpa.removePrefix("## "), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 14.dp, bottom = 4.dp),
                        )
                        l.startsWith("- ") -> Text("•  " + limpa.removePrefix("- "), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(start = 8.dp, bottom = 2.dp))
                        l.isBlank() -> Spacer(Modifier.height(4.dp))
                        else -> Text(limpa, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

/** Formulário de pedido de exclusão da própria conta (a SYNCRONAG conclui em até 15 dias). */
@Composable
fun DialogoExclusaoConta(enviar: (contato: String, motivo: String) -> String?, fechar: (enviado: Boolean) -> Unit) {
    var contato by remember { mutableStateOf("") }
    var motivo by remember { mutableStateOf("") }
    var erro by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = { fechar(false) },
        title = { Text("Solicitar exclusão da minha conta") },
        text = {
            Column {
                Text(
                    "O pedido vai para a SYNCRONAG, que confirma com você e conclui em até 15 dias. " +
                        "São apagados seu login, senha e contato. As ordens de serviço que você já assinou " +
                        "continuam guardadas, por auditoria (veja a política de privacidade).",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    contato, { contato = it; erro = null }, label = { Text("E-mail ou telefone para retorno") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
                OutlinedTextField(motivo, { motivo = it }, label = { Text("Motivo (opcional)") }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                erro?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = { erro = enviar(contato, motivo); if (erro == null) fechar(true) }) { Text("Enviar pedido") }
        },
        dismissButton = { TextButton(onClick = { fechar(false) }) { Text("Cancelar") } },
    )
}
