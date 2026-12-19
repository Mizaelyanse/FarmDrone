package com.syncrodrone.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** OS abertas, agrupadas por status: o ADM vê de longe o que falta em cada aeronave. */
@Composable
internal fun ListaAndamento(ordens: List<OrdemServico>, sessao: Sessao, voltar: () -> Unit, abrir: (Int) -> Unit) {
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
        val prazo = LocalRegras.current.prazoAtraso
        val atrasadas = abertas.count { it.finalizacao == null && Inteligencia.atrasada(it, prazo = prazo) }
        if (atrasadas > 0) {
            Text(
                "$atrasadas OS atrasada(s): mais de $prazo dias úteis na oficina",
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

@Composable
internal fun CartaoOs(o: OrdemServico, abrir: () -> Unit) {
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

/** Botão que abre a lista de opções de um filtro ("Todos" limpa). */
@Composable
internal fun MenuFiltro(rotulo: String, valor: String?, opcoes: List<String>, escolher: (String?) -> Unit) {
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
internal fun HistoricoAeronave(serie: String, todas: List<OrdemServico>, voltar: () -> Unit, abrir: (Int) -> Unit) {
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
    val atraso = o.finalizacao == null && o.status.aberta && Inteligencia.atrasada(o, prazo = LocalRegras.current.prazoAtraso)
    if (!atraso && !o.retorno && o.alertas.isEmpty()) return
    Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (atraso) Selo("ATRASADA · ${Inteligencia.causaAtraso(o)}", Color(0xFFFFDAD6), Color(0xFF8C1D18))
        if (o.retorno) Selo("RETORNO", Color(0xFFFFE2C2), Color(0xFF7A3E00))
        else if (o.alertas.isNotEmpty()) Selo("ALERTA", Color(0xFFFFE2C2), Color(0xFF7A3E00))
    }
}

@Composable
internal fun Selo(texto: String, fundo: Color, cor: Color) {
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
internal fun GradePastas(itens: List<Triple<String, String, Int>>, abrir: (String) -> Unit) {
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
internal fun GradeArquivos(lista: List<OrdemServico>, abrir: (Int) -> Unit) {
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

/** Todas as aeronaves que já passaram pela oficina, a mais recente primeiro. */
@Composable
internal fun ListaAeronaves(lista: List<OrdemServico>, abrir: (String) -> Unit) {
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
