package com.syncrodrone.app

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Card
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    // Para avisar quando a peça buscada está em outra unidade (e não nesta)
    val estoqueEmpresa = remember { if (comEstoque) servidor.estoque(sessao.empresa) else emptyList() }
    val emOutraUnidade: (String) -> String? = { busca ->
        val b = normalizar(busca)
        estoqueEmpresa.firstOrNull { it.unidadeId != unidadeDaOs && it.quantidade > 0 && normalizar(it.nome).contains(b) }
            ?.let { i -> unidades.firstOrNull { it.id == i.unidadeId }?.nome }
    }
    val pecasConhecidas = remember { servidor.pecasUsadas(sessao) }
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
            // Nº de série primeiro: se a aeronave já passou pela oficina, preenche o resto
            OutlinedTextField(
                value = serie,
                onValueChange = { serie = it },
                label = { Text("Nº de série") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                modifier = Modifier.fillMaxWidth(),
            )
            val conhecida = remember(serie) { if (editando == null) servidor.ultimaDaSerie(sessao, serie) else null }
            if (conhecida != null && (aeronave != conhecida.aeronave || cliente != conhecida.cliente || telefone != conhecida.telefone)) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Aeronave conhecida (OS nº %04d)".format(conhecida.numero), fontWeight = FontWeight.SemiBold)
                            Text("${conhecida.aeronave} · ${conhecida.cliente} · ${conhecida.telefone}", style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(onClick = {
                            aeronave = conhecida.aeronave; cliente = conhecida.cliente; telefone = conhecida.telefone
                        }) { Text("Preencher") }
                    }
                }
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
            if (!semPecas && comEstoque && unidadeDaOs.isBlank()) {
                Text(
                    "Escolha a unidade da OS (acima) para buscar as peças no estoque dela.",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else if (!semPecas) {
                pecas.forEachIndexed { i, p ->
                    LinhaPeca(
                        indice = i,
                        peca = p,
                        podeRemover = pecas.size > 1,
                        mudar = { pecas[i] = it },
                        remover = { pecas.removeAt(i) },
                        estoque = estoqueUnidade,
                        sugestoes = pecasConhecidas,
                        emOutraUnidade = emOutraUnidade,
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
                regras = LocalRegras.current,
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
            confere = { servidor.assinar(sessao, tecnico.id, it) },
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
