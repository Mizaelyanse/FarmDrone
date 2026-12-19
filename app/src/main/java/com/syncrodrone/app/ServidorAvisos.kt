package com.syncrodrone.app

import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

/* Avisos para o administrador (viram notificação) e verificação de atrasos. */

/** O que os técnicos fazem vira aviso para o ADM (o que o próprio ADM faz, não). */
internal fun Servidor.avisar(s: Sessao, numero: Int, titulo: String, texto: String) {
    if (s.adm) return
    novoAviso(s.empresa, numero, titulo, texto)
}

internal fun Servidor.novoAviso(empresa: String, numero: Int, titulo: String, texto: String) {
    val novo = Aviso(UUID.randomUUID().toString(), numero, titulo, texto, agora(), notificado = false, lido = false)
    gravarAvisos(empresa, (avisos(empresa) + novo).takeLast(300))
}

/** OS abertas há mais de 7 dias úteis viram aviso para o ADM (uma vez por OS). */
fun Servidor.verificarAtrasos(s: Sessao) {
    if (!s.adm) return
    val chave = K_ATRASOS + s.empresa
    val ja = dados.conjunto(chave).toMutableSet()
    val prazo = regras(s.empresa).prazoAtraso
    ordens(s).filter { it.finalizacao == null && it.status.aberta && Inteligencia.atrasada(it, prazo = prazo) && "${it.numero}" !in ja }
        .forEach {
            novoAviso(
                s.empresa, it.numero, "Atraso · OS nº %04d".format(it.numero),
                "${it.cliente} — ${it.aeronave} (${it.unidadeNome}) há ${Inteligencia.diasNaOficina(it)} dias úteis na oficina. " +
                    "Status: ${it.status.rotulo}. Causa provável: ${Inteligencia.causaAtraso(it)}.",
            )
            ja += "${it.numero}"
        }
    dados.gravar(chave to ja)
}

fun Servidor.avisos(empresa: String): List<Aviso> {
    val arr = JSONArray((dados.texto(K_AVISOS + empresa) ?: "[]"))
    return (0 until arr.length()).map {
        val o = arr.getJSONObject(it)
        Aviso(
            o.getString("id"), o.getInt("numero"), o.getString("titulo"), o.getString("texto"),
            o.getLong("em"), o.getBoolean("notificado"), o.getBoolean("lido"),
        )
    }
}

/** Avisos que ainda não viraram notificação no celular do ADM; já marca como notificados. */
fun Servidor.avisosParaNotificar(s: Sessao): List<Aviso> {
    if (!s.adm) return emptyList()
    val todos = avisos(s.empresa)
    val novos = todos.filter { !it.notificado }
    if (novos.isNotEmpty()) gravarAvisos(s.empresa, todos.map { it.copy(notificado = true) })
    return novos
}

fun Servidor.marcarAvisosLidos(s: Sessao) {
    if (!s.adm) return
    gravarAvisos(s.empresa, avisos(s.empresa).map { it.copy(lido = true, notificado = true) })
}

internal fun Servidor.gravarAvisos(empresa: String, lista: List<Aviso>) {
    val arr = JSONArray()
    lista.forEach {
        arr.put(
            JSONObject().put("id", it.id).put("numero", it.numero).put("titulo", it.titulo).put("texto", it.texto)
                .put("em", it.em).put("notificado", it.notificado).put("lido", it.lido),
        )
    }
    dados.gravar(K_AVISOS + empresa to arr.toString())
}
