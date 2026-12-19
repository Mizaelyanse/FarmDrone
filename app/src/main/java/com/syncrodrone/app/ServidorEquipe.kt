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
            o.optInt("falhas"), o.optLong("esperaAte"), o.optBoolean("travado"), o.optBoolean("excluido"),
        )
    }.sortedBy { it.nome.lowercase() }
}

/** Pessoas que podem assinar OS (ativas). */
fun Servidor.assinantes(s: Sessao) = usuarios(s.empresa).filter { it.ativo && !it.excluido }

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
    auditar(s, "Cadastrou o técnico ${nome.trim()} (${unidade(s.empresa, unidadeId)?.nome})")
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
        novo = novo.copy(sal = sal, hash = hash, falhas = 0, esperaAte = 0, travado = false)
    }
    salvarUsuarios(s.empresa, lista.map { if (it.id == id) novo else it })
    auditar(s, "Alterou o técnico ${nome.trim()}" + (if (novaSenha.isNotEmpty()) ", com senha nova" else "") + (if (ativo != atual.ativo) (if (ativo) ", desbloqueado" else ", bloqueado") else ""))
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
    auditar(s, "Criou a unidade $n")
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
    auditar(s, "Renomeou uma unidade para $n")
}

internal fun Servidor.gravarUnidades(empresa: String, lista: List<Unidade>) {
    val arr = JSONArray()
    lista.forEach { arr.put(JSONObject().put("id", it.id).put("nome", it.nome)) }
    dados.gravar(K_UNIDADES + empresa to arr.toString())
}

/** Assinatura: a senha de login daquela pessoa. */
/** Assinatura com a senha de login. Devolve null se ok, ou a mensagem do erro (senha errada, espera, travado). */
fun Servidor.assinar(s: Sessao, usuarioId: String, senha: String): String? {
    if (usuarios(s.empresa).none { it.id == usuarioId && it.ativo }) return "Técnico não encontrado ou bloqueado."
    return verificarSenha(s.empresa, usuarioId, senha)
}

/*
 * Limite de tentativas (vale para login e assinatura, que usam a mesma senha):
 * 4 erros -> espera de 1 minuto; mais 2 erros -> travado até o ADM destravar
 * (se for o ADM, quem destrava é o suporte SYNCRONAG).
 */
const val TENTATIVAS_ANTES_DA_ESPERA = 4
const val TENTATIVAS_DEPOIS_DA_ESPERA = 2
const val ESPERA_MS = 60_000L

/** Confere a senha contando as tentativas. Devolve null se ok, ou a mensagem para mostrar. */
fun Servidor.verificarSenha(empresa: String, usuarioId: String, senha: String): String? {
    val lista = usuarios(empresa)
    val u = lista.firstOrNull { it.id == usuarioId } ?: return "Usuário não encontrado."
    val agora = agora()
    if (u.travado) return mensagemTravado(u)
    if (agora < u.esperaAte) return "Muitas tentativas. Aguarde ${((u.esperaAte - agora) / 1000) + 1} segundos."
    if (confere(u, senha)) {
        if (u.falhas > 0 || u.esperaAte > 0) salvarUsuarios(empresa, lista.map { if (it.id == u.id) it.copy(falhas = 0, esperaAte = 0) else it })
        return null
    }
    val falhas = u.falhas + 1
    val novo = when {
        falhas >= TENTATIVAS_ANTES_DA_ESPERA + TENTATIVAS_DEPOIS_DA_ESPERA -> u.copy(falhas = falhas, travado = true, esperaAte = 0)
        falhas == TENTATIVAS_ANTES_DA_ESPERA -> u.copy(falhas = falhas, esperaAte = agora + ESPERA_MS)
        else -> u.copy(falhas = falhas)
    }
    salvarUsuarios(empresa, lista.map { if (it.id == u.id) novo else it })
    return when {
        novo.travado -> {
            val titulo = "Usuário travado: ${u.nome}"
            val texto = "Errou a senha ${falhas} vezes. " + if (u.papel == Papel.ADM) "Quem destrava é o suporte SYNCRONAG." else "Destrave em Técnicos e unidades."
            novoAviso(empresa, 0, titulo, texto)
            if (u.papel == Papel.ADM) novoAviso(EMPRESA_SUPORTE, 0, titulo, "Empresa $empresa. $texto")
            mensagemTravado(novo)
        }
        novo.esperaAte > agora -> "Senha incorreta. Muitas tentativas: aguarde 1 minuto."
        falhas > TENTATIVAS_ANTES_DA_ESPERA ->
            "Senha incorreta. Mais ${TENTATIVAS_ANTES_DA_ESPERA + TENTATIVAS_DEPOIS_DA_ESPERA - falhas} tentativa(s) antes de travar."
        else -> "Senha incorreta."
    }
}

