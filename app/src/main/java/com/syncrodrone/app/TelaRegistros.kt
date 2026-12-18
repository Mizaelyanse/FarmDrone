package com.syncrodrone.app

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
    var abertos by rememberSaveable { mutableStateOf(listOf<String>()) }
    var fechados by rememberSaveable { mutableStateOf(listOf<String>()) }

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
            confirmar = { servidor.confirmarEdicao(sessao, os.numero); recarregar(); aviso = "Edição confirmada." },
            recusar = { servidor.recusarEdicao(sessao, os.numero); recarregar(); aviso = "Edição recusada. A OS continua como estava." },
            excluir = { servidor.excluirOrdem(sessao, os.numero); recarregar(); aberta = null; aviso = null },
        )
        if (mudandoStatus) {
            DialogoStatus(os.status, cancelar = { mudandoStatus = false }) { st, obs ->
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

    TelaComVoltar("Registros", voltar) {
        // ---------- Busca ----------
        OutlinedTextField(
            value = busca,
            onValueChange = { busca = it },
            label = { Text("Buscar cliente, aeronave, série ou nº") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            Modifier.padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val d = dia
            if (d == null) {
                OutlinedButton(onClick = { escolhendoDia = true }) { Text("Filtrar por data") }
            } else {
                InputChip(
                    selected = true,
                    onClick = { dia = null },
                    label = { Text("Dia ${formatarData(d)}  ✕") },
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
        Row(
            Modifier.padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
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
        }
        Spacer(Modifier.height(8.dp))

        // ---------- Pendentes para o ADM confirmar ----------
        val pendentes = ordens.filter { it.pendente }
        if (sessao.adm && pendentes.isNotEmpty() && !soPendentes) {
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

        // ---------- Lista por mês ----------
        val b = normalizar(busca)
        val filtrando = b.isNotEmpty() || dia != null || soPendentes || filtroStatus != null || filtroTecnico != null
        val lista = ordens
            .filter { !soPendentes || it.pendente }
            .filter { filtroStatus == null || it.status == filtroStatus }
            .filter { t -> filtroTecnico == null || t.tecnicoNome == filtroTecnico || t.finalizacao?.tecnicoNome == filtroTecnico }
            .filter { dia == null || it.data == dia }
            .filter {
                b.isEmpty() || listOf(it.cliente, it.aeronave, it.serie, "%04d".format(it.numero))
                    .any { campo -> normalizar(campo).contains(b) }
            }
            .sortedWith(compareByDescending<OrdemServico> { it.data }.thenByDescending { it.numero })

        if (ordens.isEmpty()) Text("Nenhuma ordem de serviço registrada ainda.")
        else if (lista.isEmpty()) Text("Nada encontrado.")

        val meses = lista.groupBy { chaveMes(it.data) }
        val primeiro = meses.keys.firstOrNull()
        meses.forEach { (chave, doMes) ->
            // O mês mais recente começa aberto; buscando, todos abrem
            val aberto = filtrando || chave in abertos || (chave == primeiro && chave !in fechados)
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable {
                        if (aberto) { fechados = fechados + chave; abertos = abertos - chave }
                        else { abertos = abertos + chave; fechados = fechados - chave }
                    }
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(if (aberto) "▾" else "▸", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.width(8.dp))
                Text(
                    nomeMes(doMes.first().data),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    if (doMes.size == 1) "1 OS" else "${doMes.size} OS",
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            if (aberto) doMes.forEach { o -> CartaoOs(o) { aberta = o.numero; aviso = null } }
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
    TelaComVoltar("OS em andamento", voltar) {
        val abertas = ordens.filter { it.status.aberta }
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
                            val dias = ((System.currentTimeMillis() - o.data) / 86_400_000L).coerceAtLeast(0)
                            Text(
                                "Entrada ${formatarData(o.data)} · " + if (dias == 0L) "hoje" else "há $dias dia(s)",
                                style = MaterialTheme.typography.bodySmall,
                            )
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
private fun DialogoStatus(atual: StatusOs, cancelar: () -> Unit, salvar: (StatusOs, String) -> Unit) {
    var st by remember { mutableStateOf(atual) }
    var obs by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = cancelar,
        title = { Text("Mudar status") },
        text = {
            Column {
                StatusOs.manuais.forEach { s ->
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
            }
        },
        confirmButton = { TextButton(onClick = { salvar(st, obs) }) { Text("Salvar") } },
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
            if (o.serie.isNotBlank()) Text("Série ${o.serie}", style = MaterialTheme.typography.bodySmall)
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
    excluir: () -> Unit,
) {
    var excluindo by remember { mutableStateOf(false) }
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
                    if (os.status != StatusOs.Pronto) {
                        OutlinedButton(onClick = mudarStatus, modifier = Modifier.fillMaxWidth()) { Text("Mudar status") }
                        Button(onClick = finalizar, modifier = Modifier.fillMaxWidth()) { Text("Finalizar serviço") }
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
        if (sessao.adm) {
            OutlinedButton(onClick = { excluindo = true }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Text("Excluir OS", color = MaterialTheme.colorScheme.error)
            }
        }
        Spacer(Modifier.height(24.dp))
    }
    if (excluindo) {
        AlertDialog(
            onDismissRequest = { excluindo = false },
            title = { Text("Excluir OS nº %04d?".format(os.numero)) },
            text = { Text("Essa ação não pode ser desfeita.") },
            confirmButton = { TextButton(onClick = { excluindo = false; excluir() }) { Text("Excluir") } },
            dismissButton = { TextButton(onClick = { excluindo = false }) { Text("Cancelar") } },
        )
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
