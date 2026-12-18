package com.syncrodrone.app

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp

/** Cadastro dos técnicos e das senhas que assinam as ordens de serviço. */
@Composable
fun TelaTecnicos(repo: Repositorio, voltar: () -> Unit) {
    var lista by remember { mutableStateOf(repo.tecnicos()) }
    var nome by rememberSaveable { mutableStateOf("") }
    var senha by rememberSaveable { mutableStateOf("") }
    var confirmar by rememberSaveable { mutableStateOf("") }
    var erro by rememberSaveable { mutableStateOf<String?>(null) }
    var aviso by rememberSaveable { mutableStateOf<String?>(null) }
    var removendo by remember { mutableStateOf<Tecnico?>(null) }

    TelaComVoltar("Técnicos", voltar) {
        Text(
            "Cada técnico tem uma senha própria. Ela funciona como assinatura: " +
                "só com ela a ordem de serviço é salva no nome dele.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(12.dp))

        if (lista.isEmpty()) {
            Text("Nenhum técnico cadastrado ainda.", style = MaterialTheme.typography.bodyLarge)
        }
        lista.forEach { t ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t.nome, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                IconButton(onClick = { removendo = t }) {
                    Icon(Icons.Filled.Delete, contentDescription = "Remover ${t.nome}")
                }
            }
            HorizontalDivider()
        }

        Spacer(Modifier.height(24.dp))
        Text("Cadastrar técnico", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = nome,
            onValueChange = { nome = it },
            label = { Text("Nome do técnico") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = senha,
            onValueChange = { senha = it },
            label = { Text("Senha de assinatura") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )
        OutlinedTextField(
            value = confirmar,
            onValueChange = { confirmar = it },
            label = { Text("Repetir senha") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )
        erro?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp)) }
        aviso?.let { Text(it, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp)) }
        Button(
            onClick = {
                val n = nome.trim()
                erro = when {
                    n.isEmpty() -> "Digite o nome do técnico."
                    lista.any { it.nome.equals(n, ignoreCase = true) } -> "Já existe um técnico com esse nome."
                    senha.length < 4 -> "A senha precisa ter pelo menos 4 dígitos."
                    senha != confirmar -> "As senhas não são iguais."
                    else -> null
                }
                aviso = null
                if (erro == null) {
                    repo.adicionarTecnico(n, senha)
                    lista = repo.tecnicos()
                    aviso = "Técnico $n cadastrado."
                    nome = ""; senha = ""; confirmar = ""
                }
            },
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp).height(50.dp),
        ) { Text("Cadastrar") }
    }

    removendo?.let { t ->
        AlertDialog(
            onDismissRequest = { removendo = null },
            title = { Text("Remover técnico?") },
            text = { Text("${t.nome} não vai mais poder assinar ordens de serviço. As já assinadas continuam salvas.") },
            confirmButton = {
                TextButton(onClick = {
                    repo.removerTecnico(t.id)
                    lista = repo.tecnicos()
                    removendo = null
                }) { Text("Remover") }
            },
            dismissButton = { TextButton(onClick = { removendo = null }) { Text("Cancelar") } },
        )
    }
}
