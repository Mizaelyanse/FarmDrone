package com.syncrodrone.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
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

internal val PtBr = Locale("pt", "BR")
internal val Laranja = Color(0xFFB25E00)

/** "2026-12" e "Dezembro de 2026" a partir da data do serviço. */
internal fun chaveMes(millis: Long) =
    SimpleDateFormat("yyyy-MM", PtBr).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(millis)

internal fun nomeMes(millis: Long) =
    SimpleDateFormat("MMMM 'de' yyyy", PtBr).apply { timeZone = TimeZone.getTimeZone("UTC") }
        .format(millis).replaceFirstChar { it.uppercase() }

internal fun dataHora(millis: Long) = SimpleDateFormat("dd/MM/yyyy 'às' HH:mm", PtBr).format(millis)

/** OS da empresa em abas: Andamento (abertas, por cor), Registros (entregues, em pastas) e Aeronaves. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TelaRegistros(
    servidor: Servidor,
    sessao: Sessao,
    voltar: () -> Unit,
    abaInicial: String = "registros", // "andamento", "registros" ou "aeronaves"
    abrirInicial: Int? = null,
) {
    var aba by rememberSaveable { mutableStateOf(abaInicial) }
    var ordens by remember { mutableStateOf(servidor.ordens(sessao)) }
    var aberta by rememberSaveable { mutableStateOf(abrirInicial) }
    // Tela aberta por cima do detalhe: "editar", "finalizar" ou "entregar"
    var sub by rememberSaveable { mutableStateOf<String?>(null) }
    var mudandoStatus by remember { mutableStateOf(false) }
    var historicoSerie by rememberSaveable { mutableStateOf<String?>(null) }
    var aviso by rememberSaveable { mutableStateOf<String?>(null) }
    var busca by rememberSaveable { mutableStateOf("") }
    var dia by rememberSaveable { mutableStateOf<Long?>(null) }
    var filtroTecnico by rememberSaveable { mutableStateOf<String?>(null) }
    var escolhendoDia by remember { mutableStateOf(false) }
    var filtroUnidade by rememberSaveable { mutableStateOf<String?>(null) }
    // Pastas: ano ("2026") e mês ("2026-12") abertos
    var pastaAno by rememberSaveable { mutableStateOf<String?>(null) }
    var pastaMes by rememberSaveable { mutableStateOf<String?>(null) }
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
            registrar = { servidor.registrarAcesso(sessao, it, os.numero) },
            rapido = { st, obs ->
                try {
                    servidor.mudarStatus(sessao, os.numero, st, obs); recarregar(); aviso = "Status: ${st.rotulo}"; null
                } catch (e: ErroServidor) { e.message }
            },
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

    // Voltar sai do mês, depois do ano, depois da tela
    BackHandler(enabled = aba == "registros" && pastaAno != null) { if (pastaMes != null) pastaMes = null else pastaAno = null }
    val unidades = remember { servidor.unidades(sessao.empresa) }
    val abertas = ordens.filter { it.status.aberta }
    // Registro = biblioteca: só OS já entregues (não se altera mais nada)
    val encerradas = ordens.filter { !it.status.aberta }
    val titulo = when {
        aba != "registros" -> "Ordens de serviço"
        pastaMes != null -> nomeMes(ordens.firstOrNull { chaveMes(it.data) == pastaMes }?.data ?: 0)
        pastaAno != null -> "Registros $pastaAno"
        else -> "Registros"
    }
    TelaComVoltar(
        titulo,
        { if (aba == "registros" && pastaMes != null) pastaMes = null else if (aba == "registros" && pastaAno != null) pastaAno = null else voltar() },
    ) {
        // ---------- Abas ----------
        if (pastaAno == null || aba != "registros") {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 8.dp).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(selected = aba == "andamento", onClick = { aba = "andamento" }, label = { Text("Andamento (${abertas.size})") })
                FilterChip(selected = aba == "registros", onClick = { aba = "registros" }, label = { Text("Registros (${encerradas.size})") })
                FilterChip(selected = aba == "aeronaves", onClick = { aba = "aeronaves" }, label = { Text("Aeronaves") })
            }
        }

        // ---------- Busca (Registros e Aeronaves; o Andamento é só as pastas) ----------
        if (aba != "andamento") OutlinedTextField(
            value = busca,
            onValueChange = { busca = it },
            label = { Text("Buscar cliente, aeronave, série ou nº") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        val b = normalizar(busca)
        fun casa(o: OrdemServico) = b.isEmpty() ||
            listOf(o.cliente, o.aeronave, o.serie, "%04d".format(o.numero)).any { campo -> normalizar(campo).contains(b) }

        when (aba) {
            "andamento" -> {
                // ---------- Pendentes para o ADM confirmar ----------
                val pendentes = abertas.filter { it.pendente }
                if (sessao.adm && pendentes.isNotEmpty()) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF0D9)),
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            Text("Aguardando sua confirmação (${pendentes.size})", fontWeight = FontWeight.SemiBold, color = Laranja)
                            pendentes.forEach {
                                Text(
                                    "OS nº %04d · %s — editada por %s".format(it.numero, it.cliente, it.propostaPorNome),
                                    modifier = Modifier.fillMaxWidth().clickable { aberta = it.numero }.padding(vertical = 6.dp),
                                    color = Color(0xFF3D2600),
                                )
                            }
                        }
                    }
                }
                ConteudoAndamento(abertas) { aberta = it; aviso = null }
            }
            "aeronaves" -> {
                Spacer(Modifier.height(8.dp))
                ListaAeronaves(ordens.filter { casa(it) }) { historicoSerie = it }
            }
            else -> {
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
                        rotulo = "Técnico",
                        valor = filtroTecnico,
                        opcoes = encerradas.flatMap { listOfNotNull(it.tecnicoNome, it.finalizacao?.tecnicoNome) }.distinct().sorted(),
                        escolher = { filtroTecnico = it },
                    )
                    if (unidades.size > 1) {
                        MenuFiltro(rotulo = "Unidade", valor = filtroUnidade, opcoes = unidades.map { it.nome }, escolher = { filtroUnidade = it })
                    }
                }
                Spacer(Modifier.height(8.dp))
                val filtrando = b.isNotEmpty() || dia != null || filtroTecnico != null || filtroUnidade != null
                val lista = encerradas
                    .filter { t -> filtroTecnico == null || t.tecnicoNome == filtroTecnico || t.finalizacao?.tecnicoNome == filtroTecnico }
                    .filter { filtroUnidade == null || it.unidadeNome == filtroUnidade }
                    .filter { dia == null || it.data == dia }
                    .filter { casa(it) }
                    .sortedWith(compareByDescending<OrdemServico> { it.data }.thenByDescending { it.numero })

                if (sessao.adm && lista.isNotEmpty()) {
                    BotaoExportar(
                        if (filtrando) "Exportar planilha (${lista.size} OS filtradas)" else "Exportar planilha (todas as ${lista.size} OS)",
                        "SYNCRONAG-ordens.csv",
                        Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        registrar = { servidor.registrarAcesso(sessao, it) },
                    ) { Planilha.ordens(lista) }
                }
                if (encerradas.isEmpty()) Text("Nenhuma OS entregue ainda. As OS chegam aqui depois da retirada da aeronave.")
                else if (lista.isEmpty()) Text("Nada encontrado.")

                when {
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
