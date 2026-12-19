package com.syncrodrone.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

internal val UTC = TimeZone.getTimeZone("UTC")

/** Hoje, como meia-noite UTC (o mesmo formato que o seletor de data usa). */
internal fun hojeUtc(): Long {
    val local = Calendar.getInstance()
    return Calendar.getInstance(UTC).apply {
        clear()
        set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH))
    }.timeInMillis
}

fun formatarData(millis: Long): String =
    SimpleDateFormat("dd/MM/yyyy", Locale("pt", "BR")).apply { timeZone = UTC }.format(millis)

val PecasSaver = listSaver<SnapshotStateList<Peca>, String>(
    save = { lista -> lista.flatMap { listOf(it.nome, it.quantidade.toString()) } },
    restore = { l -> l.chunked(2).map { Peca(it[0], it[1].toInt()) }.toMutableStateList() },
)

@Composable
fun Titulo(texto: String) {
    Text(
        texto,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 10.dp),
    )
}

@Composable
fun LinhaPeca(
    indice: Int,
    peca: Peca,
    podeRemover: Boolean,
    mudar: (Peca) -> Unit,
    remover: () -> Unit,
    estoque: List<ItemEstoque>? = null, // plugin Estoque ativo: só peças abastecidas
    sugestoes: List<String> = emptyList(), // sem o plugin: nomes já usados (pode digitar outro)
    emOutraUnidade: (String) -> String? = { null }, // nome da unidade onde a peça está, se não for nesta
) {
    val n = indice + 1
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (estoque != null) {
            CampoPecaEstoque("Peça $n", peca.nome, estoque, { mudar(peca.copy(nome = it)) }, Modifier.weight(1f), emOutraUnidade)
        } else {
            CampoComSugestoes("Peça $n", peca.nome, sugestoes, { mudar(peca.copy(nome = it)) }, Modifier.weight(1f))
        }
        // Quantidade de unidades trocadas
        IconButton(
            onClick = { if (peca.quantidade > 1) mudar(peca.copy(quantidade = peca.quantidade - 1)) },
            modifier = Modifier.size(40.dp),
        ) {
            Text(
                "−",
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { contentDescription = "Menos uma unidade da peça $n" },
            )
        }
        Text(
            peca.quantidade.toString(),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(min = 24.dp),
        )
        val disponivel = estoque?.firstOrNull { normalizar(it.nome) == normalizar(peca.nome) }?.quantidade
        IconButton(
            onClick = { if (disponivel == null || peca.quantidade < disponivel) mudar(peca.copy(quantidade = peca.quantidade + 1)) },
            modifier = Modifier.size(40.dp),
        ) { Icon(Icons.Filled.Add, contentDescription = "Mais uma unidade da peça $n") }
        if (podeRemover) {
            IconButton(onClick = remover, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Filled.Delete, contentDescription = "Remover peça $n")
            }
        }
    }
}

/** Pede a senha do técnico: é a assinatura da OS. */
@Composable
fun Assinatura(
    tecnico: Usuario,
    /** Confere a senha: null = ok; senão, a mensagem (senha errada, aguarde, travado). */
    confere: (String) -> String?,
    cancelar: () -> Unit,
    assinado: () -> Unit,
) {
    var senha by remember { mutableStateOf("") }
    var erro by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = cancelar,
        title = { Text("Assinatura de ${tecnico.nome}") },
        text = {
            Column {
                Text("Digite a senha de login de ${tecnico.nome}. Ela é a assinatura dele nesta ordem de serviço.")
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = senha,
                    onValueChange = { senha = it; erro = null },
                    label = { Text("Senha de ${tecnico.nome.substringBefore(' ')}") },
                    singleLine = true,
                    isError = erro != null,
                    supportingText = { erro?.let { Text(it) } },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { erro = confere(senha); if (erro == null) assinado() }) { Text("Assinar") }
        },
        dismissButton = { TextButton(onClick = cancelar) { Text("Cancelar") } },
    )
}

