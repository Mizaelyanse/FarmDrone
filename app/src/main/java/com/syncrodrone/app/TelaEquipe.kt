package com.syncrodrone.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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

/** Equipe e unidades da empresa. Só o administrador abre esta tela. */
@Composable
fun TelaEquipe(servidor: Servidor, sessao: Sessao, voltar: () -> Unit) {
    var lista by remember { mutableStateOf(servidor.usuarios(sessao.empresa)) }
    var unidades by remember { mutableStateOf(servidor.unidades(sessao.empresa)) }
    var editando by remember { mutableStateOf<Usuario?>(null) }
    var renomeando by remember { mutableStateOf<Unidade?>(null) }
    var nome by rememberSaveable { mutableStateOf("") }
    var login by rememberSaveable { mutableStateOf("") }
    var senha by rememberSaveable { mutableStateOf("") }
    var unidadeId by rememberSaveable { mutableStateOf(unidades.firstOrNull()?.id ?: "") }
    var novaUnidade by rememberSaveable { mutableStateOf("") }
    var erro by rememberSaveable { mutableStateOf<String?>(null) }
    var aviso by rememberSaveable { mutableStateOf<String?>(null) }
    var erroUnidade by rememberSaveable { mutableStateOf<String?>(null) }

    fun recarregar() {
        lista = servidor.usuarios(sessao.empresa)
        unidades = servidor.unidades(sessao.empresa)
    }

    TelaComVoltar("Técnicos e unidades", voltar) {
        // ---------- Unidades ----------
        Titulo("Unidades")
        Text(
            "Oficinas da empresa, com o nome que quiser (cidade, \"Oficina 1\"...). " +
                "Cada técnico trabalha numa unidade e a OS nasce nela.",
            style = MaterialTheme.typography.bodyMedium,
        )
        unidades.forEach { u ->
            Row(
                Modifier.fillMaxWidth().clickable { renomeando = u }.padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(u.nome, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                    Text(
                        "${lista.count { it.unidadeId == u.id && it.ativo }} técnico(s)",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Text("Renomear", color = MaterialTheme.colorScheme.primary)
            }
            HorizontalDivider()
        }
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = novaUnidade,
                onValueChange = { novaUnidade = it },
                label = { Text("Nova unidade") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = {
                erroUnidade = try {
                    val u = servidor.criarUnidade(sessao, novaUnidade)
                    novaUnidade = ""
                    recarregar()
                    if (unidadeId.isEmpty()) unidadeId = u.id
                    null
                } catch (e: ErroServidor) {
                    e.message
                }
            }) { Text("Criar") }
        }
        erroUnidade?.let { Text(it, color = MaterialTheme.colorScheme.error) }

        // ---------- Pessoas ----------
        Titulo("Equipe")
        Text(
            "Cada pessoa entra com o próprio usuário e senha. A mesma senha é a assinatura " +
                "dela nas OS. Por auditoria ninguém é excluído: quem sair é bloqueado.",
            style = MaterialTheme.typography.bodyMedium,
        )
        lista.forEach { u ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(enabled = u.papel == Papel.TECNICO && !u.excluido) { editando = u }
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(u.nome, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                    val onde = if (u.papel == Papel.ADM) "todas as unidades"
                    else unidades.firstOrNull { it.id == u.unidadeId }?.nome ?: "sem unidade"
                    Text(
                        (if (u.excluido) "Conta excluída a pedido · " else "") +
                        "usuário: ${u.login} · ${u.papel.rotulo} · $onde" + (if (u.ativo || u.excluido) "" else " · BLOQUEADO") +
                            if (u.travado) " · TRAVADO (senha)" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (u.ativo && !u.travado) MaterialTheme.colorScheme.onSurfaceVariant
                        else MaterialTheme.colorScheme.error,
                    )
                }
                if (u.papel == Papel.TECNICO && u.travado) {
                    TextButton(onClick = {
                        aviso = try { servidor.destravar(sessao, u.id); recarregar(); "${u.nome} destravado." } catch (e: ErroServidor) { e.message }
                    }) { Text("Destravar") }
                } else if (u.papel == Papel.TECNICO) Text("Alterar", color = MaterialTheme.colorScheme.primary)
            }
            HorizontalDivider()
        }

        Spacer(Modifier.height(24.dp))
        Text("Cadastrar técnico", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        CamposUsuario(
            nome, { nome = it }, login, { login = it }, senha, { senha = it },
            rotuloSenha = "Senha",
        )
        EscolherUnidade(unidades, unidadeId, { unidadeId = it }) { n ->
            val u = servidor.criarUnidade(sessao, n)
            recarregar()
            u.id
        }
        erro?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp)) }
        aviso?.let { Text(it, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp)) }
        Button(
            onClick = {
                aviso = null
                erro = try {
                    servidor.criarTecnico(sessao, nome, login, senha, unidadeId)
                    recarregar()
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
            unidades = unidades,
            salvar = { n, l, se, at, un -> servidor.editarTecnico(sessao, u.id, n, l, se, at, un) },
            fechar = {
                editando = null
                recarregar()
            },
        )
    }
    renomeando?.let { u ->
        var n by remember { mutableStateOf(u.nome) }
        var e by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { renomeando = null },
            title = { Text("Renomear unidade") },
            text = {
                Column {
                    OutlinedTextField(value = n, onValueChange = { n = it }, label = { Text("Nome da unidade") }, singleLine = true)
                    e?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    e = try {
                        servidor.renomearUnidade(sessao, u.id, n); renomeando = null; recarregar(); null
                    } catch (x: ErroServidor) {
                        x.message
                    }
                }) { Text("Salvar") }
            },
            dismissButton = { TextButton(onClick = { renomeando = null }) { Text("Cancelar") } },
        )
    }
}

