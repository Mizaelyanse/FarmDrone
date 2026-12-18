package com.syncrodrone.app

import android.content.Context
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import java.text.Normalizer
import java.util.UUID
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

// ======================= Modelos =======================

enum class Papel(val rotulo: String) { ADM("Administrador"), TECNICO("Técnico") }

data class Empresa(val codigo: String, val nome: String, val ativa: Boolean)

data class Usuario(
    val id: String,
    val empresa: String,
    val login: String,
    val nome: String, // nome completo: é o que aparece na OS
    val papel: Papel,
    val ativo: Boolean,
    val sal: String,
    val hash: String,
)

/** Quem está usando o app agora. */
data class Sessao(
    val empresa: String,
    val empresaNome: String,
    val usuarioId: String,
    val login: String,
    val nome: String,
    val papel: Papel,
) {
    val adm get() = papel == Papel.ADM
}

data class Peca(val nome: String, val quantidade: Int)

enum class TipoManutencao(val rotulo: String) { Preventiva("Preventiva"), Corretiva("Corretiva") }

data class OrdemServico(
    val numero: Int,
    val data: Long, // dia do serviço (meia-noite UTC, como o seletor de data devolve)
    val aeronave: String,
    val cliente: String,
    val tipo: TipoManutencao,
    val problema: String,
    val pecas: List<Peca>,
    val tecnicoId: String, // quem assinou (com a senha dele)
    val tecnicoNome: String,
    val registradaPorNome: String, // quem estava logado no celular
    val assinadaEm: Long,
    val fotos: List<String> = emptyList(), // só no registro; a edição não muda as fotos
    // Última edição aplicada
    val editadaPorNome: String = "",
    val editadaEm: Long = 0,
    val confirmadaPorNome: String = "", // ADM que aprovou a edição do técnico
    // Edição feita por técnico, esperando o administrador confirmar
    val proposta: OrdemServico? = null,
    val propostaPorNome: String = "",
    val propostaEm: Long = 0,
) {
    val pendente get() = proposta != null
}

/** Erro com mensagem pronta para mostrar na tela. */
class ErroServidor(mensagem: String) : Exception(mensagem)

