package com.syncrodrone.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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

/** Equipe da empresa. Só o administrador abre esta tela. */
@Composable
fun TelaEquipe(servidor: Servidor, sessao: Sessao, voltar: () -> Unit) {
    var lista by remember { mutableStateOf(servidor.usuarios(sessao.empresa)) }
    var editando by remember { mutableStateOf<Usuario?>(null) }
    var nome by rememberSaveable { mutableStateOf("") }
    var login by rememberSaveable { mutableStateOf("") }
    var senha by rememberSaveable { mutableStateOf("") }
    var erro by rememberSaveable { mutableStateOf<String?>(null) }
    var aviso by rememberSaveable { mutableStateOf<String?>(null) }

    TelaComVoltar("Técnicos", voltar) {
        Text(
            "Cada pessoa entra com o próprio usuário e senha. A mesma senha é a " +
                "assinatura dela nas ordens de serviço. Toque em um técnico para alterar.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(8.dp))
        lista.forEach { u ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(enabled = u.papel == Papel.TECNICO) { editando = u }
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(u.nome, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                    Text(
                        "usuário: ${u.login} · ${u.papel.rotulo}" + if (u.ativo) "" else " · BLOQUEADO",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (u.ativo) MaterialTheme.colorScheme.onSurfaceVariant
                        else MaterialTheme.colorScheme.error,
                    )
                }
                if (u.papel == Papel.TECNICO) Text("Alterar", color = MaterialTheme.colorScheme.primary)
            }
            HorizontalDivider()
        }

        Spacer(Modifier.height(24.dp))
        Text("Cadastrar técnico", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        CamposUsuario(
            nome, { nome = it }, login, { login = it }, senha, { senha = it },
            rotuloSenha = "Senha",
        )
        erro?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp)) }
        aviso?.let { Text(it, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp)) }
        Button(
            onClick = {
                aviso = null
                erro = try {
                    servidor.criarTecnico(sessao, nome, login, senha)
                    lista = servidor.usuarios(sessao.empresa)
                    aviso = "${nome.trim()} cadastrado. Usuário: ${normalizar(login)}"
                    nome = ""; login = ""; senha = ""
                    null
                } catch (e: ErroServidor) {
                    e.message
                }
            },
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp).height(50.dp),
        ) { Text("Cadastrar") }
        Spacer(Modifier.height(24.dp))
    }

    editando?.let { u ->
        EditarTecnico(
            u = u,
            salvar = { n, l, se, at -> servidor.editarTecnico(sessao, u.id, n, l, se, at) },
            excluir = { servidor.excluirTecnico(sessao, u.id) },
            fechar = {
                editando = null
                lista = servidor.usuarios(sessao.empresa)
            },
        )
    }
}

@Composable
private fun CamposUsuario(
    nome: String, mudaNome: (String) -> Unit,
    login: String, mudaLogin: (String) -> Unit,
    senha: String, mudaSenha: (String) -> Unit,
    rotuloSenha: String,
) {
    OutlinedTextField(
        value = nome, onValueChange = mudaNome,
        label = { Text("Nome completo") }, singleLine = true,
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
    )
    OutlinedTextField(
        value = login, onValueChange = mudaLogin,
        label = { Text("Usuário de login") }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
    )
    OutlinedTextField(
        value = senha, onValueChange = mudaSenha,
        label = { Text(rotuloSenha) }, singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
    )
}

@Composable
private fun EditarTecnico(
    u: Usuario,
    salvar: (String, String, String, Boolean) -> Unit,
    excluir: () -> Unit,
    fechar: () -> Unit,
) {
    var nome by remember { mutableStateOf(u.nome) }
    var login by remember { mutableStateOf(u.login) }
    var senha by remember { mutableStateOf("") }
    var ativo by remember { mutableStateOf(u.ativo) }
    var erro by remember { mutableStateOf<String?>(null) }
    var confirmarExclusao by remember { mutableStateOf(false) }

    if (confirmarExclusao) {
        AlertDialog(
            onDismissRequest = { confirmarExclusao = false },
            title = { Text("Excluir ${u.nome}?") },
            text = { Text("Ele não vai mais entrar nem assinar. As OS já assinadas continuam com o nome dele.") },
            confirmButton = { TextButton(onClick = { excluir(); fechar() }) { Text("Excluir") } },
            dismissButton = { TextButton(onClick = { confirmarExclusao = false }) { Text("Cancelar") } },
        )
        return
    }

    AlertDialog(
        onDismissRequest = fechar,
        title = { Text("Alterar técnico") },
        text = {
            Column {
                CamposUsuario(
                    nome, { nome = it }, login, { login = it }, senha, { senha = it },
                    rotuloSenha = "Nova senha (deixe vazio para manter)",
                )
                Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Acesso liberado", Modifier.weight(1f))
                    Switch(checked = ativo, onCheckedChange = { ativo = it })
                }
                erro?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = { confirmarExclusao = true }) {
                    Text("Excluir técnico", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                erro = try {
                    salvar(nome, login, senha, ativo); fechar(); null
                } catch (e: ErroServidor) {
                    e.message
                }
            }) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = fechar) { Text("Cancelar") } },
    )
}
