package com.syncrodrone.app

import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

/* Plugin Estoque: peças por unidade, movimentações e baixa automática pelas OS. */

fun Servidor.estoque(empresa: String): List<ItemEstoque> {
    val arr = JSONArray((dados.texto(K_ESTOQUE + empresa) ?: "[]"))
    return (0 until arr.length()).map {
        val o = arr.getJSONObject(it)
        ItemEstoque(
            o.getString("id"), o.getString("unidade"), o.getString("nome"), o.getInt("qtd"), o.getInt("min"),
            o.optDouble("custo", 0.0), o.optDouble("preco", 0.0),
        )
    }.sortedBy { it.nome.lowercase() }
}

fun Servidor.estoqueDaUnidade(empresa: String, unidadeId: String) = estoque(empresa).filter { it.unidadeId == unidadeId }

fun Servidor.movimentos(empresa: String): List<Movimento> {
    val arr = JSONArray((dados.texto(K_MOVIMENTOS + empresa) ?: "[]"))
    return (0 until arr.length()).map {
        val o = arr.getJSONObject(it)
        Movimento(
            o.getString("id"), o.getString("item"), o.getString("nome"), o.getString("unidade"), o.getString("tipo"),
            o.getInt("qtd"), o.getInt("saldo"), o.optString("obs"), o.getString("por"), o.getLong("em"), o.optInt("os"),
        )
    }.sortedByDescending { it.em }
}

/** Peça nova no estoque da unidade, já com a primeira entrada. */
fun Servidor.criarItemEstoque(s: Sessao, unidadeId: String, nome: String, quantidade: Int, minimo: Int, custo: Double, preco: Double) {
    exigeEstoque(s)
    exigeAdm(s)
    if (custo < 0 || preco <= 0) throw ErroServidor("Informe o custo e o preço de venda da peça.")
    val n = nome.trim()
    if (n.length < 2) throw ErroServidor("Digite o nome da peça.")
    if (unidade(s.empresa, unidadeId) == null) throw ErroServidor("Escolha a unidade.")
    if (quantidade <= 0) throw ErroServidor("Informe a quantidade que está entrando.")
    if (minimo < 0) throw ErroServidor("Estoque mínimo inválido.")
    val itens = estoque(s.empresa)
    if (itens.any { it.unidadeId == unidadeId && normalizar(it.nome) == normalizar(n) })
        throw ErroServidor("Essa peça já existe no estoque da unidade. Use \"Entrada\" nela.")
    val item = ItemEstoque(UUID.randomUUID().toString(), unidadeId, n, quantidade, minimo, custo, preco)
    gravarEstoque(s.empresa, itens + item)
    registrarMovimento(s, item, "Entrada", quantidade, quantidade, "Cadastro da peça", 0)
    auditar(s, "Cadastrou a peça $n no estoque ($quantidade un., ${unidade(s.empresa, unidadeId)?.nome})")
}

/** Entrada de peças (compra, chegada de encomenda...). */
fun Servidor.entradaEstoque(s: Sessao, itemId: String, quantidade: Int, obs: String) {
    exigeEstoque(s)
    if (quantidade <= 0) throw ErroServidor("Informe a quantidade que está entrando.")
    if (obs.isBlank()) throw ErroServidor("Informe a origem (nota, fornecedor...).")
    mexerEstoque(s, itemId, quantidade, "Entrada", obs.trim(), 0)
    auditar(s, "Deu entrada de $quantidade un. de ${estoque(s.empresa).firstOrNull { it.id == itemId }?.nome}: ${obs.trim()}")
}

/** ADM corrige o saldo (contagem física), com motivo. */
fun Servidor.ajustarEstoque(s: Sessao, itemId: String, novoSaldo: Int, motivo: String) {
    exigeEstoque(s)
    exigeAdm(s)
    if (novoSaldo < 0) throw ErroServidor("Saldo inválido.")
    if (motivo.isBlank()) throw ErroServidor("Informe o motivo do ajuste.")
    val item = estoque(s.empresa).firstOrNull { it.id == itemId } ?: throw ErroServidor("Peça não encontrada.")
    mexerEstoque(s, itemId, novoSaldo - item.quantidade, "Ajuste", motivo.trim(), 0)
    auditar(s, "Ajustou o saldo de ${item.nome} de ${item.quantidade} para $novoSaldo: ${motivo.trim()}")
}

fun Servidor.definirPrecos(s: Sessao, itemId: String, custo: Double, preco: Double) {
    exigeEstoque(s)
    exigeAdm(s)
    if (custo < 0 || preco <= 0) throw ErroServidor("Informe o custo e o preço de venda.")
    gravarEstoque(s.empresa, estoque(s.empresa).map { if (it.id == itemId) it.copy(custo = custo, preco = preco) else it })
    auditar(s, "Alterou os preços de ${estoque(s.empresa).firstOrNull { it.id == itemId }?.nome} (custo ${reais(custo)}, venda ${reais(preco)})")
}

