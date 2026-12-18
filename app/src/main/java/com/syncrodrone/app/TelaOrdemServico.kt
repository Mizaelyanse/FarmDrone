package com.syncrodrone.app

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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

private val UTC = TimeZone.getTimeZone("UTC")

/** Hoje, como meia-noite UTC (o mesmo formato que o seletor de data usa). */
private fun hojeUtc(): Long {
    val local = Calendar.getInstance()
    return Calendar.getInstance(UTC).apply {
        clear()
        set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH))
    }.timeInMillis
}

fun formatarData(millis: Long): String =
    SimpleDateFormat("dd/MM/yyyy", Locale("pt", "BR")).apply { timeZone = UTC }.format(millis)

private val PecasSaver = listSaver<SnapshotStateList<Peca>, String>(
    save = { lista -> lista.flatMap { listOf(it.nome, it.quantidade.toString()) } },
    restore = { l -> l.chunked(2).map { Peca(it[0], it[1].toInt()) }.toMutableStateList() },
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelaOrdemServico(
    servidor: Servidor,
    sessao: Sessao,
    voltar: () -> Unit,
    // Para editar: a OS (ou a edição pendente dela) e o que fazer depois de salvar
    editando: OrdemServico? = null,
    aoEditar: (pendente: Boolean) -> Unit = {},
) {
    val base = editando?.proposta ?: editando
    var data by rememberSaveable { mutableStateOf(base?.data ?: hojeUtc()) }
    var aeronave by rememberSaveable { mutableStateOf(base?.aeronave ?: "") }
    var cliente by rememberSaveable { mutableStateOf(base?.cliente ?: "") }
    var tipo by rememberSaveable { mutableStateOf(base?.tipo) }
    var problema by rememberSaveable { mutableStateOf(base?.problema ?: "") }
    val pecas = rememberSaveable(saver = PecasSaver) {
        (base?.pecas?.takeIf { it.isNotEmpty() } ?: listOf(Peca("", 1))).toMutableStateList()
    }
    val fotos = rememberSaveable(
        saver = listSaver<SnapshotStateList<String>, String>({ it.toList() }, { it.toMutableStateList() }),
    ) { mutableStateListOf() }
    val ctx = LocalContext.current
    val escopo = rememberCoroutineScope()
    var processandoFotos by remember { mutableStateOf(false) }
    var uriCamera by rememberSaveable { mutableStateOf<String?>(null) }
    fun adicionarFotos(uris: List<Uri>) {
        if (uris.isEmpty()) return
        escopo.launch {
            processandoFotos = true
            val nomes = withContext(Dispatchers.IO) {
                uris.take(Fotos.MAXIMO_POR_OS - fotos.size).mapNotNull { Fotos.guardar(ctx, it) }
            }
            fotos.addAll(nomes)
            processandoFotos = false
        }
    }
    val galeria = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(Fotos.MAXIMO_POR_OS),
    ) { adicionarFotos(it) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) uriCamera?.let { adicionarFotos(listOf(Uri.parse(it))) }
    }
    // Mecânico: começa com quem está logado; pode digitar outro nome cadastrado
    var mecanico by rememberSaveable { mutableStateOf(sessao.nome) }
    var erro by rememberSaveable { mutableStateOf<String?>(null) }
    var escolhendoData by remember { mutableStateOf(false) }
    var assinando by remember { mutableStateOf(false) }
    var salva by rememberSaveable { mutableStateOf<Int?>(null) }

    val assinantes = remember { servidor.assinantes(sessao) }
    val tecnico = assinantes.firstOrNull { it.nome.equals(mecanico.trim(), ignoreCase = true) }

    fun limpar() {
        data = hojeUtc(); aeronave = ""; cliente = ""; tipo = null; problema = ""
        pecas.clear(); pecas.add(Peca("", 1)); fotos.clear(); mecanico = sessao.nome; erro = null; salva = null
    }

    val numero = salva
    if (numero != null) {
        OsSalva(servidor.ordens(sessao).first { it.numero == numero }, sessao.empresaNome, voltar, novaOs = { limpar() })
        return
    }

    val titulo = if (editando == null) "Registrar ordem de serviço" else "Editar OS nº %04d".format(editando.numero)
    TelaComVoltar(titulo, voltar) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (editando != null) {
                Text(
                    if (sessao.adm) "Ao salvar, o mecânico assina de novo e a alteração vale na hora."
                    else "Ao salvar, o mecânico assina de novo e a alteração fica pendente até o administrador confirmar.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            // Data
            Box {
                OutlinedTextField(
                    value = formatarData(data),
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Data") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Box(
                    Modifier
                        .matchParentSize()
                        .clickable(onClickLabel = "Escolher data") { escolhendoData = true },
                )
            }
            OutlinedTextField(
                value = aeronave,
                onValueChange = { aeronave = it },
                label = { Text("Aeronave") },
                placeholder = { Text("Ex.: DJI Agras T40 – nº de série") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = cliente,
                onValueChange = { cliente = it },
                label = { Text("Cliente") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Titulo("Tipo de manutenção")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TipoManutencao.entries.forEach { t ->
                    FilterChip(
                        selected = tipo == t,
                        onClick = { tipo = t },
                        label = { Text(t.rotulo) },
                    )
                }
            }
            if (tipo == TipoManutencao.Corretiva) {
                OutlinedTextField(
                    value = problema,
                    onValueChange = { problema = it },
                    label = { Text("Problema / quadro apresentado") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Titulo("Peças trocadas")
            pecas.forEachIndexed { i, p ->
                LinhaPeca(
                    indice = i,
                    peca = p,
                    podeRemover = pecas.size > 1,
                    mudar = { pecas[i] = it },
                    remover = { pecas.removeAt(i) },
                )
            }
            OutlinedButton(onClick = { pecas.add(Peca("", 1)) }) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Adicionar peça")
            }

            if (editando == null) {
                Titulo("Fotos (${fotos.size}/${Fotos.MAXIMO_POR_OS})")
                if (fotos.isNotEmpty()) LinhaFotos(fotos) { nome -> fotos.remove(nome); Fotos.apagar(ctx, listOf(nome)) }
                if (processandoFotos) Text("Preparando fotos…", style = MaterialTheme.typography.bodySmall)
                if (fotos.size < Fotos.MAXIMO_POR_OS) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = {
                            val u = Fotos.uriParaCamera(ctx)
                            uriCamera = u.toString()
                            camera.launch(u)
                        }) { Text("Tirar foto") }
                        OutlinedButton(onClick = {
                            galeria.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }) { Text("Da galeria") }
                    }
                }
            } else if (editando.fotos.isNotEmpty()) {
                Titulo("Fotos")
                Text(
                    "As fotos são do registro e não mudam na edição.",
                    style = MaterialTheme.typography.bodySmall,
                )
                LinhaFotos(editando.fotos)
            }

            Titulo("Mecânico responsável")
            CampoMecanico(mecanico, { mecanico = it }, assinantes)

            erro?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            Button(
                onClick = {
                    erro = when {
                        aeronave.isBlank() -> "Informe a aeronave."
                        cliente.isBlank() -> "Informe o cliente."
                        tipo == null -> "Escolha: preventiva ou corretiva."
                        tipo == TipoManutencao.Corretiva && problema.isBlank() ->
                            "Descreva o problema ou quadro apresentado."
                        processandoFotos -> "Aguarde as fotos terminarem de carregar."
                        tecnico == null -> "Mecânico não encontrado. Escolha um nome da lista de técnicos cadastrados."
                        else -> null
                    }
                    if (erro == null) assinando = true
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .height(52.dp),
            ) {
                Text(
                    when {
                        editando == null -> "Assinar e salvar"
                        sessao.adm -> "Assinar e salvar alterações"
                        else -> "Assinar e enviar para aprovação"
                    },
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (escolhendoData) {
        val estado = rememberDatePickerState(initialSelectedDateMillis = data)
        DatePickerDialog(
            onDismissRequest = { escolhendoData = false },
            confirmButton = {
                TextButton(onClick = {
                    estado.selectedDateMillis?.let { data = it }
                    escolhendoData = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { escolhendoData = false }) { Text("Cancelar") } },
        ) { DatePicker(estado) }
    }

    if (assinando && tecnico != null) {
        Assinatura(
            tecnico = tecnico,
            confere = { servidor.confereAssinatura(sessao, tecnico.id, it) },
            cancelar = { assinando = false },
            assinado = {
                assinando = false
                val os = OrdemServico(
                        numero = 0,
                        data = data,
                        aeronave = aeronave.trim(),
                        cliente = cliente.trim(),
                        tipo = tipo!!,
                        problema = if (tipo == TipoManutencao.Corretiva) problema.trim() else "",
                        pecas = pecas.filter { it.nome.isNotBlank() }.map { it.copy(nome = it.nome.trim()) },
                        tecnicoId = tecnico.id,
                        tecnicoNome = tecnico.nome,
                        registradaPorNome = sessao.nome,
                        assinadaEm = System.currentTimeMillis(),
                        fotos = fotos.toList(),
                    )
                if (editando == null) salva = servidor.salvarOrdem(sessao, os)
                else aoEditar(servidor.editarOrdem(sessao, editando.numero, os))
            },
        )
    }
}

@Composable
private fun Titulo(texto: String) {
    Text(
        texto,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 10.dp),
    )
}

@Composable
private fun LinhaPeca(
    indice: Int,
    peca: Peca,
    podeRemover: Boolean,
    mudar: (Peca) -> Unit,
    remover: () -> Unit,
) {
    val n = indice + 1
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = peca.nome,
            onValueChange = { mudar(peca.copy(nome = it)) },
            label = { Text("Peça $n") },
            singleLine = true,
            modifier = Modifier.weight(1f),
        )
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
        IconButton(
            onClick = { mudar(peca.copy(quantidade = peca.quantidade + 1)) },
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
private fun Assinatura(
    tecnico: Usuario,
    confere: (String) -> Boolean,
    cancelar: () -> Unit,
    assinado: () -> Unit,
) {
    var senha by remember { mutableStateOf("") }
    var errada by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = cancelar,
        title = { Text("Assinatura de ${tecnico.nome}") },
        text = {
            Column {
                Text("Digite a senha de login de ${tecnico.nome}. Ela é a assinatura dele nesta ordem de serviço.")
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = senha,
                    onValueChange = { senha = it; errada = false },
                    label = { Text("Senha de ${tecnico.nome.substringBefore(' ')}") },
                    singleLine = true,
                    isError = errada,
                    supportingText = { if (errada) Text("Senha incorreta.") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { if (confere(senha)) assinado() else errada = true }) { Text("Assinar") }
        },
        dismissButton = { TextButton(onClick = cancelar) { Text("Cancelar") } },
    )
}

@Composable
private fun OsSalva(os: OrdemServico, empresa: String, voltar: () -> Unit, novaOs: () -> Unit) {
    TelaComVoltar("Ordem de serviço salva", voltar) {
        DetalheOs(os)
        Spacer(Modifier.height(12.dp))
        BotoesPdf(os, empresa)
        Spacer(Modifier.height(12.dp))
        Button(onClick = novaOs, modifier = Modifier.fillMaxWidth().height(50.dp)) { Text("Nova ordem de serviço") }
        OutlinedButton(onClick = voltar, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Text("Voltar ao início")
        }
    }
}

/** Todos os dados de uma OS (usado ao salvar e nos Registros). */
@Composable
fun DetalheOs(os: OrdemServico) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                "OS nº %04d".format(os.numero),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Text("Assinada por ${os.tecnicoNome}")
            Text(
                "em " + SimpleDateFormat("dd/MM/yyyy 'às' HH:mm", Locale("pt", "BR")).format(os.assinadaEm),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
    Spacer(Modifier.height(12.dp))
    Item("Data do serviço", formatarData(os.data))
    Item("Aeronave", os.aeronave)
    Item("Cliente", os.cliente)
    Item("Manutenção", os.tipo.rotulo)
    if (os.tipo == TipoManutencao.Corretiva) Item("Problema / quadro apresentado", os.problema)
    Item(
        "Peças trocadas",
        if (os.pecas.isEmpty()) "Nenhuma" else os.pecas.joinToString("\n") { "${it.quantidade}× ${it.nome}" },
    )
    if (os.registradaPorNome.isNotBlank() && os.registradaPorNome != os.tecnicoNome) {
        Item("Registrada no celular de", os.registradaPorNome)
    }
    if (os.fotos.isNotEmpty()) {
        Text(
            "Fotos",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 8.dp, bottom = 6.dp),
        )
        LinhaFotos(os.fotos)
    }
}

/** Campo do mecânico: sugere os nomes cadastrados enquanto digita. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CampoMecanico(texto: String, mudar: (String) -> Unit, pessoas: List<Usuario>) {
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

@Composable
fun Item(rotulo: String, valor: String) {
    Column(Modifier.padding(vertical = 8.dp)) {
        Text(rotulo, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Text(valor, style = MaterialTheme.typography.bodyLarge)
    }
    HorizontalDivider()
}
