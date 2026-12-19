package com.syncrodrone.app

import org.json.JSONArray
import org.json.JSONObject

/**
 * Auditoria: tudo o que alguém faz no app vira uma linha (quando, quem e o quê).
 * Só se acrescenta: nenhuma tela ou função apaga ou altera uma linha.
 */
data class RegistroAuditoria(val em: Long, val porNome: String, val papel: String, val acao: String, val os: Int = 0)

internal fun Servidor.auditar(s: Sessao, acao: String, os: Int = 0) =
    auditar(s.empresa, s.nome, s.papel.rotulo, acao, os)

internal fun Servidor.auditar(empresa: String, porNome: String, papel: String, acao: String, os: Int = 0) {
    val arr = JSONArray(dados.texto(K_AUDITORIA + empresa) ?: "[]")
    arr.put(JSONObject().put("em", agora()).put("por", porNome).put("papel", papel).put("acao", acao).put("os", os))
    dados.gravar(K_AUDITORIA + empresa to arr.toString())
}

/** Acesso a dados que podem vazar (ver CPF completo, baixar/compartilhar PDF, exportar planilha). */
fun Servidor.registrarAcesso(s: Sessao, acao: String, os: Int = 0) = auditar(s, acao, os)

/** Linhas da empresa, mais novas primeiro. Só o ADM consulta. */
fun Servidor.auditoria(s: Sessao): List<RegistroAuditoria> {
    exigeAdm(s)
    val arr = JSONArray(dados.texto(K_AUDITORIA + s.empresa) ?: "[]")
    return (0 until arr.length()).map {
        val o = arr.getJSONObject(it)
        RegistroAuditoria(o.getLong("em"), o.getString("por"), o.optString("papel"), o.getString("acao"), o.optInt("os"))
    }.reversed()
}

/** Busca por pessoa, ação ou nº de OS (sem acento, maiúscula/minúscula tanto faz). */
fun filtrarAuditoria(lista: List<RegistroAuditoria>, busca: String): List<RegistroAuditoria> {
    val palavras = busca.split(Regex("\\s+")).map { normalizar(it) }.filter { it.isNotEmpty() }
    if (palavras.isEmpty()) return lista
    return lista.filter { r ->
        val t = normalizar(r.porNome) + " " + normalizar(r.acao) + " " + normalizar(r.papel) +
            if (r.os > 0) " " + "%04d".format(r.os) + " ${r.os}" else ""
        palavras.all { t.contains(it) }
    }
}
