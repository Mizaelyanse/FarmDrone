package com.syncrodrone.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
fun TelaRegistros(servidor: Servidor, sessao: Sessao, voltar: () -> Unit) {
    var ordens by remember { mutableStateOf(servidor.ordens(sessao)) }
    var aberta by rememberSaveable { mutableStateOf<Int?>(null) }
    var editando by rememberSaveable { mutableStateOf(false) }
    var aviso by rememberSaveable { mutableStateOf<String?>(null) }
    var busca by rememberSaveable { mutableStateOf("") }
    var dia by rememberSaveable { mutableStateOf<Long?>(null) }
    var soPendentes by rememberSaveable { mutableStateOf(false) }
    var escolhendoDia by remember { mutableStateOf(false) }
    var abertos by rememberSaveable { mutableStateOf(listOf<String>()) }
    var fechados by rememberSaveable { mutableStateOf(listOf<String>()) }

    fun recarregar() { ordens = servidor.ordens(sessao) }

    val os = ordens.firstOrNull { it.numero == aberta }
    if (os != null && editando) {
        BackHandler { editando = false }
        TelaOrdemServico(
            servidor, sessao,
            voltar = { editando = false },
            editando = os,
            aoEditar = { pendente ->
                editando = false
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
            editar = { aviso = null; editando = true },
            confirmar = { servidor.confirmarEdicao(sessao, os.numero); recarregar(); aviso = "Edição confirmada." },
            recusar = { servidor.recusarEdicao(sessao, os.numero); recarregar(); aviso = "Edição recusada. A OS continua como estava." },
            excluir = { servidor.excluirOrdem(sessao, os.numero); recarregar(); aberta = null; aviso = null },
        )
        return
    }

    TelaComVoltar("Registros", voltar) {
        // ---------- Busca ----------
        OutlinedTextField(
            value = busca,
            onValueChange = { busca = it },
            label = { Text("Buscar cliente, aeronave ou nº") },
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
        val filtrando = b.isNotEmpty() || dia != null || soPendentes
        val lista = ordens
            .filter { !soPendentes || it.pendente }
            .filter { dia == null || it.data == dia }
            .filter {
                b.isEmpty() || listOf(it.cliente, it.aeronave, "%04d".format(it.numero))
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
                if (o.pendente) Text("PENDENTE", color = Laranja, style = MaterialTheme.typography.labelMedium)
            }
            Text("${o.cliente} — ${o.aeronave}")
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
        Spacer(Modifier.height(12.dp))
        BotoesPdf(os, sessao.empresaNome)
        Spacer(Modifier.height(12.dp))
        Button(onClick = editar, modifier = Modifier.fillMaxWidth().height(50.dp)) {
            Text(if (os.pendente) "Editar de novo" else "Editar OS")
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