private fun mensagemTravado(u: Usuario) =
    "Usuário travado por excesso de tentativas. " +
        if (u.papel == Papel.ADM) "Fale com o suporte SYNCRONAG." else "Peça ao administrador para destravar."

/** ADM destrava um técnico da empresa. */
fun Servidor.destravar(s: Sessao, usuarioId: String) {
    exigeAdm(s)
    val lista = usuarios(s.empresa)
    val u = lista.firstOrNull { it.id == usuarioId } ?: throw ErroServidor("Usuário não encontrado.")
    if (u.papel == Papel.ADM) throw ErroServidor("Administrador travado só o suporte SYNCRONAG destrava.")
    salvarUsuarios(s.empresa, lista.map { if (it.id == usuarioId) it.copy(falhas = 0, esperaAte = 0, travado = false) else it })
    auditar(s, "Destravou a senha de ${u.nome}")
}

/** Suporte: administradores travados de todas as empresas. */
fun Servidor.admsTravados(): List<Usuario> =
    JSONObject(dados.texto(K_EMPRESAS) ?: "{}").keys().asSequence().toList()
        .flatMap { usuarios(it) }.filter { it.papel == Papel.ADM && it.travado }

fun Servidor.destravarAdm(s: Sessao, empresa: String, usuarioId: String) {
    if (!s.suporte) throw ErroServidor("Só o suporte SYNCRONAG destrava administradores.")
    salvarUsuarios(empresa, usuarios(empresa).map { if (it.id == usuarioId) it.copy(falhas = 0, esperaAte = 0, travado = false) else it })
}