/** "Oficina São João" -> "oficinasaojoao": o mesmo jeito de digitar sempre acha a empresa. */
fun normalizar(texto: String): String =
    Normalizer.normalize(texto.trim().lowercase(), Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .replace(Regex("[^a-z0-9._-]"), "")

// ======================= Servidor =======================

/**
 * "Servidor" do app. Por enquanto roda dentro do celular (modo de teste),
 * com a mesma organização do banco na nuvem:
 *
 *   empresas/{codigo}                 nome, ativa
 *   empresas/{codigo}/usuarios/{id}   login, nome, papel, ativo, senha (hash)
 *   empresas/{codigo}/ordens/{numero} dados da OS
 *
 * Cada empresa só enxerga a própria pasta. Na troca para o Firebase, só
 * esta classe muda; as telas continuam iguais.
 */
class Servidor(context: Context) {
    private val contexto = context.applicationContext
    private val prefs = context.getSharedPreferences("servidor_teste", Context.MODE_PRIVATE)

    init {
        if (!prefs.getBoolean("semeado", false)) semear()
    }

    // ---------- Login ----------

    fun sessaoAtual(): Sessao? {
        val emp = prefs.getString(S_EMPRESA, null) ?: return null
        val id = prefs.getString(S_USUARIO, null) ?: return null
        val empresa = empresa(emp) ?: return null
        val u = usuarios(emp).firstOrNull { it.id == id } ?: return null
        if (!empresa.ativa || !u.ativo) return null
        return sessaoDe(empresa, u)
    }

    fun entrar(empresaDigitada: String, loginDigitado: String, senha: String): Sessao {
        if (empresaDigitada.isBlank() || loginDigitado.isBlank() || senha.isEmpty())
            throw ErroServidor("Preencha empresa, usuário e senha.")
        val empresa = empresa(normalizar(empresaDigitada))
            ?: throw ErroServidor("Empresa não encontrada.")
        val u = usuarios(empresa.codigo).firstOrNull { it.login == normalizar(loginDigitado) }
        if (u == null || !confere(u, senha)) throw ErroServidor("Usuário ou senha incorretos.")
        if (!empresa.ativa) throw ErroServidor("Acesso da empresa suspenso. Fale com o suporte SYNCRO Drone.")
        if (!u.ativo) throw ErroServidor("Usuário bloqueado. Fale com o administrador da empresa.")
        prefs.edit().putString(S_EMPRESA, empresa.codigo).putString(S_USUARIO, u.id).apply()
        return sessaoDe(empresa, u)
    }

    fun sair() = prefs.edit().remove(S_EMPRESA).remove(S_USUARIO).apply()

    private fun sessaoDe(e: Empresa, u: Usuario) =
        Sessao(e.codigo, e.nome, u.id, u.login, u.nome, u.papel)

    // ---------- Usuários da empresa ----------

    fun usuarios(empresa: String): List<Usuario> {
        val arr = JSONArray(prefs.getString(K_USUARIOS + empresa, "[]"))
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Usuario(
                o.getString("id"), empresa, o.getString("login"), o.getString("nome"),
                Papel.valueOf(o.getString("papel")), o.getBoolean("ativo"),
                o.getString("sal"), o.getString("hash"),
            )
        }.sortedBy { it.nome.lowercase() }
    }

    /** Pessoas que podem assinar OS (ativas). */
    fun assinantes(s: Sessao) = usuarios(s.empresa).filter { it.ativo }

    fun criarTecnico(s: Sessao, nome: String, login: String, senha: String) {
        exigeAdm(s)
        val lista = usuarios(s.empresa)
        val l = normalizar(login)
        validaUsuario(lista, null, nome, l)
        validaSenha(senha)
        val (sal, hash) = gerarHash(senha)
        salvarUsuarios(
            s.empresa,
            lista + Usuario(UUID.randomUUID().toString(), s.empresa, l, nome.trim(), Papel.TECNICO, true, sal, hash),
        )
    }

    /** ADM muda nome, usuário, senha (se informada) e bloqueio de um técnico. */
    fun editarTecnico(s: Sessao, id: String, nome: String, login: String, novaSenha: String, ativo: Boolean) {
        exigeAdm(s)
        val lista = usuarios(s.empresa)
        val atual = lista.firstOrNull { it.id == id } ?: throw ErroServidor("Técnico não encontrado.")
        if (atual.papel == Papel.ADM) throw ErroServidor("Administradores só são alterados pelo suporte SYNCRO Drone.")
        val l = normalizar(login)
        validaUsuario(lista, id, nome, l)
        var novo = atual.copy(nome = nome.trim(), login = l, ativo = ativo)
        if (novaSenha.isNotEmpty()) {
            validaSenha(novaSenha)
            val (sal, hash) = gerarHash(novaSenha)
            novo = novo.copy(sal = sal, hash = hash)
        }
        salvarUsuarios(s.empresa, lista.map { if (it.id == id) novo else it })
    }

    fun excluirTecnico(s: Sessao, id: String) {
        exigeAdm(s)
        val lista = usuarios(s.empresa)
        if (lista.firstOrNull { it.id == id }?.papel == Papel.ADM)
            throw ErroServidor("Administradores só são alterados pelo suporte SYNCRO Drone.")
        salvarUsuarios(s.empresa, lista.filter { it.id != id })
    }

    /** Assinatura: a senha de login daquela pessoa. */
    fun confereAssinatura(s: Sessao, usuarioId: String, senha: String): Boolean {
        val u = usuarios(s.empresa).firstOrNull { it.id == usuarioId && it.ativo } ?: return false
        return confere(u, senha)
    }

    private fun validaUsuario(lista: List<Usuario>, id: String?, nome: String, login: String) {
        if (nome.trim().split(Regex("\\s+")).size < 2) throw ErroServidor("Digite o nome completo (nome e sobrenome).")
        if (login.length < 3) throw ErroServidor("O usuário precisa ter pelo menos 3 letras (sem espaço).")
        if (lista.any { it.id != id && it.login == login }) throw ErroServidor("Esse usuário já existe na empresa.")
        if (lista.any { it.id != id && it.nome.equals(nome.trim(), ignoreCase = true) })
            throw ErroServidor("Já existe alguém com esse nome completo.")
    }

    private fun validaSenha(senha: String) {
        if (senha.length < 6) throw ErroServidor("A senha precisa ter pelo menos 6 caracteres.")
    }

    private fun exigeAdm(s: Sessao) {
        if (!s.adm) throw ErroServidor("Só o administrador da empresa pode fazer isso.")
    }

    private fun salvarUsuarios(empresa: String, lista: List<Usuario>) {
        val arr = JSONArray()
        lista.forEach {
            arr.put(
                JSONObject().put("id", it.id).put("login", it.login).put("nome", it.nome)
                    .put("papel", it.papel.name).put("ativo", it.ativo)
                    .put("sal", it.sal).put("hash", it.hash),
            )
        }
        prefs.edit().putString(K_USUARIOS + empresa, arr.toString()).apply()
    }

    // ---------- Ordens de serviço ----------

    fun ordens(s: Sessao): List<OrdemServico> {
        val arr = JSONArray(prefs.getString(K_ORDENS + s.empresa, "[]"))
        return (0 until arr.length()).map { osDe(arr.getJSONObject(it)) }.sortedByDescending { it.numero }
    }

    /** Salva a OS com o próximo número da empresa e devolve esse número. */
    fun salvarOrdem(s: Sessao, os: OrdemServico): Int {
        val numero = prefs.getInt(K_ULTIMO + s.empresa, 0) + 1
        val nova = os.copy(numero = numero, registradaPorNome = s.nome)
        gravarOrdens(s, ordens(s) + nova)
        prefs.edit().putInt(K_ULTIMO + s.empresa, numero).apply()
        return numero
    }

    /**
     * Edição já assinada pelo mecânico. ADM: vale na hora.
     * Técnico: fica pendente até o administrador confirmar. Devolve true se ficou pendente.
     */
    fun editarOrdem(s: Sessao, numero: Int, editada: OrdemServico): Boolean {
        val agora = System.currentTimeMillis()
        val lista = ordens(s)
        val atual = lista.firstOrNull { it.numero == numero } ?: throw ErroServidor("OS não encontrada.")
        val nova = if (s.adm) {
            editada.copy(
                numero = numero, registradaPorNome = atual.registradaPorNome, fotos = atual.fotos,
                editadaPorNome = s.nome, editadaEm = agora, confirmadaPorNome = "",
                proposta = null, propostaPorNome = "", propostaEm = 0,
            )
        } else {
            atual.copy(
                proposta = editada.copy(numero = numero, registradaPorNome = atual.registradaPorNome, fotos = atual.fotos),
                propostaPorNome = s.nome,
                propostaEm = agora,
            )
        }
        gravarOrdens(s, lista.map { if (it.numero == numero) nova else it })
        return !s.adm
    }

    /** ADM aprova a edição pendente do técnico. */
    fun confirmarEdicao(s: Sessao, numero: Int) {
        exigeAdm(s)
        val lista = ordens(s)
        val atual = lista.firstOrNull { it.numero == numero } ?: return
        val p = atual.proposta ?: return
        val aplicada = p.copy(
            editadaPorNome = atual.propostaPorNome, editadaEm = atual.propostaEm,
            confirmadaPorNome = s.nome, proposta = null, propostaPorNome = "", propostaEm = 0,
        )
        gravarOrdens(s, lista.map { if (it.numero == numero) aplicada else it })
    }

    /** ADM descarta a edição pendente: a OS continua como estava. */
    fun recusarEdicao(s: Sessao, numero: Int) {
        exigeAdm(s)
        val lista = ordens(s)
        gravarOrdens(
            s,
            lista.map { if (it.numero == numero) it.copy(proposta = null, propostaPorNome = "", propostaEm = 0) else it },
        )
    }

    fun excluirOrdem(s: Sessao, numero: Int) {
        exigeAdm(s)
        ordens(s).firstOrNull { it.numero == numero }?.let { Fotos.apagar(contexto, it.fotos) }
        gravarOrdens(s, ordens(s).filter { it.numero != numero })
    }

    private fun gravarOrdens(s: Sessao, lista: List<OrdemServico>) {
        val arr = JSONArray()
        lista.sortedBy { it.numero }.forEach { arr.put(jsonDe(it)) }
        prefs.edit().putString(K_ORDENS + s.empresa, arr.toString()).apply()
    }

    private fun jsonDe(os: OrdemServico): JSONObject {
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
            .put("editadaPorNome", os.editadaPorNome)
            .put("editadaEm", os.editadaEm)
            .put("confirmadaPorNome", os.confirmadaPorNome)
            .put("proposta", os.proposta?.let { jsonDe(it) } ?: JSONObject.NULL)
            .put("propostaPorNome", os.propostaPorNome)
            .put("propostaEm", os.propostaEm)
    }

    private fun osDe(o: JSONObject): OrdemServico {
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
            editadaPorNome = o.optString("editadaPorNome"),
            editadaEm = o.optLong("editadaEm"),
            confirmadaPorNome = o.optString("confirmadaPorNome"),
            proposta = o.optJSONObject("proposta")?.let { osDe(it) },
            propostaPorNome = o.optString("propostaPorNome"),
            propostaEm = o.optLong("propostaEm"),
        )
    }

    // ---------- Empresas (só o suporte SYNCRO Drone cria) ----------

    private fun empresa(codigo: String): Empresa? {
        val o = JSONObject(prefs.getString(K_EMPRESAS, "{}")).optJSONObject(codigo) ?: return null
        return Empresa(codigo, o.getString("nome"), o.getBoolean("ativa"))
    }

    /** Contas de demonstração do modo de teste (no lugar do painel do suporte). */
    private fun semear() {
        val empresas = JSONObject()
        fun empresa(nome: String, vararg pessoas: Triple<String, String, Papel>, senhas: List<String>) {
            val cod = normalizar(nome)
            empresas.put(cod, JSONObject().put("nome", nome).put("ativa", true))
            salvarUsuarios(
                cod,
                pessoas.mapIndexed { i, (login, nomeCompleto, papel) ->
                    val (sal, hash) = gerarHash(senhas[i])
                    Usuario(UUID.randomUUID().toString(), cod, login, nomeCompleto, papel, true, sal, hash)
                },
            )
        }
        empresa(
            "Oficina Demo",
            Triple("admin", "Administrador Demo", Papel.ADM),
            Triple("carlos", "Carlos Souza", Papel.TECNICO),
            senhas = listOf("admin123", "carlos123"),
        )
        empresa(
            "Outra Oficina",
            Triple("admin", "Administrador Outra", Papel.ADM),
            senhas = listOf("outra123"),
        )
        prefs.edit().putString(K_EMPRESAS, empresas.toString()).putBoolean("semeado", true).apply()
        semearOrdens(empresas.getJSONObject("oficinademo").getString("nome"))
    }

    /** Algumas OS de exemplo em meses diferentes, para ver a lista por mês. */
    private fun semearOrdens(nomeEmpresa: String) {
        val carlos = usuarios("oficinademo").first { it.login == "carlos" }
        val s = Sessao("oficinademo", nomeEmpresa, carlos.id, carlos.login, carlos.nome, Papel.TECNICO)
        fun dia(mesesAtras: Int, dia: Int): Long {
            val hoje = java.util.Calendar.getInstance()
            return java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
                clear()
                set(hoje.get(java.util.Calendar.YEAR), hoje.get(java.util.Calendar.MONTH), 1)
                add(java.util.Calendar.MONTH, -mesesAtras)
                set(java.util.Calendar.DAY_OF_MONTH, dia)
            }.timeInMillis
        }
        fun os(n: Int, data: Long, aeronave: String, cliente: String, tipo: TipoManutencao, problema: String, vararg pecas: Peca) =
            OrdemServico(n, data, aeronave, cliente, tipo, problema, pecas.toList(), carlos.id, carlos.nome, carlos.nome, data + 15 * 3_600_000L)
        val fotosExemplo = (1..3).mapNotNull { fotoExemplo(it) }
        gravarOrdens(
            s,
            listOf(
                os(1, dia(2, 8), "DJI Agras T30 SN 0TX88", "Sítio Santa Luzia", TipoManutencao.Preventiva, "",
                    Peca("Filtro da bomba", 2)),
                os(2, dia(1, 14), "XAG P100 SN 7781", "Agropecuária Rio Verde", TipoManutencao.Corretiva,
                    "Não liga após queda", Peca("Placa ESC", 1), Peca("Braço dianteiro", 1))
                    .copy(fotos = fotosExemplo),
                os(3, dia(1, 27), "DJI Agras T40 SN 1581F45", "Fazenda Boa Vista", TipoManutencao.Preventiva, "",
                    Peca("Hélice 54 pol", 4)),
                os(4, dia(0, 3), "DJI Mavic 3M", "Cooperativa Vale", TipoManutencao.Corretiva,
                    "Gimbal travado", Peca("Gimbal", 1)),
            ),
        )
        prefs.edit().putInt(K_ULTIMO + "oficinademo", 4).apply()
    }

    /** Imagem simples desenhada pelo app, só para as OS de exemplo terem fotos. */
    private fun fotoExemplo(n: Int): String? = runCatching {
        val bmp = android.graphics.Bitmap.createBitmap(800, 600, android.graphics.Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        val cores = intArrayOf(0xFF1877F2.toInt(), 0xFF2E7D32.toInt(), 0xFF6A1B9A.toInt())
        c.drawColor(cores[(n - 1) % cores.size])
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE; textSize = 64f
            textAlign = android.graphics.Paint.Align.CENTER
        }
        c.drawText("Foto de exemplo $n", 400f, 320f, p)
        val nome = "exemplo$n.jpg"
        Fotos.arquivo(contexto, nome).outputStream().use {
            bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 75, it)
        }
        nome
    }.getOrNull()

    // ---------- Senhas (guardadas só como hash) ----------

    private fun confere(u: Usuario, senha: String): Boolean =
        b64(derivar(senha, Base64.decode(u.sal, Base64.NO_WRAP))) == u.hash

    private fun gerarHash(senha: String): Pair<String, String> {
        val sal = ByteArray(16).also { SecureRandom().nextBytes(it) }
        return b64(sal) to b64(derivar(senha, sal))
    }

    private fun derivar(senha: String, sal: ByteArray): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(senha.toCharArray(), sal, 20_000, 256))
            .encoded

    private fun b64(b: ByteArray) = Base64.encodeToString(b, Base64.NO_WRAP)

    private companion object {
        const val K_EMPRESAS = "empresas"
        const val K_USUARIOS = "usuarios:"
        const val K_ORDENS = "ordens:"
        const val K_ULTIMO = "ultimo_numero:"
        const val S_EMPRESA = "sessao_empresa"
        const val S_USUARIO = "sessao_usuario"
    }
}
