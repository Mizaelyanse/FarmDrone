package com.syncrodrone.app

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import java.util.UUID

/** Fechamento do serviço: o que foi feito, tempo, teste de voo, checklist e peças a mais. */
@Composable
fun TelaFinalizar(
    servidor: Servidor,
    sessao: Sessao,
    os: OrdemServico,
    voltar: () -> Unit,
    finalizado: () -> Unit,
) {
    var servico by rememberSaveable { mutableStateOf("") }
    var horas by rememberSaveable { mutableStateOf("") }
    var minutos by rememberSaveable { mutableStateOf("") }
    var testeVoo by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var testeObs by rememberSaveable { mutableStateOf("") }
    var observacao by rememberSaveable { mutableStateOf("") }
    val marcados = rememberSaveable(
        saver = androidx.compose.runtime.saveable.listSaver<androidx.compose.runtime.snapshots.SnapshotStateList<String>, String>(
            { it.toList() }, { it.toMutableStateList() },
        ),
    ) { mutableStateListOf() }
    // Itens marcados como "Problema" (os OK ficam em marcados); cada item precisa de uma resposta
    val problemas = rememberSaveable(
        saver = androidx.compose.runtime.saveable.listSaver<androidx.compose.runtime.snapshots.SnapshotStateList<String>, String>(
            { it.toList() }, { it.toMutableStateList() },
        ),
    ) { mutableStateListOf() }
    val extras = rememberSaveable(saver = PecasSaver) { mutableStateListOf<Peca>() }
    var semExtras by rememberSaveable { mutableStateOf(false) }
    var mecanico by rememberSaveable { mutableStateOf(sessao.nome) }
    var erro by rememberSaveable { mutableStateOf<String?>(null) }
    var assinando by remember { mutableStateOf(false) }

    val assinantes = remember { servidor.assinantes(sessao) }
    val pecasConhecidas = remember { servidor.pecasUsadas(sessao) }
    val checklistDaOficina = LocalRegras.current.checklist
    val estoqueUnidade = remember {
        if (servidor.pluginAtivo(sessao.empresa, "estoque")) servidor.estoqueDaUnidade(sessao.empresa, os.unidadeId) else null
    }
    val tecnico = assinantes.firstOrNull { it.nome.equals(mecanico.trim(), ignoreCase = true) }
    val preventiva = os.tipo == TipoManutencao.Preventiva
    val totalMin = (horas.toIntOrNull() ?: 0) * 60 + (minutos.toIntOrNull() ?: 0)

    TelaComVoltar("Finalizar OS nº %04d".format(os.numero), voltar) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("${os.cliente} — ${os.aeronave} (${os.serie})", style = MaterialTheme.typography.bodyMedium)
            if (os.problema.isNotBlank()) {
                Text("Problema: ${os.problema}", style = MaterialTheme.typography.bodySmall)
            }

            Titulo("Serviço executado")
            OutlinedTextField(
                value = servico,
                onValueChange = { servico = it },
                label = { Text("O que foi feito") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )

            Titulo("Mão de obra")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = horas,
                    onValueChange = { horas = it.filter(Char::isDigit).take(3) },
                    label = { Text("Horas") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = minutos,
                    onValueChange = { minutos = it.filter(Char::isDigit).take(2) },
                    label = { Text("Minutos") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
            }

            Titulo("Teste de voo realizado?")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilterChip(selected = testeVoo == true, onClick = { testeVoo = true }, label = { Text("Sim") })
                FilterChip(selected = testeVoo == false, onClick = { testeVoo = false }, label = { Text("Não") })
            }
            OutlinedTextField(
                value = testeObs,
                onValueChange = { testeObs = it },
                label = { Text("Observação do teste de voo") },
                modifier = Modifier.fillMaxWidth(),
            )

            if (preventiva) {
                Titulo("Checklist da preventiva")
                Text("Responda todos os itens.", style = MaterialTheme.typography.bodySmall)
                checklistDaOficina.forEach { item ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(item, Modifier.weight(1f))
                        FilterChip(
                            selected = item in marcados,
                            onClick = { marcados.remove(item); problemas.remove(item); marcados.add(item) },
                            label = { Text("OK") },
                        )
                        Spacer(Modifier.width(6.dp))
                        FilterChip(
                            selected = item in problemas,
                            onClick = { marcados.remove(item); problemas.remove(item); problemas.add(item) },
                            label = { Text("Problema") },
                        )
                    }
                }
            }

            Titulo("Peças adicionais")
            Text(
                "Peças que entraram além das do registro.",
                style = MaterialTheme.typography.bodySmall,
            )
            Row(
                Modifier.clickable { semExtras = !semExtras; if (semExtras) extras.clear() },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(checked = semExtras, onCheckedChange = { semExtras = it; if (it) extras.clear() })
                Text("Nenhuma peça adicional")
            }
            if (!semExtras) {
                extras.forEachIndexed { i, p ->
                    LinhaPeca(i, p, podeRemover = true, mudar = { extras[i] = it }, remover = { extras.removeAt(i) }, estoque = estoqueUnidade, sugestoes = pecasConhecidas)
                }
                OutlinedButton(onClick = { extras.add(Peca("", 1)) }) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Adicionar peça adicional")
                }
            }

            Titulo("Observações")
            OutlinedTextField(
                value = observacao,
                onValueChange = { observacao = it },
                label = { Text("Observação final") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )

            Titulo("Mecânico responsável")
            CampoMecanico(mecanico, { mecanico = it }, assinantes)

            erro?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(
                onClick = {
                    erro = when {
                        servico.isBlank() -> "Descreva o serviço executado."
                        totalMin <= 0 -> "Informe o tempo de mão de obra."
                        (minutos.toIntOrNull() ?: 0) >= 60 -> "Minutos devem ser de 0 a 59."
                        testeVoo == null -> "Informe se o teste de voo foi realizado."
                        testeObs.isBlank() -> "Escreva a observação do teste de voo."
                        preventiva && checklistDaOficina.any { it !in marcados && it !in problemas } ->
                            "Responda todos os itens do checklist (OK ou Problema)."
                        !semExtras && extras.isEmpty() -> "Adicione as peças adicionais ou marque \"Nenhuma peça adicional\"."
                        !semExtras && extras.any { it.nome.isBlank() } -> "Preencha o nome de todas as peças adicionais."
                        observacao.isBlank() -> "Escreva a observação final (ex.: \"Sem observações\")."
                        tecnico == null -> "Mecânico não encontrado. Escolha um nome da lista."
                        else -> null
                    }
                    if (erro == null && !semExtras) {
                        erro = try { servidor.conferirPecas(sessao, os.unidadeId, extras.toList()); null } catch (e: ErroServidor) { e.message }
                    }
                    if (erro == null) assinando = true
                },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(52.dp),
            ) { Text("Assinar e finalizar") }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (assinando && tecnico != null) {
        Assinatura(
            tecnico = tecnico,
            confere = { servidor.assinar(sessao, tecnico.id, it) },
            cancelar = { assinando = false },
            assinado = {
                assinando = false
                try { servidor.finalizar(
                    sessao, os.numero,
                    Finalizacao(
                        servicoExecutado = servico.trim(),
                        minutosMaoDeObra = totalMin,
                        testeVoo = testeVoo == true,
                        testeVooObs = testeObs.trim(),
                        checklist = if (preventiva) checklistDaOficina.map { ItemChecklist(it, it in marcados) } else emptyList(),
                        pecasExtras = if (semExtras) emptyList() else extras.map { it.copy(nome = it.nome.trim()) },
                        observacao = observacao.trim(),
                        tecnicoId = tecnico.id,
                        tecnicoNome = tecnico.nome,
                        assinadaEm = System.currentTimeMillis(),
                    ),
                )
                finalizado()
                } catch (e: ErroServidor) { erro = e.message }
            },
        )
    }
}

