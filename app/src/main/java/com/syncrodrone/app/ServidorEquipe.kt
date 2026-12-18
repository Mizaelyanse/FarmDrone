package com.syncrodrone.app

import android.content.Context
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import org.json.JSONArray
import org.json.JSONObject

/* Equipe da empresa: pessoas (técnicos e ADM), unidades, senhas e logo. */

fun Servidor.usuarios(empresa: String): List<Usuario> {
    val arr = JSONArray((dados.texto(K_USUARIOS + empresa) ?: "[]"))
    return (0 until arr.length()).map {
        val o = arr.getJSONObject(it)
        Usuario(
            o.getString("id"), empresa, o.getString("login"), o.getString("nome"),
            Papel.valueOf(o.getString("papel")), o.getBoolean("ativo"),
            o.getString("sal"), o.getString("hash"), o.optString("unidade"),
        )
    }.sortedBy { it.nome.lowercase() }
}

/** Pessoas que podem assinar OS (ativas). */
fun Servidor.assinantes(s: Sessao) = usuarios(s.empresa).filter { it.ativo }

fun Servidor.criarTecnico(s: Sessao, nome: String, login: String, senha: String, unidadeId: String) {
    exigeAdm(s)
    val lista = usuarios(s.empresa)
    val l = normalizar(login)
    validaUsuario(lista, null, nome, l)
    validaSenha(senha)
    if (unidades(s.empresa).none { it.id == unidadeId }) throw ErroServidor("Escolha a unidade do técnico.")
    val (sal, hash) = gerarHash(senha)
    salvarUsuarios(
        s.empresa,
        lista + Usuario(UUID.randomUUID().toString(), s.empresa, l, nome.trim(), Papel.TECNICO, true, sal, hash, unidadeId),
    )
}

/** ADM muda nome, usuário, senha (se informada) e bloqueio de um técnico. */
fun Servidor.editarTecnico(s: Sessao, id: String, nome: String, login: String, novaSenha: String, ativo: Boolean, unidadeId: String) {
    exigeAdm(s)
    val lista = usuarios(s.empresa)
    val atual = lista.firstOrNull { it.id == id } ?: throw ErroServidor("Técnico não encontrado.")
    if (atual.papel == Papel.ADM) throw ErroServidor("Administradores só são alterados pelo suporte SYNCRONAG.")
    val l = normalizar(login)
    validaUsuario(lista, id, nome, l)
    if (unidades(s.empresa).none { it.id == unidadeId }) throw ErroServidor("Escolha a unidade do técnico.")
    var novo = atual.copy(nome = nome.trim(), login = l, ativo = ativo, unidadeId = unidadeId)
    if (novaSenha.isNotEmpty()) {
        validaSenha(novaSenha)
        val (sal, hash) = gerarHash(novaSenha)
        novo = novo.copy(sal = sal, hash = hash)
    }
    salvarUsuarios(s.empresa, lista.map { if (it.id == id) novo else it })
}

fun Servidor.unidades(empresa: String): List<Unidade> {
    val arr = JSONArray((dados.texto(K_UNIDADES + empresa) ?: "[]"))
    return (0 until arr.length()).map { Unidade(arr.getJSONObject(it).getString("id"), arr.getJSONObject(it).getString("nome")) }
        .sortedBy { it.nome.lowercase() }
}

fun Servidor.unidade(empresa: String, id: String) = unidades(empresa).firstOrNull { it.id == id }

/** ADM cria uma unidade com o nome que quiser. Devolve a unidade criada. */
fun Servidor.criarUnidade(s: Sessao, nome: String): Unidade {
    exigeAdm(s)
    val n = nome.trim()
    if (n.length < 2) throw ErroServidor("Digite o nome da unidade.")
    val lista = unidades(s.empresa)
    if (lista.any { normalizar(it.nome) == normalizar(n) }) throw ErroServidor("Já existe uma unidade com esse nome.")
    val u = Unidade(UUID.randomUUID().toString(), n)
    gravarUnidades(s.empresa, lista + u)
    return u
}

fun Servidor.renomearUnidade(s: Sessao, id: String, nome: String) {
    exigeAdm(s)
    val n = nome.trim()
    if (n.length < 2) throw ErroServidor("Digite o nome da unidade.")
    val lista = unidades(s.empresa)
    if (lista.any { it.id != id && normalizar(it.nome) == normalizar(n) }) throw ErroServidor("Já existe uma unidade com esse nome.")
    gravarUnidades(s.empresa, lista.map { if (it.id == id) it.copy(nome = n) else it })
    // OS abertas passam a mostrar o nome novo
    gravarOrdens(s, ordens(s).map { if (it.unidadeId == id && it.status.aberta) it.copy(unidadeNome = n) else it })
}

internal fun Servidor.gravarUnidades(empresa: String, lista: List<Unidade>) {
    val arr = JSONArray()
    lista.forEach { arr.put(JSONObject().put("id", it.id).put("nome", it.nome)) }
    dados.gravar(K_UNIDADES + empresa to arr.toString())
}

/** Assinatura: a senha de login daquela pessoa. */
fun Servidor.confereAssinatura(s: Sessao, usuarioId: String, senha: String): Boolean {
    val u = usuarios(s.empresa).firstOrNull { it.id == usuarioId && it.ativo } ?: return false
    return confere(u, senha)
}

internal fun Servidor.validaUsuario(lista: List<Usuario>, id: String?, nome: String, login: String) {
    if (nome.trim().split(Regex("\\s+")).size < 2) throw ErroServidor("Digite o nome completo (nome e sobrenome).")
    if (login.length < 3) throw ErroServidor("O usuário precisa ter pelo menos 3 letras (sem espaço).")
    if (lista.any { it.id != id && it.login == login }) throw ErroServidor("Esse usuário já existe na empresa.")
    if (lista.any { it.id != id && it.nome.equals(nome.trim(), ignoreCase = true) })
        throw ErroServidor("Já existe alguém com esse nome completo.")
}

internal fun Servidor.validaSenha(senha: String) {
    if (senha.length < 6) throw ErroServidor("A senha precisa ter pelo menos 6 caracteres.")
}

internal fun Servidor.salvarUsuarios(empresa: String, lista: List<Usuario>) {
    val arr = JSONArray()
    lista.forEach {
        arr.put(
            JSONObject().put("id", it.id).put("login", it.login).put("nome", it.nome)
                .put("papel", it.papel.name).put("ativo", it.ativo)
                .put("sal", it.sal).put("hash", it.hash).put("unidade", it.unidadeId),
        )
    }
    dados.gravar(K_USUARIOS + empresa to arr.toString())
}

/** Modo de teste: o ADM troca a logo (depois isso fica só no painel do suporte). */
fun Servidor.definirLogo(ctx: Context, s: Sessao, uri: android.net.Uri): Boolean {
    exigeAdm(s)
    return Fotos.guardarLogo(ctx, s.empresa, uri)
}

internal fun Servidor.confere(u: Usuario, senha: String): Boolean =
    b64(derivar(senha, java.util.Base64.getDecoder().decode(u.sal))) == u.hash

internal fun Servidor.gerarHash(senha: String): Pair<String, String> {
    val sal = ByteArray(16).also { SecureRandom().nextBytes(it) }
    return b64(sal) to b64(derivar(senha, sal))
}

internal fun Servidor.derivar(senha: String, sal: ByteArray): ByteArray =
    SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        .generateSecret(PBEKeySpec(senha.toCharArray(), sal, 20_000, 256))
        .encoded

internal fun Servidor.b64(b: ByteArray) = java.util.Base64.getEncoder().encodeToString(b)
