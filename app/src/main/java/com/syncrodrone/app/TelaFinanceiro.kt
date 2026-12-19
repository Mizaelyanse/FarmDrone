package com.syncrodrone.app

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val dhFin = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("pt", "BR"))

/** Valores da OS: só o ADM vê. Antes da aprovação: orçamento; depois de finalizar: cobrança. */
@Composable
fun CartaoFinanceiroOs(servidor: Servidor, sessao: Sessao, os: OrdemServico, mudou: (String) -> Unit) {
    if (!sessao.adm || !servidor.financeiroAtivo(sessao.empresa)) return
    val orc = os.orcamento
    val cob = os.cobranca
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFFE8F5E9), contentColor = Color(0xFF12351A)),
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Financeiro (só o administrador vê)", fontWeight = FontWeight.Bold)
            when {
                cob != null -> Cobranca(servidor, sessao, os, cob, mudou)
                orc != null && !os.autorizada -> OrcamentoEditavel(servidor, sessao, os, orc, mudou)
                orc != null && orc.aprovado -> {
                    Text("Orçamento aprovado por ${orc.aprovadoPor} (${orc.aprovadoVia}) em ${dhFin.format(orc.aprovadoEm)}.")
                    Text("Total aprovado: ${reais(orc.totalAprovado)}", fontWeight = FontWeight.SemiBold)
                    Text("A cobrança aparece quando o serviço for finalizado.", style = MaterialTheme.typography.bodySmall)
                }
                else -> Text("OS registrada antes do plugin: sem valores.", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun OrcamentoEditavel(servidor: Servidor, sessao: Sessao, os: OrdemServico, orc: Orcamento, mudou: (String) -> Unit) {
    val ctx = LocalContext.current
    val escopo = rememberCoroutineScope()
    val itens = remember(os) { servidor.precificar(sessao.empresa, os.unidadeId, os.pecas) }
    val hora = remember(os) { servidor.valorHora(sessao.empresa, os.unidadeId) }
    var horas by remember(os.numero) { mutableStateOf(if (orc.minutosEstimados > 0) "${orc.minutosEstimados / 60}" else "") }
    var minutos by remember(os.numero) { mutableStateOf(if (orc.minutosEstimados > 0) "${orc.minutosEstimados % 60}" else "") }
    var desconto by remember(os.numero) { mutableStateOf(if (orc.desconto > 0) "%.2f".format(orc.desconto).replace('.', ',') else "") }
    var erro by remember { mutableStateOf<String?>(null) }
    var aprovando by remember { mutableStateOf(false) }
    var recusando by remember { mutableStateOf(false) }
    val min = (horas.toIntOrNull() ?: 0) * 60 + (minutos.toIntOrNull() ?: 0)
    val pecas = itens.sumOf { it.total }
    val total = (pecas + hora * min / 60.0 - (lerReais(desconto) ?: 0.0)).coerceAtLeast(0.0)

    Text("Orçamento — a OS está na fila aguardando o cliente aprovar.", style = MaterialTheme.typography.bodyMedium)
    if (orc.recusado) Text("Recusado em ${dhFin.format(orc.recusadoEm)}: ${orc.recusadoMotivo}", color = MaterialTheme.colorScheme.error)
    if (orc.enviadoEm > 0) Text("Enviado ao cliente em ${dhFin.format(orc.enviadoEm)}", style = MaterialTheme.typography.bodySmall)
    itens.forEach { Text("${it.quantidade}× ${it.nome} · ${reais(it.preco)} = ${reais(it.total)}" + if (it.preco <= 0) " (sem preço no estoque)" else "") }
    if (itens.isEmpty()) Text("Sem peças na entrada.", style = MaterialTheme.typography.bodySmall)
    if (hora <= 0) Text("Defina o valor da hora desta unidade na aba Financeiro.", color = MaterialTheme.colorScheme.error)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(horas, { horas = it.filter(Char::isDigit).take(3) }, label = { Text("Horas estimadas") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
        OutlinedTextField(minutos, { minutos = it.filter(Char::isDigit).take(2) }, label = { Text("Min.") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
    }
    OutlinedTextField(desconto, { desconto = it.filter { c -> c.isDigit() || c == ',' || c == '.' } }, label = { Text("Desconto (R$)") },
        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
    Text("Mão de obra: ${formatarHoras(min)} × ${reais(hora)}/h = ${reais(hora * min / 60.0)}")
    Text("Total do orçamento: ${reais(total)}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
    erro?.let { Text(it, color = MaterialTheme.colorScheme.error) }

    fun salvar(): Boolean = try {
        servidor.definirOrcamento(sessao, os.numero, min, lerReais(desconto) ?: 0.0); erro = null; true
    } catch (e: ErroServidor) {
        erro = e.message; false
    }
    val salvarComo = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) escopo.launch {
            val atual = servidor.ordens(sessao).first { it.numero == os.numero }
            withContext(Dispatchers.IO) {
                ctx.contentResolver.openOutputStream(uri)!!.use {
                    PdfOrcamento.escrever(ctx, atual, sessao.empresaNome, sessao.empresa, itens, hora, it)
                }
            }
            Toast.makeText(ctx, "Orçamento salvo.", Toast.LENGTH_SHORT).show()
        }
    }
    Button(onClick = { if (salvar()) mudou("Orçamento salvo.") }, modifier = Modifier.fillMaxWidth()) { Text("Salvar orçamento") }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { if (salvar()) salvarComo.launch(PdfOrcamento.nomeArquivo(os)) }, modifier = Modifier.weight(1f)) {
            Text("Baixar orçamento")
        }
        OutlinedButton(
            onClick = {
                if (salvar()) escopo.launch {
                    val atual = servidor.ordens(sessao).first { it.numero == os.numero }
                    val f = withContext(Dispatchers.IO) { PdfOrcamento.gerarArquivo(ctx, atual, sessao.empresaNome, sessao.empresa, itens, hora) }
                    val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.arquivos", f)
                    servidor.marcarOrcamentoEnviado(sessao, os.numero)
                    ctx.startActivity(
                        Intent.createChooser(
                            Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, uri)
                                .putExtra(Intent.EXTRA_SUBJECT, "Orçamento OS nº %04d".format(os.numero))
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                            "Enviar orçamento ao cliente",
                        ),
                    )
                    mudou("Orçamento enviado ao cliente.")
                }
            },
            modifier = Modifier.weight(1f),
        ) { Text("Enviar ao cliente") }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { if (salvar()) aprovando = true }, modifier = Modifier.weight(1f)) { Text("Cliente aprovou") }
        OutlinedButton(onClick = { recusando = true }, modifier = Modifier.weight(1f)) { Text("Cliente recusou") }
    }

    if (aprovando) {
        var nome by remember { mutableStateOf(os.cliente) }
        var via by remember { mutableStateOf("WhatsApp") }
        var e by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { aprovando = false },
            title = { Text("Aprovação do orçamento") },
            text = {
                Column {
                    Text("Total: ${reais(total)}. Ao confirmar, a OS fica autorizada para manutenção.")
                    OutlinedTextField(nome, { nome = it }, label = { Text("Quem aprovou") }, singleLine = true)
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("WhatsApp", "Presencial", "Telefone", "E-mail").forEach { v ->
                            FilterChip(selected = via == v, onClick = { via = v }, label = { Text(v) })
                        }
                    }
                    e?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    e = try {
                        servidor.aprovarOrcamento(sessao, os.numero, nome, via); aprovando = false
                        mudou("Orçamento aprovado. OS autorizada para manutenção."); null
                    } catch (x: ErroServidor) { x.message }
                }) { Text("Confirmar aprovação") }
            },
            dismissButton = { TextButton(onClick = { aprovando = false }) { Text("Cancelar") } },
        )
    }
    if (recusando) {
        var motivo by remember { mutableStateOf("") }
        var e by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { recusando = false },
            title = { Text("Cliente recusou") },
            text = {
                Column {
                    Text("A OS continua na fila. Você pode revisar o orçamento e enviar de novo.")
                    OutlinedTextField(motivo, { motivo = it }, label = { Text("Motivo") })
                    e?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    e = try { servidor.recusarOrcamento(sessao, os.numero, motivo); recusando = false; mudou("Recusa registrada."); null } catch (x: ErroServidor) { x.message }
                }) { Text("Registrar") }
            },
            dismissButton = { TextButton(onClick = { recusando = false }) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun Cobranca(servidor: Servidor, sessao: Sessao, os: OrdemServico, c: Cobranca, mudou: (String) -> Unit) {
    var pagando by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Cobrança", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Text(
            c.situacao,
            fontWeight = FontWeight.Bold,
            color = when (c.situacao) { "Pago" -> Color(0xFF14532D); "Parcial" -> Color(0xFF7A3E00); else -> MaterialTheme.colorScheme.error },
        )
    }
    c.itens.forEach { Text("${it.quantidade}× ${it.nome} · ${reais(it.total)}") }
    Text("Mão de obra: ${formatarHoras(c.minutos)} × ${reais(c.valorHora)}/h = ${reais(c.maoDeObra)}")
    if (c.desconto > 0) Text("Desconto: − ${reais(c.desconto)}")
    Text("Total: ${reais(c.total)}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
    Text("Recebido: ${reais(c.pago)} · Saldo: ${reais(c.saldo)}")
    Text("Margem das peças: ${reais(c.pecas - c.custoPecas)}", style = MaterialTheme.typography.bodySmall)
    c.pagamentos.forEach { p ->
        Text("• ${reais(p.valor)} em ${p.forma.rotulo} · ${dhFin.format(p.em)} · ${p.porNome}" + if (p.obs.isNotBlank()) " · ${p.obs}" else "",
            style = MaterialTheme.typography.bodySmall)
    }
    if (c.saldo > 0.005) Button(onClick = { pagando = true }, modifier = Modifier.fillMaxWidth()) { Text("Registrar pagamento") }

    if (pagando) {
        var valor by remember { mutableStateOf("") }
        var forma by remember { mutableStateOf(FormaPagamento.Pix) }
        var obs by remember { mutableStateOf("") }
        var e by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { pagando = false },
            title = { Text("Registrar pagamento") },
            text = {
                Column {
                    Text("Saldo: ${reais(c.saldo)}")
                    OutlinedTextField(valor, { valor = it }, label = { Text("Valor recebido (R$)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    TextButton(onClick = { valor = "%.2f".format(c.saldo).replace('.', ',') }) { Text("Usar saldo total") }
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FormaPagamento.entries.forEach { f -> FilterChip(selected = forma == f, onClick = { forma = f }, label = { Text(f.rotulo) }) }
                    }
                    OutlinedTextField(obs, { obs = it }, label = { Text("Observação (ex.: nº do comprovante)") })
                    e?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    e = try {
                        servidor.registrarPagamento(sessao, os.numero, lerReais(valor) ?: 0.0, forma, obs)
                        pagando = false; mudou("Pagamento registrado."); null
                    } catch (x: ErroServidor) { x.message }
                }) { Text("Registrar") }
            },
            dismissButton = { TextButton(onClick = { pagando = false }) { Text("Cancelar") } },
        )
    }
}

