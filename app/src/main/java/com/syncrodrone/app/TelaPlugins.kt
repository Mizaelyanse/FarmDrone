package com.syncrodrone.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Locale

private val dataHoraCurta = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("pt", "BR"))

/** Plugins da empresa: o ADM mostra interesse e a SYNCRONAG libera. */
@Composable
fun TelaPlugins(servidor: Servidor, sessao: Sessao, voltar: () -> Unit, mudou: () -> Unit) {
    var versao by remember { mutableStateOf(0) }
    var aviso by remember { mutableStateOf<String?>(null) }
    TelaComVoltar("Plugins", voltar) {
        Text(
            "Recursos extras que a SYNCRONAG libera para a sua empresa. Toque em \"Tenho interesse\": " +
                "o pedido chega para nós e, aprovado, o menu do plugin aparece no app.",
            style = MaterialTheme.typography.bodyMedium,
        )
        aviso?.let { Text(it, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp)) }
        PLUGINS.forEach { p ->
            val st = remember(versao) { servidor.statusPlugin(sessao.empresa, p.id) }
            Card(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(p.nome, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text(
                            if (!p.pronto) "Em breve" else st.rotulo,
                            style = MaterialTheme.typography.labelMedium,
                            color = when {
                                !p.pronto -> MaterialTheme.colorScheme.onSurfaceVariant
                                st == StatusPlugin.Ativo -> Color(0xFF14532D)
                                st == StatusPlugin.Pendente -> Color(0xFF7A3E00)
                                else -> MaterialTheme.colorScheme.primary
                            },
                        )
                    }
                    Text(p.descricao, style = MaterialTheme.typography.bodyMedium)
                    if (p.pronto && (st == StatusPlugin.Disponivel || st == StatusPlugin.Recusado)) {
                        Button(onClick = {
                            aviso = try {
                                servidor.pedirPlugin(sessao, p.id)
                                versao++
                                mudou()
                                "Pedido de \"${p.nome}\" enviado para a SYNCRONAG."
                            } catch (e: ErroServidor) {
                                e.message
                            }
                        }) { Text("Tenho interesse") }
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** Tela do suporte SYNCRONAG (prévia do nosso painel): pedidos de plugins. */
@Composable
fun TelaSuporte(servidor: Servidor, sessao: Sessao, sair: () -> Unit) {
    var pedidos by remember { mutableStateOf(servidor.pedidos()) }
    TelaComVoltar("Suporte SYNCRONAG", sair) {
        Text(
            "Prévia do painel da SYNCRONAG. Aqui chegam os pedidos de plugins das empresas.",
            style = MaterialTheme.typography.bodyMedium,
        )
        Titulo("Pedidos aguardando")
        val pend = pedidos.filter { it.status == StatusPlugin.Pendente }
        if (pend.isEmpty()) Text("Nenhum pedido aguardando.")
        pend.forEach { p ->
            val nome = PLUGINS.firstOrNull { it.id == p.plugin }?.nome ?: p.plugin
            Card(
                Modifier.fillMaxWidth().padding(top = 10.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF0D9), contentColor = Color(0xFF3D2600)),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${p.empresaNome} · $nome", fontWeight = FontWeight.Bold)
                    Text("Pedido por ${p.pedidoPor} em ${dataHoraCurta.format(p.em)}")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            servidor.responderPedido(sessao, p.empresa, p.plugin, true)
                            pedidos = servidor.pedidos()
                        }) { Text("Aprovar") }
                        OutlinedButton(onClick = {
                            servidor.responderPedido(sessao, p.empresa, p.plugin, false)
                            pedidos = servidor.pedidos()
                        }) { Text("Recusar") }
                    }
                }
            }
        }
        Titulo("Respondidos")
        pedidos.filter { it.status != StatusPlugin.Pendente }.forEach { p ->
            val nome = PLUGINS.firstOrNull { it.id == p.plugin }?.nome ?: p.plugin
            Column(Modifier.padding(vertical = 8.dp)) {
                Text("${p.empresaNome} · $nome · ${p.status.rotulo}", fontWeight = FontWeight.SemiBold)
                Text("por ${p.respondidoPor} em ${dataHoraCurta.format(p.respondidoEm)}", style = MaterialTheme.typography.bodySmall)
            }
            HorizontalDivider()
        }
        Spacer(Modifier.height(24.dp))
        OutlinedButton(onClick = sair, modifier = Modifier.fillMaxWidth()) { Text("Sair da conta") }
    }
}