/** Escolha da unidade, com opção de criar uma nova na hora. */
@Composable
fun EscolherUnidade(
    unidades: List<Unidade>,
    selecionada: String,
    escolher: (String) -> Unit,
    criar: ((String) -> String)? = null,
) {
    var aberto by remember { mutableStateOf(false) }
    var criando by remember { mutableStateOf(false) }
    Box(Modifier.padding(top = 8.dp)) {
        OutlinedButton(onClick = { aberto = true }, modifier = Modifier.fillMaxWidth()) {
            Text("Unidade: " + (unidades.firstOrNull { it.id == selecionada }?.nome ?: "escolha") + "  ▾")
        }
        DropdownMenu(expanded = aberto, onDismissRequest = { aberto = false }) {
            unidades.forEach { u ->
                DropdownMenuItem(text = { Text(u.nome) }, onClick = { escolher(u.id); aberto = false })
            }
            if (criar != null) {
                DropdownMenuItem(text = { Text("+ Nova unidade") }, onClick = { aberto = false; criando = true })
            }
        }
    }
    if (criando && criar != null) {
        var n by remember { mutableStateOf("") }
        var e by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { criando = false },
            title = { Text("Nova unidade") },
            text = {
                Column {
                    OutlinedTextField(value = n, onValueChange = { n = it }, label = { Text("Nome da unidade") }, singleLine = true)
                    e?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    e = try {
                        escolher(criar(n)); criando = false; null
                    } catch (x: ErroServidor) {
                        x.message
                    }
                }) { Text("Criar") }
            },
            dismissButton = { TextButton(onClick = { criando = false }) { Text("Cancelar") } },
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
    unidades: List<Unidade>,
    salvar: (String, String, String, Boolean, String) -> Unit,
    fechar: () -> Unit,
) {
    var nome by remember { mutableStateOf(u.nome) }
    var login by remember { mutableStateOf(u.login) }
    var senha by remember { mutableStateOf("") }
    var ativo by remember { mutableStateOf(u.ativo) }
    var unidadeId by remember { mutableStateOf(u.unidadeId) }
    var erro by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = fechar,
        title = { Text("Alterar técnico") },
        text = {
            Column {
                CamposUsuario(
                    nome, { nome = it }, login, { login = it }, senha, { senha = it },
                    rotuloSenha = "Nova senha (deixe vazio para manter)",
                )
                EscolherUnidade(unidades, unidadeId, { unidadeId = it })
                Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Acesso liberado", Modifier.weight(1f))
                    Switch(checked = ativo, onCheckedChange = { ativo = it })
                }
                Text(
                    "Bloqueado não entra nem assina. As OS dele continuam salvas.",
                    style = MaterialTheme.typography.bodySmall,
                )
                erro?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                erro = try {
                    salvar(nome, login, senha, ativo, unidadeId); fechar(); null
                } catch (e: ErroServidor) {
                    e.message
                }
            }) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = fechar) { Text("Cancelar") } },
    )
}
