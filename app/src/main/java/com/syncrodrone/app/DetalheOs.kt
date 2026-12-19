package com.syncrodrone.app

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
internal fun OsSalva(os: OrdemServico, sessao: Sessao, voltar: () -> Unit, novaOs: () -> Unit) {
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
fun DetalheOs(os: OrdemServico, cabecalho: Boolean = true, verCpfCompleto: (() -> Unit)? = null) {
    var cpfAberto by rememberSaveable(os.numero) { mutableStateOf(false) }
    val cpf: (String) -> String = { if (cpfAberto) formatarCpf(it) else mascararCpf(it) }
    val ctx = LocalContext.current
    val dh = SimpleDateFormat("dd/MM/yyyy 'às' HH:mm", Locale("pt", "BR"))
    var verVersoes by rememberSaveable(os.numero) { mutableStateOf(false) }
    var verAndamento by rememberSaveable(os.numero) { mutableStateOf(false) }
    if (cabecalho) Card(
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
    if (cabecalho) Spacer(Modifier.height(12.dp))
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
    if (cabecalho) Item("Unidade", os.unidadeNome.ifBlank { "—" })
    Item("Data de entrada", formatarData(os.data) + if (cabecalho) "" else " · assinada por ${os.tecnicoNome}")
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
        Item(
            "Retirado por",
            e.retiradoPor + (if (e.cpf.isNotBlank()) " · CPF ${cpf(e.cpf)}" else "") +
                (if (e.terceiro) "\nEm nome do proprietário ${e.proprietarioNome}" else if (e.cpf.isNotBlank()) "\n(proprietário)" else "") +
                "\nEm ${dh.format(e.em)}" + if (e.unidadeNome.isNotBlank()) " · unidade ${e.unidadeNome}" else "",
        )
        if (e.cpf.isNotBlank() && verCpfCompleto != null && !cpfAberto) {
            TextButton(onClick = { cpfAberto = true; verCpfCompleto() }) { Text("Mostrar CPF completo (fica registrado na auditoria)") }
        }
        Text(
            "Assinatura de quem retirou",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 8.dp, bottom = 6.dp),
        )
        ImagemAssinatura(e.assinatura)
    }

    if (os.versoes.isNotEmpty()) {
        Expansivel("Versões anteriores (${os.versoes.size})", verVersoes) { verVersoes = !verVersoes }
    }
    if (os.versoes.isNotEmpty() && verVersoes) {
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
        Expansivel("Andamento (${os.historico.size} etapas)", verAndamento) { verAndamento = !verAndamento }
        // Fechado: só a última etapa; aberto: todas
        (if (verAndamento) os.historico.reversed() else listOf(os.historico.last())).forEach { h ->
            Column(Modifier.padding(vertical = 6.dp)) {
                Text("${h.status.rotulo} · ${dh.format(h.em)}", fontWeight = FontWeight.SemiBold)
                if (h.obs.isNotBlank()) Text(h.obs, style = MaterialTheme.typography.bodyMedium)
                Text("por ${h.porNome}", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** Título que abre/fecha uma seção longa. */
@Composable
private fun Expansivel(titulo: String, aberto: Boolean, alternar: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = alternar).padding(top = 16.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(titulo, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Text(if (aberto) "Ocultar ▴" else "Ver tudo ▾", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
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
        StatusOs.Aguardando -> Color(0xFFFFF3C4) to Color(0xFF6B4E00)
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

@Composable
fun Item(rotulo: String, valor: String) {
    Column(Modifier.padding(vertical = 8.dp)) {
        Text(rotulo, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Text(valor, style = MaterialTheme.typography.bodyLarge)
    }
    HorizontalDivider()
}
