package com.syncrodrone.app

import org.json.JSONArray
import org.json.JSONObject

/* Conversão das ordens de serviço para JSON e de volta (formato guardado no armazenamento). */

internal fun jsonDe(os: OrdemServico): JSONObject {
    val pecas = JSONArray()
    os.pecas.forEach { pecas.put(JSONObject().put("nome", it.nome).put("quantidade", it.quantidade)) }
    return JSONObject()
        .put("numero", os.numero)
        .put("data", os.data)
        .put("aeronave", os.aeronave)
        .put("cliente", os.cliente)
        .put("tipo", os.tipo.name)
        .put("problema", os.problema)
        .put("pecas", pecas)
        .put("tecnicoId", os.tecnicoId)
        .put("tecnicoNome", os.tecnicoNome)
        .put("registradaPorNome", os.registradaPorNome)
        .put("assinadaEm", os.assinadaEm)
        .put("fotos", JSONArray(os.fotos))
        .put("serie", os.serie)
        .put("unidadeId", os.unidadeId)
        .put("unidadeNome", os.unidadeNome)
        .put("categoria", os.categoria)
        .put("retorno", os.retorno)
        .put("alertas", JSONArray(os.alertas))
        .put("versoes", JSONArray().apply { os.versoes.forEach { put(jsonDe(it)) } })
        .put("autorizada", os.autorizada)
        .put("orcamento", os.orcamento?.let { orcamentoJson(it) } ?: JSONObject.NULL)
        .put("cobranca", os.cobranca?.let { cobrancaJson(it) } ?: JSONObject.NULL)
        .put("telefone", os.telefone)
        .put("status", os.status.name)
        .put("historico", JSONArray().apply {
            os.historico.forEach {
                put(JSONObject().put("status", it.status.name).put("obs", it.obs).put("por", it.porNome).put("em", it.em))
            }
        })
        .put("finalizacao", os.finalizacao?.let { f ->
            JSONObject()
                .put("servico", f.servicoExecutado).put("minutos", f.minutosMaoDeObra)
                .put("testeVoo", f.testeVoo).put("testeVooObs", f.testeVooObs)
                .put("checklist", JSONArray().apply { f.checklist.forEach { put(JSONObject().put("nome", it.nome).put("ok", it.ok)) } })
                .put("pecasExtras", pecasJson(f.pecasExtras))
                .put("obs", f.observacao).put("tecnicoId", f.tecnicoId).put("tecnicoNome", f.tecnicoNome)
                .put("assinadaEm", f.assinadaEm)
        } ?: JSONObject.NULL)
        .put("entrega", os.entrega?.let { e ->
            JSONObject().put("retiradoPor", e.retiradoPor).put("assinatura", e.assinatura)
                .put("em", e.em).put("por", e.registradaPorNome).put("unidade", e.unidadeNome)
                .put("cpf", e.cpf).put("terceiro", e.terceiro)
                .put("proprietario", e.proprietarioNome).put("cpfProprietario", e.cpfProprietario)
        } ?: JSONObject.NULL)
        .put("editadaPorNome", os.editadaPorNome)
        .put("editadaEm", os.editadaEm)
        .put("confirmadaPorNome", os.confirmadaPorNome)
        .put("proposta", os.proposta?.let { jsonDe(it) } ?: JSONObject.NULL)
        .put("propostaPorNome", os.propostaPorNome)
        .put("propostaEm", os.propostaEm)
}

internal fun itensJson(l: List<ItemValor>) = JSONArray().apply {
    l.forEach { put(JSONObject().put("nome", it.nome).put("qtd", it.quantidade).put("preco", it.preco).put("custo", it.custo)) }
}

internal fun itensDe(a: JSONArray?) = if (a == null) emptyList() else (0 until a.length()).map {
    val o = a.getJSONObject(it)
    ItemValor(o.getString("nome"), o.getInt("qtd"), o.getDouble("preco"), o.optDouble("custo", 0.0))
}

internal fun orcamentoJson(o: Orcamento) = JSONObject()
    .put("min", o.minutosEstimados).put("desconto", o.desconto).put("enviadoEm", o.enviadoEm)
    .put("aprovadoPor", o.aprovadoPor).put("aprovadoVia", o.aprovadoVia).put("aprovadoEm", o.aprovadoEm)
    .put("registradoPor", o.registradoPor).put("itens", itensJson(o.itensAprovados)).put("hora", o.valorHoraAprovado)
    .put("recusadoMotivo", o.recusadoMotivo).put("recusadoEm", o.recusadoEm)

internal fun orcamentoDe(o: JSONObject) = Orcamento(
    o.optInt("min"), o.optDouble("desconto", 0.0), o.optLong("enviadoEm"),
    o.optString("aprovadoPor"), o.optString("aprovadoVia"), o.optLong("aprovadoEm"), o.optString("registradoPor"),
    itensDe(o.optJSONArray("itens")), o.optDouble("hora", 0.0), o.optString("recusadoMotivo"), o.optLong("recusadoEm"),
)