/** Estoque por unidade: saldo, mínimo, entradas, ajustes e movimentações. */
@Composable
fun TelaEstoque(servidor: Servidor, sessao: Sessao, voltar: () -> Unit) {
    val unidades = remember { servidor.unidades(sessao.empresa) }
    var unidadeId by rememberSaveable { mutableStateOf(sessao.unidadeId.ifEmpty { unidades.firstOrNull()?.id ?: "" }) }
    var itens by remember { mutableStateOf(servidor.estoque(sessao.empresa)) }
    var movs by remember { mutableStateOf(servidor.movimentos(sessao.empresa)) }
    var aba by rememberSaveable { mutableStateOf("pecas") }
    var busca by rememberSaveable { mutableStateOf("") }
    var acao by remember { mutableStateOf<Pair<String, ItemEstoque>?>(null) } // "entrada"/"ajuste"/"minimo"
    var nome by rememberSaveable { mutableStateOf("") }
    var qtd by rememberSaveable { mutableStateOf("") }
    var minimo by rememberSaveable { mutableStateOf("") }
    var custo by rememberSaveable { mutableStateOf("") }
    var preco by rememberSaveable { mutableStateOf("") }
    var erro by rememberSaveable { mutableStateOf<String?>(null) }
    var aviso by rememberSaveable { mutableStateOf<String?>(null) }
    fun recarregar() { itens = servidor.estoque(sessao.empresa); movs = servidor.movimentos(sessao.empresa) }

    TelaComVoltar("Estoque", voltar) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            unidades.forEach { u -> FilterChip(selected = unidadeId == u.id, onClick = { unidadeId = u.id }, label = { Text(u.nome) }) }
        }
        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = aba == "pecas", onClick = { aba = "pecas" }, label = { Text("Peças") })
            FilterChip(selected = aba == "movs", onClick = { aba = "movs" }, label = { Text("Movimentações") })
        }
        aviso?.let { Text(it, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 6.dp)) }
        val daUnidade = itens.filter { it.unidadeId == unidadeId }
        if (aba == "movs") {
            val lista = movs.filter { it.unidadeId == unidadeId }.take(150)
            if (lista.isEmpty()) Text("Nenhuma movimentação ainda.", Modifier.padding(top = 8.dp))
            lista.forEach { m ->
                Column(Modifier.padding(vertical = 8.dp)) {
                    Row {
                        Text("${m.tipo} · ${m.itemNome}", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text(
                            (if (m.quantidade > 0) "+" else "") + m.quantidade,
                            fontWeight = FontWeight.Bold,
                            color = if (m.quantidade < 0) MaterialTheme.colorScheme.error else Color(0xFF14532D),
                        )
                    }
                    Text("${m.obs} · saldo ${m.saldo} · ${m.porNome} · ${dataHoraCurta.format(m.em)}", style = MaterialTheme.typography.bodySmall)
                }
                HorizontalDivider()
            }
            return@TelaComVoltar
        }

        OutlinedTextField(
            value = busca, onValueChange = { busca = it },
            label = { Text("Buscar peça") }, singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )
        val baixos = daUnidade.count { it.quantidade <= it.minimo }
        if (baixos > 0) {
            Text("$baixos peça(s) no mínimo ou abaixo", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
        }
        if (daUnidade.isEmpty()) {
            Text(
                "Estoque vazio. Cadastre as peças abaixo: com o plugin ativo, a OS só aceita peças do estoque.",
                Modifier.padding(top = 8.dp),
            )
        }
        daUnidade.filter { busca.isBlank() || normalizar(it.nome).contains(normalizar(busca)) }.forEach { i ->
            Column(Modifier.padding(vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(i.nome, fontWeight = FontWeight.SemiBold)
                        Text(
                            "mínimo ${i.minimo}" + if (sessao.adm) " · custo ${reais(i.custo)} · venda ${reais(i.preco)}" else "",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Text(
                        "${i.quantidade} un.",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (i.quantidade <= i.minimo) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { acao = "entrada" to i }) { Text("Entrada") }
                    if (sessao.adm) {
                        TextButton(onClick = { acao = "ajuste" to i }) { Text("Ajustar") }
                        TextButton(onClick = { acao = "minimo" to i }) { Text("Mínimo") }
                        TextButton(onClick = { acao = "precos" to i }) { Text("Preços") }
                    }
                }
            }
            HorizontalDivider()
        }

        if (!sessao.adm) {
            Text(
                "Peças novas e preços são cadastrados pelo administrador. Você pode lançar entradas.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 12.dp),
            )
            return@TelaComVoltar
        }
        Titulo("Cadastrar peça nesta unidade")
        OutlinedTextField(nome, { nome = it }, label = { Text("Nome da peça") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
            OutlinedTextField(
                qtd, { qtd = it.filter(Char::isDigit).take(5) }, label = { Text("Quantidade") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                minimo, { minimo = it.filter(Char::isDigit).take(4) }, label = { Text("Estoque mínimo") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
            OutlinedTextField(
                custo, { custo = it.filter { c -> c.isDigit() || c == ',' || c == '.' } }, label = { Text("Custo (R$)") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                preco, { preco = it.filter { c -> c.isDigit() || c == ',' || c == '.' } }, label = { Text("Preço de venda (R$)") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f),
            )
        }
        erro?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(
            onClick = {
                aviso = null
                erro = try {
                    if (minimo.isBlank()) throw ErroServidor("Informe o estoque mínimo.")
                    servidor.criarItemEstoque(
                        sessao, unidadeId, nome, qtd.toIntOrNull() ?: 0, minimo.toInt(),
                        lerReais(custo) ?: -1.0, lerReais(preco) ?: 0.0,
                    )
                    aviso = "${nome.trim()} cadastrada com ${qtd} un."
                    nome = ""; qtd = ""; minimo = ""; custo = ""; preco = ""
                    recarregar()
                    null
                } catch (e: ErroServidor) {
                    e.message
                }
            },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(50.dp),
        ) { Text("Cadastrar peça") }
        Spacer(Modifier.height(24.dp))
    }

    acao?.let { (tipo, item) ->
        var valor by remember { mutableStateOf(if (tipo == "minimo") item.minimo.toString() else if (tipo == "precos") "%.2f".format(item.custo).replace('.', ',') else "") }
        var valor2 by remember { mutableStateOf("%.2f".format(item.preco).replace('.', ',')) }
        var obs by remember { mutableStateOf("") }
        var e by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { acao = null },
            title = {
                Text(
                    when (tipo) {
                        "entrada" -> "Entrada: ${item.nome}"
                        "ajuste" -> "Ajustar saldo: ${item.nome}"
                        "precos" -> "Preços: ${item.nome}"
                        else -> "Estoque mínimo: ${item.nome}"
                    },
                )
            },
            text = {
                Column {
                    Text("Saldo atual: ${item.quantidade} un.")
                    if (tipo == "precos") {
                        OutlinedTextField(valor, { valor = it }, label = { Text("Custo (R$)") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                        OutlinedTextField(valor2, { valor2 = it }, label = { Text("Preço de venda (R$)") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    } else OutlinedTextField(
                        valor, { valor = it.filter(Char::isDigit).take(5) },
                        label = { Text(if (tipo == "entrada") "Quantidade que entrou" else if (tipo == "ajuste") "Saldo contado" else "Mínimo") },
                        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                    if (tipo != "minimo" && tipo != "precos") {
                        OutlinedTextField(
                            obs, { obs = it },
                            label = { Text(if (tipo == "entrada") "Origem (nota, fornecedor)" else "Motivo do ajuste") },
                        )
                    }
                    e?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    e = try {
                        if (tipo == "precos") {
                            servidor.definirPrecos(sessao, item.id, lerReais(valor) ?: -1.0, lerReais(valor2) ?: 0.0)
                            recarregar(); acao = null
                            return@TextButton
                        }
                        val v = valor.toIntOrNull() ?: throw ErroServidor("Informe a quantidade.")
                        when (tipo) {
                            "entrada" -> servidor.entradaEstoque(sessao, item.id, v, obs)
                            "ajuste" -> servidor.ajustarEstoque(sessao, item.id, v, obs)
                            else -> servidor.definirMinimo(sessao, item.id, v)
                        }
                        recarregar(); acao = null; null
                    } catch (x: ErroServidor) {
                        x.message
                    }
                }) { Text("Salvar") }
            },
            dismissButton = { TextButton(onClick = { acao = null }) { Text("Cancelar") } },
        )
    }
}

/** Nome da peça escolhido do estoque da unidade (lupa): só o que foi abastecido. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CampoPecaEstoque(rotulo: String, texto: String, itens: List<ItemEstoque>, mudar: (String) -> Unit, modifier: Modifier) {
    var aberto by remember { mutableStateOf(false) }
    val b = normalizar(texto)
    val sugestoes = itens.filter { it.quantidade > 0 && (b.isEmpty() || normalizar(it.nome).contains(b)) }
    val item = itens.firstOrNull { normalizar(it.nome) == b }
    Box(modifier) {
        ExposedDropdownMenuBox(expanded = aberto && sugestoes.isNotEmpty(), onExpandedChange = { aberto = it }) {
            OutlinedTextField(
                value = texto,
                onValueChange = { mudar(it); aberto = true },
                label = { Text(rotulo) },
                singleLine = true,
                isError = texto.isNotBlank() && item == null,
                supportingText = {
                    Text(
                        when {
                            item != null -> "em estoque: ${item.quantidade}"
                            texto.isBlank() -> "busque no estoque"
                            else -> "não está no estoque"
                        },
                    )
                },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = aberto) },
                modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryEditable),
            )
            ExposedDropdownMenu(expanded = aberto && sugestoes.isNotEmpty(), onDismissRequest = { aberto = false }) {
                sugestoes.forEach { i ->
                    DropdownMenuItem(
                        text = { Text("${i.nome} (${i.quantidade})") },
                        onClick = { mudar(i.nome); aberto = false },
                    )
                }
            }
        }
    }
}