fun Servidor.definirMinimo(s: Sessao, itemId: String, minimo: Int) {
    exigeEstoque(s)
    exigeAdm(s)
    if (minimo < 0) throw ErroServidor("Estoque mínimo inválido.")
    gravarEstoque(s.empresa, estoque(s.empresa).map { if (it.id == itemId) it.copy(minimo = minimo) else it })
    auditar(s, "Alterou o estoque mínimo de ${estoque(s.empresa).firstOrNull { it.id == itemId }?.nome} para $minimo")
}

/** Confere se as peças existem e há saldo na unidade (antes de assinar). */
fun Servidor.conferirPecas(s: Sessao, unidadeId: String, pecas: List<Peca>, devolvidas: List<Peca> = emptyList()) {
    if (!pluginAtivo(s.empresa, "estoque")) return
    val itens = estoqueDaUnidade(s.empresa, unidadeId)
    val voltam = devolvidas.groupBy { normalizar(it.nome) }.mapValues { (_, l) -> l.sumOf { it.quantidade } }
    pecas.groupBy { normalizar(it.nome) }.forEach { (chave, l) ->
        val item = itens.firstOrNull { normalizar(it.nome) == chave }
            ?: throw ErroServidor("\"${l.first().nome}\" não está no estoque desta unidade.")
        val precisa = l.sumOf { it.quantidade }
        if (precisa > item.quantidade + (voltam[chave] ?: 0))
            throw ErroServidor("Só há ${item.quantidade} de \"${item.nome}\" no estoque desta unidade.")
    }
}

/** Baixa (ou devolução) das peças de uma OS, quando o plugin está ativo. */
internal fun Servidor.movimentarPecasOs(s: Sessao, numero: Int, unidadeId: String, sai: List<Peca>, volta: List<Peca>) {
    if (!pluginAtivo(s.empresa, "estoque")) return
    val itens = estoqueDaUnidade(s.empresa, unidadeId)
    fun total(l: List<Peca>) = l.groupBy { normalizar(it.nome) }.mapValues { (_, x) -> x.sumOf { it.quantidade } }
    val saiT = total(sai)
    val voltaT = total(volta)
    (saiT.keys + voltaT.keys).forEach { chave ->
        val delta = (voltaT[chave] ?: 0) - (saiT[chave] ?: 0)
        if (delta == 0) return@forEach
        val item = itens.firstOrNull { normalizar(it.nome) == chave } ?: return@forEach
        mexerEstoque(
            s, item.id, delta, if (delta < 0) "Saída" else "Devolução",
            "OS nº %04d".format(numero), numero,
        )
    }
}

internal fun Servidor.mexerEstoque(s: Sessao, itemId: String, delta: Int, tipo: String, obs: String, numeroOs: Int) {
    val itens = estoque(s.empresa)
    val item = itens.firstOrNull { it.id == itemId } ?: throw ErroServidor("Peça não encontrada.")
    val saldo = item.quantidade + delta
    if (saldo < 0) throw ErroServidor("Saldo insuficiente de \"${item.nome}\".")
    gravarEstoque(s.empresa, itens.map { if (it.id == itemId) it.copy(quantidade = saldo) else it })
    registrarMovimento(s, item, tipo, delta, saldo, obs, numeroOs)
    if (delta < 0 && saldo <= item.minimo) {
        novoAviso(
            s.empresa, numeroOs, "Estoque baixo: ${item.nome}",
            "Restam $saldo na unidade ${unidade(s.empresa, item.unidadeId)?.nome} (mínimo ${item.minimo}).",
        )
    }
}

internal fun Servidor.registrarMovimento(s: Sessao, item: ItemEstoque, tipo: String, qtd: Int, saldo: Int, obs: String, os: Int) {
    val arr = JSONArray((dados.texto(K_MOVIMENTOS + s.empresa) ?: "[]"))
    arr.put(
        JSONObject().put("id", UUID.randomUUID().toString()).put("item", item.id).put("nome", item.nome)
            .put("unidade", item.unidadeId).put("tipo", tipo).put("qtd", qtd).put("saldo", saldo)
            .put("obs", obs).put("por", s.nome).put("em", agora()).put("os", os),
    )
    dados.gravar(K_MOVIMENTOS + s.empresa to arr.toString())
}

internal fun Servidor.gravarEstoque(empresa: String, lista: List<ItemEstoque>) {
    val arr = JSONArray()
    lista.forEach {
        arr.put(
            JSONObject().put("id", it.id).put("unidade", it.unidadeId).put("nome", it.nome).put("qtd", it.quantidade)
                .put("min", it.minimo).put("custo", it.custo).put("preco", it.preco),
        )
    }
    dados.gravar(K_ESTOQUE + empresa to arr.toString())
}

internal fun Servidor.exigeEstoque(s: Sessao) {
    if (!pluginAtivo(s.empresa, "estoque")) throw ErroServidor("O plugin Estoque não está ativo para esta empresa.")
}