/** Campo do mecânico: sugere os nomes cadastrados enquanto digita. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CampoMecanico(texto: String, mudar: (String) -> Unit, pessoas: List<Usuario>) {
    var aberto by remember { mutableStateOf(false) }
    val busca = normalizar(texto)
    val sugestoes = pessoas.filter { busca.isEmpty() || normalizar(it.nome).contains(busca) }
    val valido = pessoas.any { it.nome.equals(texto.trim(), ignoreCase = true) }
    ExposedDropdownMenuBox(expanded = aberto && sugestoes.isNotEmpty(), onExpandedChange = { aberto = it }) {
        OutlinedTextField(
            value = texto,
            onValueChange = { mudar(it); aberto = true },
            label = { Text("Nome do mecânico") },
            singleLine = true,
            isError = texto.isNotBlank() && !valido,
            supportingText = {
                Text(if (valido) "Técnico cadastrado ✓" else "Escolha um nome da lista")
            },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = aberto) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(MenuAnchorType.PrimaryEditable),
        )
        ExposedDropdownMenu(expanded = aberto && sugestoes.isNotEmpty(), onDismissRequest = { aberto = false }) {
            sugestoes.forEach { u ->
                DropdownMenuItem(
                    text = { Text(u.nome) },
                    onClick = { mudar(u.nome); aberto = false },
                )
            }
        }
    }
}

/** Categoria do problema (obrigatória na corretiva): base dos alertas e dos gráficos. */
@Composable
fun EscolherCategoria(atual: String, escolher: (String) -> Unit) {
    var aberto by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { aberto = true }, modifier = Modifier.fillMaxWidth()) {
            Text("Categoria do problema: " + atual.ifBlank { "escolha" } + "  ▾")
        }
        DropdownMenu(expanded = aberto, onDismissRequest = { aberto = false }) {
            LocalRegras.current.categorias.keys.forEach { c ->
                DropdownMenuItem(text = { Text(c) }, onClick = { escolher(c); aberto = false })
            }
        }
    }
}

/** Avisos automáticos do sistema, com o que verificar. */
@Composable
fun CartaoAlertas(alertas: List<Inteligencia.Alerta>) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFFFFE9E6), contentColor = Color(0xFF5C1A12)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Atenção: alerta do sistema", fontWeight = FontWeight.Bold)
            alertas.forEach { a ->
                Text("${a.titulo}: ${a.texto}")
                if (a.verificar.isNotEmpty()) {
                    Text("Verificar: " + a.verificar.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

/** Nome da peça escolhido do estoque da unidade (lupa): só o que foi abastecido. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CampoPecaEstoque(
    rotulo: String,
    texto: String,
    itens: List<ItemEstoque>,
    mudar: (String) -> Unit,
    modifier: Modifier,
    emOutraUnidade: (String) -> String? = { null },
) {
    var aberto by remember { mutableStateOf(false) }
    val b = normalizar(texto)
    val sugestoes = itens.filter { it.quantidade > 0 && (b.isEmpty() || normalizar(it.nome).contains(b)) }
    val item = itens.firstOrNull { normalizar(it.nome) == b }
    Box(modifier) {
        ExposedDropdownMenuBox(expanded = aberto && sugestoes.isNotEmpty(), onExpandedChange = { aberto = it }) {
            OutlinedTextField(
                value = texto,
                onValueChange = { mudar(it); aberto = true },
                label = { Text(rotulo) },
                singleLine = true,
                isError = texto.isNotBlank() && item == null,
                supportingText = {
                    Text(
                        when {
                            item != null -> "em estoque: ${item.quantidade}"
                            texto.isBlank() -> "busque no estoque"
                            sugestoes.isNotEmpty() -> "toque numa peça da lista"
                            else -> emOutraUnidade(texto)?.let { "só no estoque de $it" } ?: "não está no estoque desta unidade"
                        },
                    )
                },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = aberto) },
                modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryEditable),
            )
            ExposedDropdownMenu(expanded = aberto && sugestoes.isNotEmpty(), onDismissRequest = { aberto = false }) {
                sugestoes.forEach { i ->
                    DropdownMenuItem(
                        text = { Text("${i.nome} (${i.quantidade})") },
                        onClick = { mudar(i.nome); aberto = false },
                    )
                }
            }
        }
    }
}

/** Campo de texto livre que sugere nomes já usados (mantém os nomes padronizados). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CampoComSugestoes(rotulo: String, texto: String, opcoes: List<String>, mudar: (String) -> Unit, modifier: Modifier) {
    var aberto by remember { mutableStateOf(false) }
    val b = normalizar(texto)
    val lista = opcoes.filter { b.length >= 2 && normalizar(it).contains(b) && normalizar(it) != b }.take(6)
    Box(modifier) {
        ExposedDropdownMenuBox(expanded = aberto && lista.isNotEmpty(), onExpandedChange = { aberto = it }) {
            OutlinedTextField(
                value = texto,
                onValueChange = { mudar(it); aberto = true },
                label = { Text(rotulo) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryEditable),
            )
            ExposedDropdownMenu(expanded = aberto && lista.isNotEmpty(), onDismissRequest = { aberto = false }) {
                lista.forEach { o -> DropdownMenuItem(text = { Text(o) }, onClick = { mudar(o); aberto = false }) }
            }
        }
    }
}
