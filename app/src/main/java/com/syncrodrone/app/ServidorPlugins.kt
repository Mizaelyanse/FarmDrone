package com.syncrodrone.app

import org.json.JSONArray
import org.json.JSONObject

/* Plugins: status por empresa e pedidos de liberação (o suporte SYNCRONAG aprova). */

fun Servidor.statusPlugin(empresa: String, plugin: String): StatusPlugin {
    val o = JSONObject((dados.texto(K_PLUGINS + empresa) ?: "{}"))
    return runCatching { StatusPlugin.valueOf(o.optString(plugin)) }.getOrDefault(StatusPlugin.Disponivel)
}

fun Servidor.pluginAtivo(empresa: String, plugin: String) = statusPlugin(empresa, plugin) == StatusPlugin.Ativo

internal fun Servidor.definirStatusPlugin(empresa: String, plugin: String, st: StatusPlugin) {
    val o = JSONObject((dados.texto(K_PLUGINS + empresa) ?: "{}")).put(plugin, st.name)
    dados.gravar(K_PLUGINS + empresa to o.toString())
}

/** ADM: "tenho interesse" — o pedido vai para a SYNCRONAG. */
fun Servidor.pedirPlugin(s: Sessao, plugin: String) {
    exigeAdm(s)
    if (PLUGINS.none { it.id == plugin && it.pronto }) throw ErroServidor("Esse plugin ainda não está disponível.")
    if (statusPlugin(s.empresa, plugin) == StatusPlugin.Ativo) return
    definirStatusPlugin(s.empresa, plugin, StatusPlugin.Pendente)
    val lista = pedidos().filterNot { it.empresa == s.empresa && it.plugin == plugin } +
        PedidoPlugin(s.empresa, s.empresaNome, plugin, StatusPlugin.Pendente, s.nome, agora(), "", 0)
    gravarPedidos(lista)
    auditar(s, "Pediu o plugin ${PLUGINS.first { it.id == plugin }.nome}")
}

fun Servidor.pedidos(): List<PedidoPlugin> {
    val arr = JSONArray((dados.texto(K_PEDIDOS) ?: "[]"))
    return (0 until arr.length()).map {
        val o = arr.getJSONObject(it)
        PedidoPlugin(
            o.getString("empresa"), o.getString("empresaNome"), o.getString("plugin"),
            StatusPlugin.valueOf(o.getString("status")), o.getString("pedidoPor"), o.getLong("em"),
            o.optString("respondidoPor"), o.optLong("respondidoEm"),
        )
    }.sortedByDescending { it.em }
}

/** Suporte SYNCRONAG aprova ou recusa; aprovado, o menu do plugin aparece para a empresa. */
fun Servidor.responderPedido(s: Sessao, empresa: String, plugin: String, aprovar: Boolean) {
    if (!s.suporte) throw ErroServidor("Só o suporte SYNCRONAG libera plugins.")
    val st = if (aprovar) StatusPlugin.Ativo else StatusPlugin.Recusado
    definirStatusPlugin(empresa, plugin, st)
    gravarPedidos(pedidos().map {
        if (it.empresa == empresa && it.plugin == plugin && it.status == StatusPlugin.Pendente)
            it.copy(status = st, respondidoPor = s.nome, respondidoEm = agora()) else it
    })
    val nome = PLUGINS.first { it.id == plugin }.nome
    novoAviso(
        empresa, 0,
        if (aprovar) "Plugin liberado: $nome" else "Plugin não liberado: $nome",
        if (aprovar) "A SYNCRONAG liberou o plugin. O menu já está disponível."
        else "Fale com a SYNCRONAG para saber mais.",
    )
    auditar(empresa, "SYNCRONAG", "Suporte", if (aprovar) "Liberou o plugin $nome" else "Recusou o plugin $nome")
}

internal fun Servidor.gravarPedidos(lista: List<PedidoPlugin>) {
    val arr = JSONArray()
    lista.forEach {
        arr.put(
            JSONObject().put("empresa", it.empresa).put("empresaNome", it.empresaNome).put("plugin", it.plugin)
                .put("status", it.status.name).put("pedidoPor", it.pedidoPor).put("em", it.em)
                .put("respondidoPor", it.respondidoPor).put("respondidoEm", it.respondidoEm),
        )
    }
    dados.gravar(K_PEDIDOS to arr.toString())
}