/** Qualquer pessoa troca a própria senha, confirmando a atual. */
fun Servidor.trocarMinhaSenha(s: Sessao, atual: String, nova: String, repetir: String) {
    verificarSenha(s.empresa, s.usuarioId, atual)?.let { throw ErroServidor(if (it == "Senha incorreta.") "Senha atual incorreta." else it) }
    if (nova != repetir) throw ErroServidor("A nova senha e a repetição não são iguais.")
    if (nova == atual) throw ErroServidor("A nova senha precisa ser diferente da atual.")
    validaSenha(nova)
    val (sal, hash) = gerarHash(nova)
    salvarUsuarios(s.empresa, usuarios(s.empresa).map { if (it.id == s.usuarioId) it.copy(sal = sal, hash = hash) else it })
    auditar(s, "Trocou a própria senha")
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
                .put("sal", it.sal).put("hash", it.hash).put("unidade", it.unidadeId)
                .put("falhas", it.falhas).put("esperaAte", it.esperaAte).put("travado", it.travado)
                .put("excluido", it.excluido),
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

// ---------- Exclusão de conta (LGPD) ----------

/** Qualquer pessoa pede a exclusão da própria conta; quem conclui é o suporte SYNCRONAG. */
fun Servidor.pedirExclusaoConta(s: Sessao, contato: String, motivo: String) {
    if (contato.isBlank()) throw ErroServidor("Informe um e-mail ou telefone para retorno.")
    if (pedidosExclusao().any { it.empresa == s.empresa && it.usuarioId == s.usuarioId && it.concluidoEm == 0L })
        throw ErroServidor("Já existe um pedido de exclusão em andamento para esta conta.")
    val p = PedidoExclusao(UUID.randomUUID().toString(), s.empresa, s.empresaNome, s.usuarioId, s.nome, contato.trim(), motivo.trim(), agora())
    gravarPedidosExclusao(pedidosExclusao() + p)
    novoAviso(EMPRESA_SUPORTE, 0, "Pedido de exclusão de conta", "${s.nome} (${s.empresaNome}). Contato: ${contato.trim()}")
    if (!s.adm) novoAviso(s.empresa, 0, "Pedido de exclusão de conta", "${s.nome} pediu a exclusão da conta à SYNCRONAG.")
    auditar(s, "Pediu a exclusão da própria conta à SYNCRONAG")
}

fun Servidor.pedidosExclusao(): List<PedidoExclusao> {
    val arr = JSONArray(dados.texto(K_EXCLUSOES) ?: "[]")
    return (0 until arr.length()).map {
        val o = arr.getJSONObject(it)
        PedidoExclusao(
            o.getString("id"), o.getString("empresa"), o.getString("empresaNome"), o.getString("usuario"),
            o.getString("nome"), o.getString("contato"), o.optString("motivo"), o.getLong("em"),
            o.optLong("concluidoEm"), o.optString("concluidoPor"),
        )
    }.sortedByDescending { it.em }
}

/**
 * Suporte conclui: apaga login, senha e contato da conta. O nome continua só nas
 * OS já assinadas (registro do serviço prestado, guardado para auditoria e defesa legal).
 */
fun Servidor.concluirExclusao(s: Sessao, pedidoId: String) {
    if (!s.suporte) throw ErroServidor("Só o suporte SYNCRONAG conclui exclusões.")
    val p = pedidosExclusao().firstOrNull { it.id == pedidoId } ?: throw ErroServidor("Pedido não encontrado.")
    if (p.concluidoEm > 0) return
    val (sal, hash) = gerarHash(UUID.randomUUID().toString())
    salvarUsuarios(p.empresa, usuarios(p.empresa).map {
        if (it.id == p.usuarioId) it.copy(login = "excluido-" + it.id.take(8), sal = sal, hash = hash, ativo = false, travado = false, excluido = true)
        else it
    })
    gravarPedidosExclusao(pedidosExclusao().map {
        if (it.id == pedidoId) it.copy(contato = "", motivo = "", concluidoEm = agora(), concluidoPor = s.nome) else it
    })
}

private fun Servidor.gravarPedidosExclusao(lista: List<PedidoExclusao>) {
    val arr = JSONArray()
    lista.forEach {
        arr.put(
            JSONObject().put("id", it.id).put("empresa", it.empresa).put("empresaNome", it.empresaNome)
                .put("usuario", it.usuarioId).put("nome", it.nome).put("contato", it.contato).put("motivo", it.motivo)
                .put("em", it.em).put("concluidoEm", it.concluidoEm).put("concluidoPor", it.concluidoPor),
        )
    }
    dados.gravar(K_EXCLUSOES to arr.toString())
}

// ---------- Regras da oficina (ADM) ----------

fun Servidor.regras(empresa: String): RegrasOficina {
    val t = dados.texto(K_REGRAS + empresa) ?: return RegrasOficina()
    val o = JSONObject(t)
    val cats = o.optJSONObject("categorias")
    val chk = o.optJSONArray("checklist")
    return RegrasOficina(
        prazoAtraso = o.optInt("prazoAtraso", Inteligencia.ATRASO_DIAS_UTEIS),
        retornoDias = o.optInt("retornoDias", Inteligencia.RETORNO_DIAS),
        categorias = if (cats == null) Inteligencia.CATEGORIAS else linkedMapOf<String, List<String>>().apply {
            val ordem = o.optJSONArray("ordem")
            val nomes = if (ordem != null) (0 until ordem.length()).map { ordem.getString(it) } else cats.keys().asSequence().toList()
            nomes.forEach { n -> val a = cats.getJSONArray(n); put(n, (0 until a.length()).map { a.getString(it) }) }
        },
        checklist = if (chk == null) CHECKLIST_PREVENTIVA else (0 until chk.length()).map { chk.getString(it) },
    )
}

fun Servidor.salvarRegras(s: Sessao, r: RegrasOficina) {
    exigeAdm(s)
    if (r.prazoAtraso !in 1..60) throw ErroServidor("O prazo de atraso precisa ser de 1 a 60 dias úteis.")
    if (r.retornoDias !in 1..365) throw ErroServidor("O prazo de retorno precisa ser de 1 a 365 dias.")
    val cats = r.categorias.filterKeys { it.isNotBlank() }
    if (cats.isEmpty()) throw ErroServidor("Deixe pelo menos uma categoria de problema.")
    val chk = r.checklist.map { it.trim() }.filter { it.isNotBlank() }
    if (chk.isEmpty()) throw ErroServidor("Deixe pelo menos um item no checklist.")
    val o = JSONObject()
        .put("prazoAtraso", r.prazoAtraso).put("retornoDias", r.retornoDias)
        .put("ordem", JSONArray(cats.keys.toList()))
        .put("categorias", JSONObject().apply { cats.forEach { (k, v) -> put(k.trim(), JSONArray(v.map { it.trim() }.filter { it.isNotBlank() })) } })
        .put("checklist", JSONArray(chk))
    dados.gravar(K_REGRAS + s.empresa to o.toString())
    auditar(s, "Alterou as regras da oficina (prazo ${r.prazoAtraso} dias úteis, retorno ${r.retornoDias} dias)")
}

// ---------- Nome da empresa e do próprio ADM ----------

/** O ADM troca o nome da empresa. O login aceita o nome novo e o código original. */
fun Servidor.renomearEmpresa(s: Sessao, nome: String): Sessao {
    exigeAdm(s)
    val n = nome.trim()
    if (n.length < 3) throw ErroServidor("O nome da empresa precisa ter pelo menos 3 letras.")
    val todas = JSONObject(dados.texto(K_EMPRESAS) ?: "{}")
    todas.keys().asSequence().filter { it != s.empresa }.forEach { c ->
        val outra = todas.getJSONObject(c).getString("nome")
        if (normalizar(c) == normalizar(n) || normalizar(outra) == normalizar(n))
            throw ErroServidor("Já existe uma empresa com esse nome.")
    }
    todas.getJSONObject(s.empresa).put("nome", n)
    dados.gravar(K_EMPRESAS to todas.toString())
    auditar(s, "Mudou o nome da empresa de ${s.empresaNome} para $n")
    return s.copy(empresaNome = n)
}

/** O ADM troca o próprio nome completo (é o nome que aparece nas OS que ele assina). */
fun Servidor.mudarMeuNome(s: Sessao, nome: String): Sessao {
    exigeAdm(s)
    val lista = usuarios(s.empresa)
    val eu = lista.firstOrNull { it.id == s.usuarioId } ?: throw ErroServidor("Usuário não encontrado.")
    validaUsuario(lista, eu.id, nome, eu.login)
    salvarUsuarios(s.empresa, lista.map { if (it.id == eu.id) it.copy(nome = nome.trim()) else it })
    auditar(s, "Mudou o próprio nome de ${s.nome} para ${nome.trim()}")
    return s.copy(nome = nome.trim())
}

/** Acha a empresa pelo código ou pelo nome atual (depois de renomeada). */
internal fun Servidor.empresaPorNomeOuCodigo(digitado: String): Empresa? {
    empresa(normalizar(digitado))?.let { return it }
    val todas = JSONObject(dados.texto(K_EMPRESAS) ?: "{}")
    val c = todas.keys().asSequence().firstOrNull { normalizar(todas.getJSONObject(it).getString("nome")) == normalizar(digitado) }
    return c?.let { empresa(it) }
}
