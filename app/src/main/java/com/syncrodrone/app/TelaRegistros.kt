package com.syncrodrone.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

private val PtBr = Locale("pt", "BR")
private val Laranja = Color(0xFFB25E00)

/** "2026-12" e "Dezembro de 2026" a partir da data do serviço. */
private fun chaveMes(millis: Long) =
    SimpleDateFormat("yyyy-MM", PtBr).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(millis)

private fun nomeMes(millis: Long) =
    SimpleDateFormat("MMMM 'de' yyyy", PtBr).apply { timeZone = TimeZone.getTimeZone("UTC") }
        .format(millis).replaceFirstChar { it.uppercase() }

private fun dataHora(millis: Long) = SimpleDateFormat("dd/MM/yyyy 'às' HH:mm", PtBr).format(millis)

/** Lista das OS da empresa, separadas por mês, com busca por cliente e data. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelaRegistros(
    servidor: Servidor,
    sessao: Sessao,
    voltar: () -> Unit,
    andamento: Boolean = false,
    abrirInicial: Int? = null,
) {
    var ordens by remember { mutableStateOf(servidor.ordens(sessao)) }
    var aberta by rememberSaveable { mutableStateOf(abrirInicial) }
    // Tela aberta por cima do detalhe: "editar", "finalizar" ou "entregar"
    var sub by rememberSaveable { mutableStateOf<String?>(null) }
    var mudandoStatus by remember { mutableStateOf(false) }
    var historicoSerie by rememberSaveable { mutableStateOf<String?>(null) }
    var aviso by rememberSaveable { mutableStateOf<String?>(null) }
    var busca by rememberSaveable { mutableStateOf("") }
    var dia by rememberSaveable { mutableStateOf<Long?>(null) }
    var soPendentes by rememberSaveable { mutableStateOf(false) }
    var filtroStatus by rememberSaveable { mutableStateOf<StatusOs?>(null) }
    var filtroTecnico by rememberSaveable { mutableStateOf<String?>(null) }
    var escolhendoDia by remember { mutableStateOf(false) }
    var filtroUnidade by rememberSaveable { mutableStateOf<String?>(null) }
    // Pastas: ano ("2026") e mês ("2026-12") abertos
    var pastaAno by rememberSaveable { mutableStateOf<String?>(null) }
    var pastaMes by rememberSaveable { mutableStateOf<String?>(null) }
    // Visão: "data" (pastas por ano/mês) ou "aeronave" (uma linha por nº de série)
    var visao by rememberSaveable { mutableStateOf("data") }
    var transferindo by remember { mutableStateOf(false) }

    fun recarregar() { ordens = servidor.ordens(sessao) }

    val os = ordens.firstOrNull { it.numero == aberta }
    if (os != null && sub == "finalizar") {
        BackHandler { sub = null }
        TelaFinalizar(servidor, sessao, os, voltar = { sub = null }) {
            sub = null; recarregar(); aviso = "Serviço finalizado. A OS está Pronta para entrega."
        }
        return
    }
    if (os != null && sub == "entregar") {
        BackHandler { sub = null }
        TelaEntregar(servidor, sessao, os, voltar = { sub = null }) {
            sub = null; recarregar(); aviso = "Entrega registrada. OS encerrada."
        }
        return
    }
    if (os != null && sub == "editar") {
        BackHandler { sub = null }
        TelaOrdemServico(
            servidor, sessao,
            voltar = { sub = null },
            editando = os,
            aoEditar = { pendente ->
                sub = null
                recarregar()
                aviso = if (pendente) "Edição assinada e enviada. Fica pendente até o administrador confirmar."
                else "Alterações salvas."
            },
        )
        return
    }
    if (os != null) {
        BackHandler { aberta = null; aviso = null }
        DetalheRegistro(
            os, sessao, aviso,
            voltar = { aberta = null; aviso = null },
            editar = { aviso = null; sub = "editar" },
            mudarStatus = { mudandoStatus = true },
            finalizar = { aviso = null; sub = "finalizar" },
            entregar = { aviso = null; sub = "entregar" },
            historico = ordens.count { it.serie.isNotBlank() && normalizar(it.serie) == normalizar(os.serie) },
            abrirHistorico = { historicoSerie = os.serie; aberta = null; aviso = null },
            confirmar = {
                aviso = try {
                    servidor.confirmarEdicao(sessao, os.numero); recarregar(); "Edição confirmada."
                } catch (e: ErroServidor) {
                    "Não foi possível confirmar: ${e.message}"
                }
            },
            recusar = { servidor.recusarEdicao(sessao, os.numero); recarregar(); aviso = "Edição recusada. A OS continua como estava." },
            transferir = { transferindo = true },
            financeiro = { CartaoFinanceiroOs(servidor, sessao, os) { msg -> recarregar(); aviso = msg } },
        )
        if (transferindo) {
            DialogoTransferir(servidor.unidades(sessao.empresa), os.unidadeId, cancelar = { transferindo = false }) { u, obs ->
                servidor.transferirUnidade(sessao, os.numero, u, obs)
                recarregar()
                transferindo = false
                aviso = "OS transferida para ${servidor.unidade(sessao.empresa, u)?.nome}."
            }
        }
        if (mudandoStatus) {
            DialogoStatus(
                os.status,
                if (os.autorizada) StatusOs.manuais else StatusOs.antesDaAutorizacao,
                cancelar = { mudandoStatus = false },
            ) { st, obs ->
                servidor.mudarStatus(sessao, os.numero, st, obs)
                recarregar()
                mudandoStatus = false
                aviso = "Status: ${st.rotulo}"
            }
        }
        return
    }

    val serieHist = historicoSerie
    if (serieHist != null) {
        BackHandler { historicoSerie = null }
        HistoricoAeronave(serieHist, ordens, voltar = { historicoSerie = null }) { aberta = it; aviso = null }
        return
    }

    if (andamento) {
        ListaAndamento(ordens, sessao, voltar) { aberta = it; aviso = null }
        return
    }

    // Voltar sai do mês, depois do ano, depois da tela
    BackHandler(enabled = pastaAno != null) { if (pastaMes != null) pastaMes = null else pastaAno = null }
    val unidades = remember { servidor.unidades(sessao.empresa) }
    val titulo = when {
        pastaMes != null -> nomeMes(ordens.firstOrNull { chaveMes(it.data) == pastaMes }?.data ?: 0)
        pastaAno != null -> "Registros $pastaAno"
        else -> "Registros"
    }
    TelaComVoltar(titulo, { if (pastaMes != null) pastaMes = null else if (pastaAno != null) pastaAno = null else voltar() }) {
        // ---------- Busca (procura em todos os anos, sem abrir pasta) ----------
        OutlinedTextField(
            value = busca,
            onValueChange = { busca = it },
            label = { Text("Buscar cliente, aeronave, série ou nº") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            Modifier.padding(top = 8.dp).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val d = dia
            if (d == null) {
                FilterChip(selected = false, onClick = { escolhendoDia = true }, label = { Text("Data ▾") })
            } else {
                InputChip(selected = true, onClick = { dia = null }, label = { Text("Dia ${formatarData(d)}  ✕") })
            }
            MenuFiltro(
                rotulo = "Status",
                valor = filtroStatus?.rotulo,
                opcoes = StatusOs.entries.map { it.rotulo },
                escolher = { r -> filtroStatus = StatusOs.entries.firstOrNull { it.rotulo == r } },
            )
            MenuFiltro(
                rotulo = "Técnico",
                valor = filtroTecnico,
                opcoes = ordens.flatMap { listOfNotNull(it.tecnicoNome, it.finalizacao?.tecnicoNome) }.distinct().sorted(),
                escolher = { filtroTecnico = it },
            )
            if (unidades.size > 1) {
                MenuFiltro(
                    rotulo = "Unidade",
                    valor = filtroUnidade,
                    opcoes = unidades.map { it.nome },
                    escolher = { filtroUnidade = it },
                )
            }
            val pendentes = ordens.count { it.pendente }
            if (pendentes > 0) {
                FilterChip(
                    selected = soPendentes,
                    onClick = { soPendentes = !soPendentes },
                    label = { Text("Pendentes ($pendentes)") },
                )
            }
        }
        Spacer(Modifier.height(8.dp))

        // ---------- Pendentes para o ADM confirmar ----------
        val pendentes = ordens.filter { it.pendente }
        if (sessao.adm && pendentes.isNotEmpty() && !soPendentes && pastaAno == null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF0D9)),
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
            ) {
                Column(Modifier.padding(14.dp)) {
                    Text(
                        "Aguardando sua confirmação (${pendentes.size})",
                        fontWeight = FontWeight.SemiBold,
                        color = Laranja,
                    )
                    pendentes.forEach {
                        Text(
                            "OS nº %04d · %s — editada por %s".format(it.numero, it.cliente, it.propostaPorNome),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { aberta = it.numero }
                                .padding(vertical = 6.dp),
                            color = Color(0xFF3D2600),
                        )
                    }
                }
            }
        }

        val b = normalizar(busca)
        val filtrando = b.isNotEmpty() || dia != null || soPendentes || filtroStatus != null ||
            filtroTecnico != null || filtroUnidade != null
        val lista = ordens
            .filter { !soPendentes || it.pendente }
            .filter { filtroStatus == null || it.status == filtroStatus }
            .filter { t -> filtroTecnico == null || t.tecnicoNome == filtroTecnico || t.finalizacao?.tecnicoNome == filtroTecnico }
            .filter { filtroUnidade == null || it.unidadeNome == filtroUnidade }
            .filter { dia == null || it.data == dia }
            .filter {
                b.isEmpty() || listOf(it.cliente, it.aeronave, it.serie, "%04d".format(it.numero))
                    .any { campo -> normalizar(campo).contains(b) }
            }
            .sortedWith(compareByDescending<OrdemServico> { it.data }.thenByDescending { it.numero })

        if (ordens.isEmpty()) Text("Nenhuma ordem de serviço registrada ainda.")
        else if (lista.isEmpty()) Text("Nada encontrado.")

        if (pastaAno == null) {
            Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = visao == "data", onClick = { visao = "data" }, label = { Text("Por data") })
                FilterChip(selected = visao == "aeronave", onClick = { visao = "aeronave" }, label = { Text("Por aeronave") })
            }
        }

        when {
            // Uma linha por aeronave (nº de série): toque abre o histórico completo
            visao == "aeronave" && pastaAno == null -> {
                ListaAeronaves(lista) { historicoSerie = it }
            }
            // Buscando/filtrando: resultado direto, sem pastas
            filtrando -> {
                Text("${lista.size} resultado(s)", style = MaterialTheme.typography.bodySmall)
                lista.forEach { o -> CartaoOs(o) { aberta = o.numero; aviso = null } }
            }
            // Dentro do mês: as OS
            pastaMes != null -> {
                GradeArquivos(lista.filter { chaveMes(it.data) == pastaMes }) { aberta = it; aviso = null }
            }
            // Dentro do ano: pastas dos meses
            pastaAno != null -> {
                val meses = lista.filter { chaveMes(it.data).startsWith(pastaAno!!) }.groupBy { chaveMes(it.data) }
                GradePastas(meses.map { (k, l) -> Triple(k, nomeMes(l.first().data).substringBefore(" de "), l.size) }) {
                    pastaMes = it
                }
            }
            // Raiz: pastas dos anos que têm OS
            else -> {
                val anos = lista.groupBy { chaveMes(it.data).take(4) }
                GradePastas(anos.map { (k, l) -> Triple(k, k, l.size) }) { pastaAno = it }
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    if (escolhendoDia) {
        val estado = rememberDatePickerState(initialSelectedDateMillis = dia)
        DatePickerDialog(
            onDismissRequest = { escolhendoDia = false },
            confirmButton = {
                TextButton(onClick = {
                    dia = estado.selectedDateMillis
                    escolhendoDia = false
                }) { Text("Filtrar") }
            },
            dismissButton = { TextButton(onClick = { escolhendoDia = false }) { Text("Cancelar") } },
        ) { DatePicker(estado) }
    }
}

/** OS abertas, agrupadas por status: o ADM vê de longe o que falta em cada aeronave. */
@Composable
private fun ListaAndamento(ordens: List<OrdemServico>, sessao: Sessao, voltar: () -> Unit, abrir: (Int) -> Unit) {
    var unidade by rememberSaveable { mutableStateOf<String?>(null) }
    TelaComVoltar("OS em andamento", voltar) {
        val nomesUnidades = ordens.filter { it.status.aberta }.map { it.unidadeNome }.filter { it.isNotBlank() }.distinct().sorted()
        if (nomesUnidades.size > 1) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(selected = unidade == null, onClick = { unidade = null }, label = { Text("Todas") })
                nomesUnidades.forEach { u ->
                    FilterChip(selected = unidade == u, onClick = { unidade = u }, label = { Text(u) })
                }
            }
        }
        val abertas = ordens.filter { it.status.aberta && (unidade == null || it.unidadeNome == unidade) }
        val atrasadas = abertas.count { it.finalizacao == null && Inteligencia.atrasada(it) }
        if (atrasadas > 0) {
            Text(
                "$atrasadas OS atrasada(s): mais de ${Inteligencia.ATRASO_DIAS_UTEIS} dias úteis na oficina",
                color = MaterialTheme.colorScheme.error,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Text(
            if (abertas.isEmpty()) "Nenhuma OS em andamento."
            else "${abertas.size} OS na oficina · ${abertas.count { it.status == StatusOs.Pronto }} prontas para entrega",
            style = MaterialTheme.typography.bodyMedium,
        )
        StatusOs.entries.filter { it.aberta }.forEach { st ->
            val doStatus = abertas.filter { it.status == st }.sortedBy { it.data }
            if (doStatus.isNotEmpty()) {
                Row(Modifier.padding(top = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    SeloStatus(st)
                    Spacer(Modifier.width(8.dp))
                    Text("${doStatus.size}", fontWeight = FontWeight.SemiBold)
                }
                doStatus.forEach { o ->
                    Card(onClick = { abrir(o.numero) }, modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                        Column(Modifier.padding(14.dp)) {
                            Text(
                                "OS nº %04d · %s".format(o.numero, o.cliente),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text("${o.aeronave} · série ${o.serie.ifBlank { "—" }}")
                            val uteis = Inteligencia.diasNaOficina(o)
                            Text(
                                "${o.unidadeNome} · entrada ${formatarData(o.data)} · " +
                                    if (uteis == 0) "hoje" else "$uteis dia(s) útil(eis)",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            SelosAlerta(o)
                            o.historico.lastOrNull()?.obs?.takeIf { it.isNotBlank() }?.let {
                                Text("“$it”", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** Escolher o novo status e dizer o que falta. */
@Composable
private fun DialogoStatus(atual: StatusOs, opcoes: List<StatusOs>, cancelar: () -> Unit, salvar: (StatusOs, String) -> Unit) {
    var st by remember { mutableStateOf(atual) }
    var obs by remember { mutableStateOf("") }
    var erro by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = cancelar,
        title = { Text("Mudar status") },
        text = {
            Column {
                if (opcoes == StatusOs.antesDaAutorizacao) {
                    Text("Aguardando o cliente aprovar o orçamento: só triagem até lá.", style = MaterialTheme.typography.bodySmall)
                }
                opcoes.forEach { s ->
                    Row(
                        Modifier.fillMaxWidth().clickable { st = s }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.material3.RadioButton(selected = st == s, onClick = { st = s })
                        Text(s.rotulo)
                    }
                }
                OutlinedTextField(
                    value = obs,
                    onValueChange = { obs = it },
                    label = { Text("O que falta / observação") },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
                erro?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = { erro = try { salvar(st, obs); null } catch (e: ErroServidor) { e.message } }) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = cancelar) { Text("Cancelar") } },
    )
}

@Composable
private fun CartaoOs(o: OrdemServico, abrir: () -> Unit) {
    Card(onClick = abrir, modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "OS nº %04d · %s".format(o.numero, formatarData(o.data)),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                if (o.pendente) Text("EDIÇÃO PENDENTE ", color = Laranja, style = MaterialTheme.typography.labelSmall)
                SeloStatus(o.status)
            }
            Text("${o.cliente} — ${o.aeronave}")
            Text(
                listOfNotNull(
                    o.serie.takeIf { it.isNotBlank() }?.let { "Série $it" },
                    o.unidadeNome.takeIf { it.isNotBlank() },
                    o.categoria.takeIf { it.isNotBlank() },
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
            )
            SelosAlerta(o)
            Text(
                "${o.tipo.rotulo} · ${o.tecnicoNome}",
                style = MaterialTheme.typography.bodySmall,
                color = if (o.tipo == TipoManutencao.Corretiva) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun DetalheRegistro(
    os: OrdemServico,
    sessao: Sessao,
    aviso: String?,
    voltar: () -> Unit,
    editar: () -> Unit,
    mudarStatus: () -> Unit,
    finalizar: () -> Unit,
    entregar: () -> Unit,
    historico: Int,
    abrirHistorico: () -> Unit,
    confirmar: () -> Unit,
    recusar: () -> Unit,
    transferir: () -> Unit,
    financeiro: @Composable () -> Unit = {},
) {
    TelaComVoltar("OS nº %04d".format(os.numero), voltar) {
        aviso?.let {
            Text(it, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(bottom = 12.dp))
        }
        val p = os.proposta
        if (p != null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF0D9)),
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Edição pendente", fontWeight = FontWeight.Bold, color = Laranja)
                    Text(
                        "Enviada por ${os.propostaPorNome} em ${dataHora(os.propostaEm)}, " +
                            "assinada por ${p.tecnicoNome}.",
                        color = Color(0xFF3D2600),
                    )
                    Text("O que muda:", fontWeight = FontWeight.SemiBold, color = Color(0xFF3D2600))
                    mudancas(os, p).forEach { Text("• $it", color = Color(0xFF3D2600)) }
                    if (sessao.adm) {
                        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = confirmar) { Text("Confirmar edição") }
                            OutlinedButton(onClick = recusar) { Text("Recusar") }
                        }
                    } else {
                        Text(
                            "Aguardando o administrador confirmar. Abaixo, a OS como está valendo.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF3D2600),
                        )
                    }
                }
            }
        }
        DetalheOs(os)
        financeiro()
        if (os.editadaPorNome.isNotBlank()) {
            Item(
                "Última edição",
                "${os.editadaPorNome} em ${dataHora(os.editadaEm)}" +
                    if (os.confirmadaPorNome.isNotBlank()) "\nConfirmada por ${os.confirmadaPorNome}" else "",
            )
        }
        if (os.status.aberta) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Andamento", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        SeloStatus(os.status)
                    }
                    Text("Unidade: ${os.unidadeNome}", style = MaterialTheme.typography.bodyMedium)
                    if (Inteligencia.atrasada(os)) {
                        Text(
                            "Atrasada: ${Inteligencia.diasNaOficina(os)} dias úteis na oficina " +
                                "(limite ${Inteligencia.ATRASO_DIAS_UTEIS}). Causa provável: ${Inteligencia.causaAtraso(os)}.",
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    OutlinedButton(onClick = transferir, modifier = Modifier.fillMaxWidth()) { Text("Transferir de unidade") }
                    if (os.status != StatusOs.Pronto) {
                        OutlinedButton(onClick = mudarStatus, modifier = Modifier.fillMaxWidth()) { Text("Mudar status") }
                        if (os.autorizada) {
                            Button(onClick = finalizar, modifier = Modifier.fillMaxWidth()) { Text("Finalizar serviço") }
                        } else {
                            Text(
                                "Na fila: a manutenção começa depois que o cliente aprovar o orçamento.",
                                color = Color(0xFF6B4E00),
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    } else {
                        Button(onClick = entregar, modifier = Modifier.fillMaxWidth()) {
                            Text("Entregar ao cliente (assinatura)")
                        }
                    }
                }
            }
        }
        if (os.serie.isNotBlank()) {
            OutlinedButton(onClick = abrirHistorico, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                Text("Histórico desta aeronave ($historico OS)")
            }
        }
        Spacer(Modifier.height(12.dp))
        BotoesPdf(os, sessao)
        Spacer(Modifier.height(12.dp))
        OutlinedButton(onClick = editar, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Text(if (os.pendente) "Editar dados de entrada de novo" else "Editar dados de entrada")
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** Lista legível do que a edição pendente altera. */
private fun mudancas(a: OrdemServico, b: OrdemServico): List<String> {
    fun pecas(o: OrdemServico) =
        if (o.pecas.isEmpty()) "nenhuma" else o.pecas.joinToString(", ") { "${it.quantidade}× ${it.nome}" }
    val l = mutableListOf<String>()
    if (a.data != b.data) l += "Data: ${formatarData(a.data)} → ${formatarData(b.data)}"
    if (a.aeronave != b.aeronave) l += "Aeronave: ${a.aeronave} → ${b.aeronave}"
    if (a.cliente != b.cliente) l += "Cliente: ${a.cliente} → ${b.cliente}"
    if (a.tipo != b.tipo) l += "Manutenção: ${a.tipo.rotulo} → ${b.tipo.rotulo}"
    if (a.problema != b.problema) l += "Problema: ${a.problema.ifBlank { "—" }} → ${b.problema.ifBlank { "—" }}"
    if (pecas(a) != pecas(b)) l += "Peças: ${pecas(a)} → ${pecas(b)}"
    if (a.tecnicoNome != b.tecnicoNome) l += "Mecânico: ${a.tecnicoNome} → ${b.tecnicoNome}"
    if (l.isEmpty()) l += "Nenhum campo alterado (apenas nova assinatura)"
    return l
}

/** Botão que abre a lista de opções de um filtro ("Todos" limpa). */
@Composable
private fun MenuFiltro(rotulo: String, valor: String?, opcoes: List<String>, escolher: (String?) -> Unit) {
    var aberto by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = valor != null,
            onClick = { aberto = true },
            label = { Text(if (valor == null) "$rotulo: todos ▾" else "$valor ▾") },
        )
        DropdownMenu(expanded = aberto, onDismissRequest = { aberto = false }) {
            DropdownMenuItem(text = { Text("Todos") }, onClick = { escolher(null); aberto = false })
            opcoes.forEach { o ->
                DropdownMenuItem(text = { Text(o) }, onClick = { escolher(o); aberto = false })
            }
        }
    }
}

/** Tudo o que já foi feito numa aeronave, pelo nº de série. */
@Composable
private fun HistoricoAeronave(serie: String, todas: List<OrdemServico>, voltar: () -> Unit, abrir: (Int) -> Unit) {
    val lista = todas.filter { normalizar(it.serie) == normalizar(serie) }.sortedByDescending { it.data }
    TelaComVoltar("Histórico da aeronave", voltar) {
        val ultima = lista.firstOrNull()
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(ultima?.aeronave ?: "", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("Nº de série: $serie")
                Text("Cliente: ${lista.map { it.cliente }.distinct().joinToString(", ")}")
            }
        }
        val minutos = lista.sumOf { it.finalizacao?.minutosMaoDeObra ?: 0 }
        val pecas = (lista.flatMap { it.pecas } + lista.flatMap { it.finalizacao?.pecasExtras ?: emptyList() })
            .groupBy { normalizar(it.nome) }
            .map { (_, l) -> Peca(l.first().nome, l.sumOf { it.quantidade }) }
            .sortedByDescending { it.quantidade }
        Spacer(Modifier.height(12.dp))
        Item(
            "Resumo",
            "${lista.size} OS · ${lista.count { it.tipo == TipoManutencao.Preventiva }} preventivas · " +
                "${lista.count { it.tipo == TipoManutencao.Corretiva }} corretivas\n" +
                "Mão de obra total: ${formatarHoras(minutos)}",
        )
        if (pecas.isNotEmpty()) {
            Item("Peças já trocadas nesta aeronave", pecas.joinToString("\n") { "${it.quantidade}× ${it.nome}" })
        }
        Titulo("Ordens de serviço")
        lista.forEach { o -> CartaoOs(o) { abrir(o.numero) } }
        Spacer(Modifier.height(24.dp))
    }
}

/** Selos de atraso e retorno no cartão da OS. */
@Composable
fun SelosAlerta(o: OrdemServico) {
    val atraso = o.finalizacao == null && o.status.aberta && Inteligencia.atrasada(o)
    if (!atraso && !o.retorno && o.alertas.isEmpty()) return
    Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (atraso) Selo("ATRASADA · ${Inteligencia.causaAtraso(o)}", Color(0xFFFFDAD6), Color(0xFF8C1D18))
        if (o.retorno) Selo("RETORNO", Color(0xFFFFE2C2), Color(0xFF7A3E00))
        else if (o.alertas.isNotEmpty()) Selo("ALERTA", Color(0xFFFFE2C2), Color(0xFF7A3E00))
    }
}

@Composable
private fun Selo(texto: String, fundo: Color, cor: Color) {
    Text(
        texto,
        color = cor,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .background(fundo, androidx.compose.foundation.shape.RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

/** Ícone de pasta desenhado (como as pastas do computador). */
@Composable
fun IconePasta(cor: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val aba = Path().apply {
            moveTo(0f, h * 0.18f); lineTo(w * 0.38f, h * 0.18f); lineTo(w * 0.46f, h * 0.30f); lineTo(0f, h * 0.30f); close()
        }
        drawPath(aba, cor.copy(alpha = 0.75f))
        drawRoundRect(cor, topLeft = Offset(0f, h * 0.28f), size = Size(w, h * 0.66f), cornerRadius = CornerRadius(w * 0.06f))
        drawRoundRect(
            Color.White.copy(alpha = 0.18f), topLeft = Offset(0f, h * 0.28f),
            size = Size(w, h * 0.12f), cornerRadius = CornerRadius(w * 0.06f),
        )
    }
}

/** Grade de pastas (anos ou meses). [itens]: chave, nome, quantidade de OS. */
@Composable
private fun GradePastas(itens: List<Triple<String, String, Int>>, abrir: (String) -> Unit) {
    itens.chunked(3).forEach { linha ->
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            linha.forEach { (chave, nome, qtd) ->
                Column(
                    Modifier
                        .weight(1f)
                        .clickable { abrir(chave) }
                        .padding(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    IconePasta(Color(0xFF1877F2), Modifier.size(72.dp, 60.dp))
                    Text(nome, fontWeight = FontWeight.SemiBold)
                    Text("$qtd OS", style = MaterialTheme.typography.bodySmall)
                }
            }
            repeat(3 - linha.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** OS do mês, cada uma como um arquivo dentro da pasta. */
@Composable
private fun GradeArquivos(lista: List<OrdemServico>, abrir: (Int) -> Unit) {
    lista.chunked(2).forEach { linha ->
        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            linha.forEach { o ->
                Card(onClick = { abrir(o.numero) }, modifier = Modifier.weight(1f)) {
                    Column(Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconePasta(Color(0xFFE8A13A), Modifier.size(30.dp, 26.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("OS nº %04d".format(o.numero), fontWeight = FontWeight.Bold)
                        }
                        Text(o.cliente, maxLines = 1, style = MaterialTheme.typography.bodyMedium)
                        Text("${formatarData(o.data)} · ${o.unidadeNome}", style = MaterialTheme.typography.bodySmall, maxLines = 1)
                        Spacer(Modifier.height(4.dp))
                        SeloStatus(o.status)
                        SelosAlerta(o)
                    }
                }
            }
            if (linha.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

/** Transferir o drone para outra unidade (motivo obrigatório). */
@Composable
private fun DialogoTransferir(
    unidades: List<Unidade>,
    atual: String,
    cancelar: () -> Unit,
    salvar: (String, String) -> Unit,
) {
    var destino by remember { mutableStateOf(unidades.firstOrNull { it.id != atual }?.id ?: "") }
    var obs by remember { mutableStateOf("") }
    var erro by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = cancelar,
        title = { Text("Transferir de unidade") },
        text = {
            Column {
                unidades.filter { it.id != atual }.forEach { u ->
                    Row(
                        Modifier.fillMaxWidth().clickable { destino = u.id }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.material3.RadioButton(selected = destino == u.id, onClick = { destino = u.id })
                        Text(u.nome)
                    }
                }
                OutlinedTextField(
                    value = obs,
                    onValueChange = { obs = it },
                    label = { Text("Motivo da transferência") },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
                erro?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                erro = try { salvar(destino, obs); null } catch (e: ErroServidor) { e.message }
            }) { Text("Transferir") }
        },
        dismissButton = { TextButton(onClick = cancelar) { Text("Cancelar") } },
    )
}

/** Todas as aeronaves que já passaram pela oficina, a mais recente primeiro. */
@Composable
private fun ListaAeronaves(lista: List<OrdemServico>, abrir: (String) -> Unit) {
    val grupos = lista.filter { it.serie.isNotBlank() }
        .groupBy { normalizar(it.serie) }
        .values
        .sortedByDescending { l -> l.maxOf { it.data } }
    Text("${grupos.size} aeronave(s)", style = MaterialTheme.typography.bodySmall)
    grupos.forEach { l ->
        val ultima = l.maxBy { it.data }
        val aberta = l.firstOrNull { it.status.aberta }
        Card(onClick = { abrir(ultima.serie) }, modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
            Column(Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${ultima.aeronave} · ${ultima.serie}", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    if (aberta != null) SeloStatus(aberta.status)
                }
                Text(l.map { it.cliente }.distinct().joinToString(", "), style = MaterialTheme.typography.bodyMedium)
                Text(
                    "${l.size} OS · última entrada ${formatarData(ultima.data)}" +
                        (l.count { it.retorno }.takeIf { it > 0 }?.let { " · $it retorno(s)" } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}
