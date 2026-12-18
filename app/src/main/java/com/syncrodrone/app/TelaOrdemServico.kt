package com.syncrodrone.app

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Checkbox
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

val PecasSaver = listSaver<SnapshotStateList<Peca>, String>(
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
    var serie by rememberSaveable { mutableStateOf(base?.serie ?: "") }
    var telefone by rememberSaveable { mutableStateOf(base?.telefone ?: "") }
    var tipo by rememberSaveable { mutableStateOf(base?.tipo) }
    var problema by rememberSaveable { mutableStateOf(base?.problema ?: "") }
    val pecas = rememberSaveable(saver = PecasSaver) {
        (base?.pecas?.takeIf { it.isNotEmpty() } ?: listOf(Peca("", 1))).toMutableStateList()
    }
    var semPecas by rememberSaveable { mutableStateOf(base != null && base.pecas.isEmpty()) }
    var categoria by rememberSaveable { mutableStateOf(base?.categoria?.takeIf { it != Inteligencia.CATEGORIA_PREVENTIVA } ?: "") }
    val unidades = remember { servidor.unidades(sessao.empresa) }
    var unidadeId by rememberSaveable {
        mutableStateOf(sessao.unidadeId.ifEmpty { if (unidades.size == 1) unidades.first().id else "" })
    }
    // Histórico da empresa, para os alertas automáticos enquanto preenche
    val historicoEmpresa = remember { servidor.ordens(sessao) }
    // Plugin Estoque: as peças vêm do estoque da unidade da OS
    val comEstoque = remember { servidor.pluginAtivo(sessao.empresa, "estoque") }
    val unidadeDaOs = editando?.unidadeId ?: unidadeId
    val estoqueUnidade = remember(unidadeDaOs) { if (comEstoque) servidor.estoqueDaUnidade(sessao.empresa, unidadeDaOs) else null }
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
        data = hojeUtc(); aeronave = ""; cliente = ""; serie = ""; telefone = ""; tipo = null; problema = ""
        pecas.clear(); pecas.add(Peca("", 1)); fotos.clear(); mecanico = sessao.nome; erro = null; salva = null
    }

    val numero = salva
    if (numero != null) {
        OsSalva(servidor.ordens(sessao).first { it.numero == numero }, sessao, voltar, novaOs = { limpar() })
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
                value = cliente,
                onValueChange = { cliente = it },
                label = { Text("Cliente") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = telefone,
                onValueChange = { telefone = it },
                label = { Text("Telefone / WhatsApp do cliente") },
                placeholder = { Text("(16) 99999-9999") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = aeronave,
                onValueChange = { aeronave = it },
                label = { Text("Aeronave (modelo)") },
                placeholder = { Text("Ex.: DJI Agras T40") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = serie,
                onValueChange = { serie = it },
                label = { Text("Nº de série") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                modifier = Modifier.fillMaxWidth(),
            )

            if (editando == null) {
                Text(
                    if (sessao.adm) "Unidade onde o drone está:" else "Unidade (a sua; troque se o drone estiver em outra):",
                    style = MaterialTheme.typography.bodyMedium,
                )
                EscolherUnidade(unidades, unidadeId, { unidadeId = it })
            } else {
                Text("Unidade: ${editando.unidadeNome}", style = MaterialTheme.typography.bodyMedium)
            }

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
                EscolherCategoria(categoria) { categoria = it }
                OutlinedTextField(
                    value = problema,
                    onValueChange = { problema = it },
                    label = { Text("Problema / quadro apresentado") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Titulo("Peças trocadas")
            if (comEstoque) {
                Text(
                    "Plugin Estoque: escolha as peças do estoque da unidade. A baixa é automática ao salvar.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Row(Modifier.clickable { semPecas = !semPecas }, verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = semPecas, onCheckedChange = { semPecas = it })
                Text("Nenhuma peça trocada na entrada")
            }
            if (!semPecas) {
                pecas.forEachIndexed { i, p ->
                    LinhaPeca(
                        indice = i,
                        peca = p,
                        podeRemover = pecas.size > 1,
                        mudar = { pecas[i] = it },
                        remover = { pecas.removeAt(i) },
                        estoque = estoqueUnidade,
                    )
                }
                OutlinedButton(onClick = { pecas.add(Peca("", 1)) }) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Adicionar peça")
                }
            }

            // Alertas automáticos (retorno, mesmo problema, mesma peça, padrão da frota)
            val alertas = Inteligencia.analisar(
                serie, aeronave,
                if (tipo == TipoManutencao.Preventiva) Inteligencia.CATEGORIA_PREVENTIVA else categoria,
                if (semPecas) emptyList() else pecas.toList(),
                historicoEmpresa,
                ignorarNumero = editando?.numero ?: -1,
            )
            if (alertas.isNotEmpty()) CartaoAlertas(alertas)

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
                        cliente.isBlank() -> "Informe o cliente."
                        telefone.count { it.isDigit() } < 10 -> "Informe o telefone do cliente com DDD."
                        aeronave.isBlank() -> "Informe a aeronave."
                        serie.isBlank() -> "Informe o nº de série da aeronave."
                        editando == null && unidades.none { it.id == unidadeId } -> "Escolha a unidade."
                        tipo == null -> "Escolha: preventiva ou corretiva."
                        tipo == TipoManutencao.Corretiva && categoria.isBlank() -> "Escolha a categoria do problema."
                        tipo == TipoManutencao.Corretiva && problema.isBlank() ->
                            "Descreva o problema ou quadro apresentado."
                        !semPecas && pecas.any { it.nome.isBlank() } ->
                            "Preencha o nome de todas as peças ou marque \"Nenhuma peça trocada\"."
                        processandoFotos -> "Aguarde as fotos terminarem de carregar."
                        editando == null && fotos.isEmpty() -> "Adicione pelo menos uma foto da aeronave."
                        tecnico == null -> "Mecânico não encontrado. Escolha um nome da lista de técnicos cadastrados."
                        else -> null
                    }
                    if (erro == null && !semPecas) {
                        erro = try {
                            servidor.conferirPecas(sessao, unidadeDaOs, pecas.toList(), devolvidas = editando?.pecas ?: emptyList())
                            null
                        } catch (e: ErroServidor) {
                            e.message
                        }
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
                        serie = serie.trim(),
                        telefone = telefone.trim(),
                        tipo = tipo!!,
                        problema = if (tipo == TipoManutencao.Corretiva) problema.trim() else "",
                        pecas = if (semPecas) emptyList() else pecas.map { it.copy(nome = it.nome.trim()) },
                        categoria = if (tipo == TipoManutencao.Preventiva) Inteligencia.CATEGORIA_PREVENTIVA else categoria,
                        unidadeId = editando?.unidadeId ?: unidadeId,
                        tecnicoId = tecnico.id,
                        tecnicoNome = tecnico.nome,
                        registradaPorNome = sessao.nome,
                        assinadaEm = System.currentTimeMillis(),
                        fotos = fotos.toList(),
                    )
                try {
                    if (editando == null) salva = servidor.salvarOrdem(sessao, os)
                    else aoEditar(servidor.editarOrdem(sessao, editando.numero, os))
                } catch (e: ErroServidor) {
                    erro = e.message
                }
            },
        )
    }
}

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
) {
    val n = indice + 1
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (estoque != null) {
            CampoPecaEstoque("Peça $n", peca.nome, estoque, { mudar(peca.copy(nome = it)) }, Modifier.weight(1f))
        } else {
            OutlinedTextField(
                value = peca.nome,
                onValueChange = { mudar(peca.copy(nome = it)) },
                label = { Text("Peça $n") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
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
private fun OsSalva(os: OrdemServico, sessao: Sessao, voltar: () -> Unit, novaOs: () -> Unit) {
    TelaComVoltar("Ordem de serviço salva", voltar) {
        DetalheOs(os)
        Spacer(Modifier.height(12.dp))
        BotoesPdf(os, sessao)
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
    val ctx = LocalContext.current
    val dh = SimpleDateFormat("dd/MM/yyyy 'às' HH:mm", Locale("pt", "BR"))
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "OS nº %04d".format(os.numero),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                SeloStatus(os.status)
            }
            Text("Entrada assinada por ${os.tecnicoNome}")
            Text("em " + dh.format(os.assinadaEm), style = MaterialTheme.typography.bodySmall)
        }
    }
    Spacer(Modifier.height(12.dp))
    if (os.alertas.isNotEmpty()) {
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFFFFE9E6), contentColor = Color(0xFF5C1A12)),
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
        ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(if (os.retorno) "Retorno à oficina" else "Alertas do sistema", fontWeight = FontWeight.Bold)
                os.alertas.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
            }
        }
    }
    Item("Unidade", os.unidadeNome.ifBlank { "—" })
    Item("Data de entrada", formatarData(os.data))
    Item("Cliente", os.cliente)
    if (os.telefone.isNotBlank()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text("Telefone / WhatsApp", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Text(os.telefone, style = MaterialTheme.typography.bodyLarge)
            }
            TextButton(onClick = { abrirWhatsApp(ctx, os.telefone) }) { Text("WhatsApp") }
        }
        HorizontalDivider()
    }
    Item("Aeronave", os.aeronave + if (os.serie.isNotBlank()) "\nNº de série: ${os.serie}" else "")
    Item("Manutenção", os.tipo.rotulo + if (os.tipo == TipoManutencao.Corretiva && os.categoria.isNotBlank()) " · ${os.categoria}" else "")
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

    os.finalizacao?.let { f ->
        Titulo("Finalização")
        Item("Serviço executado", f.servicoExecutado)
        Item("Mão de obra", formatarHoras(f.minutosMaoDeObra))
        Item("Teste de voo", (if (f.testeVoo) "Sim" else "Não") + if (f.testeVooObs.isNotBlank()) " — ${f.testeVooObs}" else "")
        if (f.checklist.isNotEmpty()) {
            Item("Checklist da preventiva", f.checklist.joinToString("\n") { (if (it.ok) "✓ " else "✗ ") + it.nome })
        }
        if (f.pecasExtras.isNotEmpty()) {
            Item("Peças adicionais", f.pecasExtras.joinToString("\n") { "${it.quantidade}× ${it.nome}" })
        }
        if (f.observacao.isNotBlank()) Item("Observações", f.observacao)
        Item("Finalizada e assinada por", "${f.tecnicoNome} em ${dh.format(f.assinadaEm)}")
    }

    os.entrega?.let { e ->
        Titulo("Entrega")
        Item("Retirado por", "${e.retiradoPor} em ${dh.format(e.em)}" + if (e.unidadeNome.isNotBlank()) "\nEntregue pela unidade ${e.unidadeNome}" else "")
        Text(
            "Assinatura do cliente",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 8.dp, bottom = 6.dp),
        )
        ImagemAssinatura(e.assinatura)
    }

    if (os.versoes.isNotEmpty()) {
        Titulo("Versões anteriores (auditoria)")
        Text(
            "Nada é apagado: como a entrada estava antes de cada edição.",
            style = MaterialTheme.typography.bodySmall,
        )
        os.versoes.reversed().forEachIndexed { i, v ->
            Column(Modifier.padding(vertical = 6.dp)) {
                Text("Versão ${os.versoes.size - i} · assinada por ${v.tecnicoNome} em ${dh.format(v.assinadaEm)}", fontWeight = FontWeight.SemiBold)
                Text(
                    "${v.cliente} · ${v.telefone} · ${v.aeronave} (${v.serie}) · ${v.tipo.rotulo}" +
                        (if (v.categoria.isNotBlank() && v.tipo == TipoManutencao.Corretiva) " · ${v.categoria}" else "") +
                        (if (v.problema.isNotBlank()) " · ${v.problema}" else "") +
                        " · Peças: " + (if (v.pecas.isEmpty()) "nenhuma" else v.pecas.joinToString(", ") { "${it.quantidade}× ${it.nome}" }),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }

    if (os.historico.isNotEmpty()) {
        Titulo("Andamento")
        os.historico.reversed().forEach { h ->
            Column(Modifier.padding(vertical = 6.dp)) {
                Text("${h.status.rotulo} · ${dh.format(h.em)}", fontWeight = FontWeight.SemiBold)
                if (h.obs.isNotBlank()) Text(h.obs, style = MaterialTheme.typography.bodyMedium)
                Text("por ${h.porNome}", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** Etiqueta colorida do status. */
@Composable
fun SeloStatus(status: StatusOs) {
    val (fundo, texto) = when (status) {
        StatusOs.Recebido -> Color(0xFFE3E7EE) to Color(0xFF2B3340)
        StatusOs.AguardandoAutorizacao -> Color(0xFFFFF3C4) to Color(0xFF6B4E00)
        StatusOs.EmDiagnostico -> Color(0xFFE8DEF8) to Color(0xFF4A2D7A)
        StatusOs.AguardandoPeca -> Color(0xFFFFE2C2) to Color(0xFF7A3E00)
        StatusOs.EmManutencao -> Color(0xFFD3E4FF) to Color(0xFF0B3D7A)
        StatusOs.Pronto -> Color(0xFFCFF0D6) to Color(0xFF14532D)
        StatusOs.Entregue -> Color(0xFFE0E0E0) to Color(0xFF424242)
    }
    Text(
        status.rotulo,
        color = texto,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .background(fundo, RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

/** Abre a conversa no WhatsApp com o número do cliente (DDI 55 se faltar). */
fun abrirWhatsApp(ctx: android.content.Context, telefone: String) {
    var n = telefone.filter { it.isDigit() }
    if (n.length in 10..11) n = "55$n"
    runCatching {
        ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse("https://wa.me/$n")))
    }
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

@Composable
fun Item(rotulo: String, valor: String) {
    Column(Modifier.padding(vertical = 8.dp)) {
        Text(rotulo, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Text(valor, style = MaterialTheme.typography.bodyLarge)
    }
    HorizontalDivider()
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
            Inteligencia.CATEGORIAS.keys.forEach { c ->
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