/** Aba Financeiro (ADM): valor da hora, faturamento, recebimentos, a receber e orçamentos na fila. */
@Composable
fun TelaFinanceiro(servidor: Servidor, sessao: Sessao, voltar: () -> Unit, abrirOs: (Int) -> Unit) {
    var versao by remember { mutableIntStateOf(0) }
    val todas = remember(versao) { servidor.ordens(sessao) }
    val unidades = remember { servidor.unidades(sessao.empresa) }
    var meses by rememberSaveable { mutableIntStateOf(6) }
    var editandoHora by remember { mutableStateOf<Unidade?>(null) }
    val agora = System.currentTimeMillis()
    val dia = 86_400_000L
    val escuro = isSystemInDarkTheme()
    val azul = if (escuro) Color(0xFF338CED) else Color(0xFF257DE0)
    val laranja = if (escuro) Color(0xFFE76624) else Color(0xFFF47230)
    val desde = if (meses == 0) 0L else agora - meses * 30L * dia

    val cobradas = todas.filter { it.cobranca != null && (it.finalizacao?.assinadaEm ?: 0) >= desde }
    val pagamentos = todas.flatMap { o -> o.cobranca?.pagamentos?.map { o to it } ?: emptyList() }.filter { it.second.em >= desde }
    val aReceber = todas.filter { (it.cobranca?.saldo ?: 0.0) > 0.005 }
    val fila = todas.filter { !it.autorizada && it.status.aberta }

    TelaComVoltar("Financeiro", voltar) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(1 to "Mês", 3 to "3 meses", 6 to "6 meses", 12 to "12 meses", 0 to "Tudo").forEach { (m, r) ->
                FilterChip(selected = meses == m, onClick = { meses = m }, label = { Text(r) })
            }
        }
        BotaoExportar(
            "Exportar planilha financeira (${cobradas.size} OS)", "SYNCRONAG-financeiro.csv",
            Modifier.fillMaxWidth().padding(top = 8.dp),
            registrar = { servidor.registrarAcesso(sessao, it) },
        ) { Planilha.financeiro(cobradas) }
        Spacer(Modifier.height(12.dp))
        val faturado = cobradas.sumOf { it.cobranca!!.total }
        val recebido = pagamentos.sumOf { it.second.valor }
        val saldo = aReceber.sumOf { it.cobranca!!.saldo }
        val pecas = cobradas.sumOf { it.cobranca!!.pecas }
        val custo = cobradas.sumOf { it.cobranca!!.custoPecas }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Numero("Faturado no período", reais(faturado), Modifier.weight(1f))
            Numero("Recebido no período", reais(recebido), Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Numero("A receber (${aReceber.size} OS)", reais(saldo), Modifier.weight(1f), alerta = saldo > 0)
            Numero("Ticket médio", reais(if (cobradas.isEmpty()) 0.0 else faturado / cobradas.size), Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Numero("Margem nas peças", if (pecas > 0) "%.0f%%".format((pecas - custo) * 100 / pecas) else "—", Modifier.weight(1f))
            Numero("Orçamentos na fila", "${fila.size}", Modifier.weight(1f))
        }

        // Faturamento por mês: mão de obra e peças
        CartaoGrafico("Faturamento por mês", "Mão de obra e peças das OS finalizadas") {
            val fmt = SimpleDateFormat("yyyy-MM", Locale("pt", "BR")).apply { timeZone = TimeZone.getTimeZone("UTC") }
            val nome = SimpleDateFormat("MMM/yy", Locale("pt", "BR")).apply { timeZone = TimeZone.getTimeZone("UTC") }
            val porMes = cobradas.groupBy { fmt.format(it.finalizacao!!.assinadaEm) }.toSortedMap().toList().takeLast(12)
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                Legenda(azul, "Mão de obra"); Legenda(laranja, "Peças")
            }
            porMes.forEach { (_, l) ->
                val mao = l.sumOf { it.cobranca!!.maoDeObra }
                val pc = l.sumOf { it.cobranca!!.pecas }
                Text(nome.format(l.first().finalizacao!!.assinadaEm) + " · " + reais(mao + pc), fontWeight = FontWeight.SemiBold)
                Barras(listOf("Mão de obra" to mao), azul, ordenar = false) { reais(it) }
                Barras(listOf("Peças" to pc), laranja, ordenar = false) { reais(it) }
            }
            if (porMes.isEmpty()) Text("Nenhuma OS finalizada com valores no período.", style = MaterialTheme.typography.bodySmall)
        }
        CartaoGrafico("Por unidade", "Faturado no período") {
            Barras(cobradas.groupBy { it.unidadeNome }.map { (u, l) -> u to l.sumOf { it.cobranca!!.total } }, azul) { reais(it) }
        }
        CartaoGrafico("Por técnico", "Faturado nas OS que cada um finalizou") {
            Barras(cobradas.groupBy { it.finalizacao!!.tecnicoNome }.map { (t, l) -> t to l.sumOf { it.cobranca!!.total } }, azul) { reais(it) }
        }
        CartaoGrafico("Formas de pagamento", "Recebido no período") {
            Barras(pagamentos.groupBy { it.second.forma.rotulo }.map { (f, l) -> f to l.sumOf { it.second.valor } }, azul) { reais(it) }
        }

        Titulo("A receber")
        if (aReceber.isEmpty()) Text("Nada a receber.")
        aReceber.sortedByDescending { it.cobranca!!.saldo }.forEach { o ->
            val c = o.cobranca!!
            Row(Modifier.fillMaxWidth().clickable { abrirOs(o.numero) }.padding(vertical = 8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("OS nº %04d · %s".format(o.numero, o.cliente), fontWeight = FontWeight.SemiBold)
                    Text("${o.status.rotulo} · ${c.situacao} · total ${reais(c.total)}", style = MaterialTheme.typography.bodySmall)
                }
                Text(reais(c.saldo), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
            }
            HorizontalDivider()
        }

        Titulo("Fila: aguardando aprovação do orçamento")
        if (fila.isEmpty()) Text("Nenhuma OS aguardando.")
        fila.forEach { o ->
            val itens = servidor.precificar(sessao.empresa, o.unidadeId, o.pecas)
            val hora = servidor.valorHora(sessao.empresa, o.unidadeId)
            val orc = o.orcamento ?: Orcamento()
            val total = itens.sumOf { it.total } + hora * orc.minutosEstimados / 60.0 - orc.desconto
            Row(Modifier.fillMaxWidth().clickable { abrirOs(o.numero) }.padding(vertical = 8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("OS nº %04d · %s".format(o.numero, o.cliente), fontWeight = FontWeight.SemiBold)
                    Text(
                        when {
                            orc.recusado -> "Recusado: ${orc.recusadoMotivo}"
                            orc.enviadoEm > 0 -> "Enviado em ${dhFin.format(orc.enviadoEm)}"
                            orc.minutosEstimados > 0 -> "Orçamento pronto, não enviado"
                            else -> "Falta estimar a mão de obra"
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Text(reais(total.coerceAtLeast(0.0)), fontWeight = FontWeight.SemiBold)
            }
            HorizontalDivider()
        }

        Titulo("Valor da hora de mão de obra")
        unidades.forEach { u ->
            Row(Modifier.fillMaxWidth().clickable { editandoHora = u }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(u.nome, modifier = Modifier.weight(1f))
                val v = servidor.valorHora(sessao.empresa, u.id)
                Text(if (v > 0) reais(v) + "/h" else "definir", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
            }
            HorizontalDivider()
        }
        Spacer(Modifier.height(24.dp))
    }

    editandoHora?.let { u ->
        var v by remember { mutableStateOf(servidor.valorHora(sessao.empresa, u.id).takeIf { it > 0 }?.let { "%.2f".format(it).replace('.', ',') } ?: "") }
        var e by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { editandoHora = null },
            title = { Text("Valor da hora · ${u.nome}") },
            text = {
                Column {
                    OutlinedTextField(v, { v = it }, label = { Text("R$ por hora") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    e?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    e = try { servidor.definirValorHora(sessao, u.id, lerReais(v) ?: 0.0); editandoHora = null; versao++; null } catch (x: ErroServidor) { x.message }
                }) { Text("Salvar") }
            },
            dismissButton = { TextButton(onClick = { editandoHora = null }) { Text("Cancelar") } },
        )
    }
}
