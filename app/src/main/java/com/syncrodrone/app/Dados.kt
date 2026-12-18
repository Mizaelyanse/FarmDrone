package com.syncrodrone.app

import android.content.Context
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Técnico da oficina. A senha dele é a assinatura das ordens de serviço. */
data class Tecnico(val id: String, val nome: String, val sal: String, val hash: String)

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
    val tecnicoId: String,
    val tecnicoNome: String,
    val assinadaEm: Long,
)

/**
 * Dados da oficina. Por enquanto ficam salvos no celular; quando ligarmos o
 * Firebase, só esta classe muda (as telas continuam iguais).
 */
class Repositorio(context: Context) {
    private val prefs = context.getSharedPreferences("oficina", Context.MODE_PRIVATE)

    // ---------- Técnicos ----------

    fun tecnicos(): List<Tecnico> {
        val arr = JSONArray(prefs.getString(TECNICOS, "[]"))
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Tecnico(o.getString("id"), o.getString("nome"), o.getString("sal"), o.getString("hash"))
        }.sortedBy { it.nome.lowercase() }
    }

    fun adicionarTecnico(nome: String, senha: String) {
        val sal = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val novo = Tecnico(UUID.randomUUID().toString(), nome, b64(sal), b64(derivar(senha, sal)))
        salvarTecnicos(tecnicos() + novo)
    }

    fun removerTecnico(id: String) = salvarTecnicos(tecnicos().filter { it.id != id })

    /** Confere a senha do técnico (a "assinatura"). */
    fun confereSenha(tecnico: Tecnico, senha: String): Boolean {
        val sal = Base64.decode(tecnico.sal, Base64.NO_WRAP)
        return b64(derivar(senha, sal)) == tecnico.hash
    }

    private fun salvarTecnicos(lista: List<Tecnico>) {
        val arr = JSONArray()
        lista.forEach {
            arr.put(JSONObject().put("id", it.id).put("nome", it.nome).put("sal", it.sal).put("hash", it.hash))
        }
        prefs.edit().putString(TECNICOS, arr.toString()).apply()
    }

    // ---------- Ordens de serviço ----------

    fun ordens(): List<OrdemServico> {
        val arr = JSONArray(prefs.getString(ORDENS, "[]"))
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val p = o.getJSONArray("pecas")
            OrdemServico(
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
                assinadaEm = o.getLong("assinadaEm"),
            )
        }
    }

    /** Salva a OS com o próximo número e devolve esse número. */
    fun salvarOrdem(os: OrdemServico): Int {
        val numero = prefs.getInt(ULTIMO_NUMERO, 0) + 1
        val pecas = JSONArray()
        os.pecas.forEach { pecas.put(JSONObject().put("nome", it.nome).put("quantidade", it.quantidade)) }
        val o = JSONObject()
            .put("numero", numero)
            .put("data", os.data)
            .put("aeronave", os.aeronave)
            .put("cliente", os.cliente)
            .put("tipo", os.tipo.name)
            .put("problema", os.problema)
            .put("pecas", pecas)
            .put("tecnicoId", os.tecnicoId)
            .put("tecnicoNome", os.tecnicoNome)
            .put("assinadaEm", os.assinadaEm)
        val arr = JSONArray(prefs.getString(ORDENS, "[]")).put(o)
        prefs.edit().putString(ORDENS, arr.toString()).putInt(ULTIMO_NUMERO, numero).apply()
        return numero
    }

    private fun derivar(senha: String, sal: ByteArray): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(senha.toCharArray(), sal, 20_000, 256))
            .encoded

    private fun b64(b: ByteArray) = Base64.encodeToString(b, Base64.NO_WRAP)

    private companion object {
        const val TECNICOS = "tecnicos"
        const val ORDENS = "ordens"
        const val ULTIMO_NUMERO = "ultimo_numero"
    }
}