/** Entrega: o cliente assina com o dedo na tela e a OS fecha. */
@Composable
fun TelaEntregar(
    servidor: Servidor,
    sessao: Sessao,
    os: OrdemServico,
    voltar: () -> Unit,
    entregue: () -> Unit,
) {
    val ctx = LocalContext.current
    // Quem retira: o proprietário ou outra pessoa (aí também o nome e o CPF do proprietário)
    var terceiro by rememberSaveable { mutableStateOf(false) }
    var retiradoPor by rememberSaveable { mutableStateOf(os.cliente) }
    var cpf by rememberSaveable { mutableStateOf("") }
    var proprietario by rememberSaveable { mutableStateOf(os.cliente) }
    var cpfProprietario by rememberSaveable { mutableStateOf("") }
    val tracos = remember { mutableStateListOf<List<Offset>>() }
    var atual by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var tamanho by remember { mutableStateOf(IntSize.Zero) }
    var erro by remember { mutableStateOf<String?>(null) }

    TelaComVoltar("Entregar OS nº %04d".format(os.numero), voltar) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("${os.cliente} — ${os.aeronave} (${os.serie})", fontWeight = FontWeight.SemiBold)
            os.finalizacao?.let {
                Text("Serviço: ${it.servicoExecutado}", style = MaterialTheme.typography.bodyMedium)
                Text("Mão de obra: ${formatarHoras(it.minutosMaoDeObra)}", style = MaterialTheme.typography.bodyMedium)
            }
            Text("Quem está retirando a aeronave?", fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilterChip(
                    selected = !terceiro,
                    onClick = { if (terceiro) { terceiro = false; retiradoPor = proprietario; cpf = cpfProprietario } },
                    label = { Text("Proprietário") },
                )
                FilterChip(
                    selected = terceiro,
                    onClick = { if (!terceiro) { terceiro = true; proprietario = retiradoPor; cpfProprietario = cpf; retiradoPor = ""; cpf = "" } },
                    label = { Text("Outros") },
                )
            }
            CampoNome(if (terceiro) "Nome completo de quem está retirando" else "Nome completo do proprietário", retiradoPor) { retiradoPor = it }
            CampoCpf(if (terceiro) "CPF de quem está retirando" else "CPF do proprietário", cpf) { cpf = it }
            if (terceiro) {
                Text("Dados do proprietário da aeronave", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
                CampoNome("Nome completo do proprietário", proprietario) { proprietario = it }
                CampoCpf("CPF do proprietário", cpfProprietario) { cpfProprietario = it }
            }
            // Declaração que a pessoa assina
            Text(
                "Declaro que estou retirando a aeronave ${os.aeronave} (série ${os.serie.ifBlank { "—" }}), OS nº %04d, ".format(os.numero) +
                    (if (terceiro) "em nome do proprietário ${proprietario.trim().ifBlank { "____" }}, CPF ${formatarCpf(cpfProprietario).ifBlank { "____" }}, " else "como proprietário, ") +
                    "na data de hoje, após a conclusão do serviço.",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp))
                    .padding(12.dp),
            )
            Text(
                "Entregue o celular a ${retiradoPor.trim().ifBlank { "quem está retirando" }} para assinar no quadro abaixo:",
                style = MaterialTheme.typography.bodyMedium,
            )
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .background(Color.White, RoundedCornerShape(8.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                    .semantics { contentDescription = "Quadro de assinatura" },
            ) {
                Canvas(
                    Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            tamanho = size
                            // Traço começa no primeiro toque (sem perder o início)
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                down.consume()
                                atual = listOf(down.position)
                                while (true) {
                                    val ev = awaitPointerEvent()
                                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!ch.pressed) break
                                    atual = atual + ch.position
                                    ch.consume()
                                }
                                if (atual.size > 1) tracos.add(atual)
                                atual = emptyList()
                            }
                        },
                ) {
                    (tracos + listOf(atual)).forEach { t ->
                        if (t.size > 1) {
                            val p = Path().apply { moveTo(t[0].x, t[0].y); t.drop(1).forEach { lineTo(it.x, it.y) } }
                            drawPath(p, Color(0xFF14204F), style = Stroke(5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        }
                    }
                }
                if (tracos.isEmpty() && atual.isEmpty()) {
                    Text("Assine aqui", color = Color.LightGray, modifier = Modifier.align(Alignment.Center))
                }
            }
            TextButton(onClick = { tracos.clear() }) { Text("Limpar assinatura") }
            erro?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(
                onClick = {
                    erro = when {
                        retiradoPor.trim().split(Regex("\\s+")).size < 2 -> "Informe o nome completo de quem está retirando."
                        !cpfValido(cpf) -> "CPF de quem está retirando inválido."
                        terceiro && proprietario.trim().split(Regex("\\s+")).size < 2 -> "Informe o nome completo do proprietário."
                        terceiro && !cpfValido(cpfProprietario) -> "CPF do proprietário inválido."
                        tracos.isEmpty() -> "Falta a assinatura no quadro."
                        else -> null
                    }
                    if (erro == null) {
                        val nome = salvarAssinatura(ctx, tracos, tamanho)
                        if (nome == null) erro = "Não foi possível salvar a assinatura."
                        else {
                            erro = try {
                                servidor.entregar(sessao, os.numero, retiradoPor, nome, cpf, terceiro, proprietario, cpfProprietario)
                                null
                            } catch (e: ErroServidor) { e.message }
                            if (erro == null) entregue()
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) { Text("Confirmar entrega") }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun CampoNome(rotulo: String, valor: String, mudar: (String) -> Unit) {
    OutlinedTextField(
        value = valor,
        onValueChange = mudar,
        label = { Text(rotulo) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}

/** CPF só com números (até 11); mostra se é válido enquanto digita. */
@Composable
private fun CampoCpf(rotulo: String, valor: String, mudar: (String) -> Unit) {
    val n = soNumerosCpf(valor)
    OutlinedTextField(
        value = valor,
        onValueChange = { v -> if (soNumerosCpf(v).length <= 11) mudar(v.filter { it.isDigit() || it == '.' || it == '-' }) },
        label = { Text(rotulo) },
        singleLine = true,
        isError = n.length == 11 && !cpfValido(n),
        supportingText = {
            Text(
                when {
                    n.isEmpty() -> "só números"
                    n.length < 11 -> "${n.length}/11 dígitos"
                    cpfValido(n) -> "✓ ${formatarCpf(n)}"
                    else -> "CPF inválido"
                },
            )
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.fillMaxWidth(),
    )
}

/** Desenha os traços num PNG branco e guarda junto das fotos. */
private fun salvarAssinatura(ctx: android.content.Context, tracos: List<List<Offset>>, tam: IntSize): String? = runCatching {
    val w = tam.width.coerceAtLeast(1)
    val h = tam.height.coerceAtLeast(1)
    val escala = 600f / w
    val bmp = Bitmap.createBitmap(600, (h * escala).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
    val c = android.graphics.Canvas(bmp)
    c.drawColor(android.graphics.Color.WHITE)
    val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(20, 32, 79)
        strokeWidth = 4f
        style = android.graphics.Paint.Style.STROKE
        strokeCap = android.graphics.Paint.Cap.ROUND
        strokeJoin = android.graphics.Paint.Join.ROUND
    }
    tracos.forEach { t ->
        val path = android.graphics.Path()
        path.moveTo(t[0].x * escala, t[0].y * escala)
        t.drop(1).forEach { path.lineTo(it.x * escala, it.y * escala) }
        c.drawPath(path, p)
    }
    val nome = "assinatura_${UUID.randomUUID()}.png"
    Fotos.arquivo(ctx, nome).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    nome
}.getOrNull()
