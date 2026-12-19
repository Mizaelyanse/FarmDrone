package com.syncrodrone.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

/** ADM ajusta as regras da oficina: prazos, categorias de problema (e o que verificar) e checklist da preventiva. */
@Composable
fun TelaRegras(servidor: Servidor, sessao: Sessao, voltar: () -> Unit, salvou: () -> Unit) {
    val atual = remember { servidor.regras(sessao.empresa) }
    var prazo by remember { mutableStateOf(atual.prazoAtraso.toString()) }
    var retorno by remember { mutableStateOf(atual.retornoDias.toString()) }
    // Categoria: nome + "o que verificar" separado por vírgula
    val categorias = remember { mutableStateListOf<Pair<String, String>>().apply { addAll(atual.categorias.map { it.key to it.value.joinToString(", ") }) } }
    val checklist = remember { mutableStateListOf<String>().apply { addAll(atual.checklist) } }
    var erro by remember { mutableStateOf<String?>(null) }
    var aviso by remember { mutableStateOf<String?>(null) }

    fun carregar(r: RegrasOficina) {
        prazo = r.prazoAtraso.toString(); retorno = r.retornoDias.toString()
        categorias.clear(); categorias.addAll(r.categorias.map { it.key to it.value.joinToString(", ") })
        checklist.clear(); checklist.addAll(r.checklist)
    }

    TelaComVoltar("Regras da oficina", voltar) {
        Text(
            "Ajuste do jeito que a sua oficina trabalha. Vale para toda a empresa e para os alertas e gráficos.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Titulo("Prazos")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                prazo, { prazo = it.filter(Char::isDigit).take(2) }, label = { Text("Atraso acima de (dias úteis)") },
                singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                retorno, { retorno = it.filter(Char::isDigit).take(3) }, label = { Text("Retorno até (dias)") },
                singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f),
            )
        }
        Text(
            "Atraso: OS aberta há mais dias úteis que isso. Retorno: aeronave que volta até esses dias depois de sair.",
            style = MaterialTheme.typography.bodySmall,
        )

        Titulo("Categorias de problema")
        Text("Para cada categoria, o que o técnico deve verificar quando o problema se repete (separe por vírgula).", style = MaterialTheme.typography.bodySmall)
        categorias.forEachIndexed { i, (nome, verificar) ->
            Column(Modifier.padding(vertical = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(nome, { categorias[i] = it to verificar }, label = { Text("Categoria") }, singleLine = true, modifier = Modifier.weight(1f))
                    IconButton(onClick = { categorias.removeAt(i) }) { Icon(Icons.Filled.Delete, contentDescription = "Remover categoria $nome") }
                }
                OutlinedTextField(verificar, { categorias[i] = nome to it }, label = { Text("O que verificar") }, modifier = Modifier.fillMaxWidth())
            }
            HorizontalDivider()
        }
        OutlinedButton(onClick = { categorias.add("" to "") }, modifier = Modifier.padding(top = 6.dp)) { Text("Adicionar categoria") }

        Titulo("Checklist da preventiva")
        checklist.forEachIndexed { i, item ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(item, { checklist[i] = it }, label = { Text("Item ${i + 1}") }, singleLine = true, modifier = Modifier.weight(1f))
                IconButton(onClick = { checklist.removeAt(i) }) { Icon(Icons.Filled.Delete, contentDescription = "Remover item ${i + 1}") }
            }
        }
        OutlinedButton(onClick = { checklist.add("") }, modifier = Modifier.padding(top = 6.dp)) { Text("Adicionar item") }

        erro?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp)) }
        aviso?.let { Text(it, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp)) }
        Button(
            onClick = {
                aviso = null
                erro = try {
                    servidor.salvarRegras(
                        sessao,
                        RegrasOficina(
                            prazoAtraso = prazo.toIntOrNull() ?: 0,
                            retornoDias = retorno.toIntOrNull() ?: 0,
                            categorias = linkedMapOf<String, List<String>>().apply {
                                categorias.filter { it.first.isNotBlank() }.forEach { (n, v) ->
                                    put(n.trim(), v.split(",").map { it.trim() }.filter { it.isNotBlank() })
                                }
                            },
                            checklist = checklist.toList(),
                        ),
                    )
                    salvou()
                    aviso = "Regras salvas."
                    null
                } catch (e: ErroServidor) {
                    e.message
                }
            },
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp).height(50.dp),
        ) { Text("Salvar regras") }
        OutlinedButton(onClick = { carregar(RegrasOficina()); aviso = "Padrão carregado. Toque em Salvar para aplicar." }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Text("Voltar ao padrão SYNCRONAG")
        }
        Spacer(Modifier.height(24.dp))
    }
}