internal fun cobrancaJson(c: Cobranca) = JSONObject()
    .put("itens", itensJson(c.itens)).put("hora", c.valorHora).put("min", c.minutos).put("desconto", c.desconto)
    .put("pagamentos", JSONArray().apply {
        c.pagamentos.forEach {
            put(JSONObject().put("valor", it.valor).put("forma", it.forma.name).put("em", it.em).put("por", it.porNome).put("obs", it.obs))
        }
    })

internal fun cobrancaDe(o: JSONObject): Cobranca {
    val p = o.optJSONArray("pagamentos")
    return Cobranca(
        itensDe(o.optJSONArray("itens")), o.optDouble("hora", 0.0), o.optInt("min"), o.optDouble("desconto", 0.0),
        if (p == null) emptyList() else (0 until p.length()).map {
            val x = p.getJSONObject(it)
            Pagamento(x.getDouble("valor"), FormaPagamento.valueOf(x.getString("forma")), x.getLong("em"), x.optString("por"), x.optString("obs"))
        },
    )
}

internal fun pecasJson(l: List<Peca>) =
    JSONArray().apply { l.forEach { put(JSONObject().put("nome", it.nome).put("quantidade", it.quantidade)) } }

internal fun pecasDe(p: JSONArray) =
    (0 until p.length()).map { Peca(p.getJSONObject(it).getString("nome"), p.getJSONObject(it).getInt("quantidade")) }

internal fun osDe(o: JSONObject): OrdemServico {
    val p = o.getJSONArray("pecas")
    return OrdemServico(
        numero = o.getInt("numero"),
        data = o.getLong("data"),
        aeronave = o.getString("aeronave"),
        cliente = o.getString("cliente"),
        tipo = TipoManutencao.valueOf(o.getString("tipo")),
        problema = o.optString("problema"),
        pecas = (0 until p.length()).map {
            Peca(p.getJSONObject(it).getString("nome"), p.getJSONObject(it).getInt("quantidade"))
        },
        tecnicoId = o.getString("tecnicoId"),
        tecnicoNome = o.getString("tecnicoNome"),
        registradaPorNome = o.optString("registradaPorNome"),
        assinadaEm = o.getLong("assinadaEm"),
        fotos = o.optJSONArray("fotos")?.let { f -> (0 until f.length()).map { f.getString(it) } } ?: emptyList(),
        serie = o.optString("serie"),
        unidadeId = o.optString("unidadeId"),
        unidadeNome = o.optString("unidadeNome"),
        categoria = o.optString("categoria"),
        retorno = o.optBoolean("retorno"),
        alertas = o.optJSONArray("alertas")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList(),
        versoes = o.optJSONArray("versoes")?.let { v -> (0 until v.length()).map { osDe(v.getJSONObject(it)) } } ?: emptyList(),
        autorizada = o.optBoolean("autorizada", true),
        orcamento = o.optJSONObject("orcamento")?.let { orcamentoDe(it) },
        cobranca = o.optJSONObject("cobranca")?.let { cobrancaDe(it) },
        telefone = o.optString("telefone"),
        status = runCatching { StatusOs.valueOf(o.optString("status")) }.getOrDefault(StatusOs.Recebido),
        historico = o.optJSONArray("historico")?.let { h ->
            (0 until h.length()).map {
                val e = h.getJSONObject(it)
                EventoStatus(StatusOs.valueOf(e.getString("status")), e.optString("obs"), e.optString("por"), e.getLong("em"))
            }
        } ?: emptyList(),
        finalizacao = o.optJSONObject("finalizacao")?.let { f ->
            val c = f.getJSONArray("checklist")
            Finalizacao(
                servicoExecutado = f.getString("servico"),
                minutosMaoDeObra = f.getInt("minutos"),
                testeVoo = f.getBoolean("testeVoo"),
                testeVooObs = f.optString("testeVooObs"),
                checklist = (0 until c.length()).map { ItemChecklist(c.getJSONObject(it).getString("nome"), c.getJSONObject(it).getBoolean("ok")) },
                pecasExtras = pecasDe(f.getJSONArray("pecasExtras")),
                observacao = f.optString("obs"),
                tecnicoId = f.getString("tecnicoId"),
                tecnicoNome = f.getString("tecnicoNome"),
                assinadaEm = f.getLong("assinadaEm"),
            )
        },
        entrega = o.optJSONObject("entrega")?.let { e ->
            Entrega(
                e.getString("retiradoPor"), e.getString("assinatura"), e.getLong("em"), e.optString("por"), e.optString("unidade"),
                e.optString("cpf"), e.optBoolean("terceiro"), e.optString("proprietario"), e.optString("cpfProprietario"),
            )
        },
        editadaPorNome = o.optString("editadaPorNome"),
        editadaEm = o.optLong("editadaEm"),
        confirmadaPorNome = o.optString("confirmadaPorNome"),
        proposta = o.optJSONObject("proposta")?.let { osDe(it) },
        propostaPorNome = o.optString("propostaPorNome"),
        propostaEm = o.optLong("propostaEm"),
    )
}
