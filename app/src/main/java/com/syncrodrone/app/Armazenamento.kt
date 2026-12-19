package com.syncrodrone.app

import android.content.Context

/**
 * Onde os dados ficam guardados. É a única parte que muda na troca para o
 * Firebase: as regras do [Servidor] continuam iguais.
 */
interface Armazenamento {
    fun texto(chave: String): String?
    fun inteiro(chave: String, padrao: Int): Int
    fun conjunto(chave: String): Set<String>
    /** Grava vários valores de uma vez (String, Int, Boolean ou Set<String>; null apaga). */
    fun gravar(vararg pares: Pair<String, Any?>)
    fun limpar()
}

/**
 * Dados guardados no próprio celular (modo de teste), criptografados com o [Cofre].
 * Textos e listas ficam ilegíveis fora do app; números simples (contadores) não são dados pessoais.
 * O que já estava gravado sem criptografia é convertido na primeira abertura.
 */
class ArmazenamentoCelular(context: Context) : Armazenamento {
    private val prefs = context.getSharedPreferences("servidor_teste", Context.MODE_PRIVATE)

    // Decifrar custa: guarda o que já foi lido (o mesmo para o app inteiro)
    private companion object {
        val memoria = HashMap<String, Any?>()
        var convertido = false
    }

    init {
        synchronized(memoria) {
            if (!convertido && prefs.getInt("cripto_v", 0) < 1) {
                val e = prefs.edit()
                prefs.all.forEach { (k, v) ->
                    when (v) {
                        is String -> if (!Cofre.cifrado(v)) e.putString(k, Cofre.cifrarTexto(v))
                        is Set<*> -> if (v.any { it is String && !Cofre.cifrado(it) })
                            e.putStringSet(k, v.map { Cofre.cifrarTexto(Cofre.decifrarTexto(it as String) ?: "") }.toSet())
                    }
                }
                e.commit()
                Fotos.criptografarAntigas(context)
                prefs.edit().putInt("cripto_v", 1).commit()
            }
            convertido = true
        }
    }

    override fun texto(chave: String): String? = synchronized(memoria) {
        if (memoria.containsKey(chave)) return memoria[chave] as String?
        prefs.getString(chave, null)?.let { Cofre.decifrarTexto(it) }.also { memoria[chave] = it }
    }

    override fun inteiro(chave: String, padrao: Int) = prefs.getInt(chave, padrao)

    @Suppress("UNCHECKED_CAST")
    override fun conjunto(chave: String): Set<String> = synchronized(memoria) {
        val k = "set:$chave"
        if (memoria.containsKey(k)) return memoria[k] as Set<String>
        (prefs.getStringSet(chave, emptySet()) ?: emptySet()).mapNotNull { Cofre.decifrarTexto(it) }.toSet().also { memoria[k] = it }
    }

    override fun limpar() = synchronized(memoria) {
        memoria.clear()
        prefs.edit().clear().putInt("cripto_v", 1).commit()
        Unit
    }

    override fun gravar(vararg pares: Pair<String, Any?>) = synchronized(memoria) {
        val e = prefs.edit()
        pares.forEach { (k, v) ->
            @Suppress("UNCHECKED_CAST")
            when (v) {
                null -> { e.remove(k); memoria.remove(k); memoria.remove("set:$k") }
                is String -> { e.putString(k, Cofre.cifrarTexto(v)); memoria[k] = v }
                is Int -> e.putInt(k, v)
                is Boolean -> e.putBoolean(k, v)
                is Set<*> -> { e.putStringSet(k, (v as Set<String>).map { Cofre.cifrarTexto(it) }.toSet()); memoria["set:$k"] = v.toSet() }
                else -> error("Tipo não suportado: ${v::class}")
            }
        }
        e.apply()
    }
}

/** Dados só na memória (testes automáticos). */
class ArmazenamentoMemoria : Armazenamento {
    private val mapa = HashMap<String, Any>()
    override fun texto(chave: String) = mapa[chave] as String?
    override fun inteiro(chave: String, padrao: Int) = mapa[chave] as Int? ?: padrao
    @Suppress("UNCHECKED_CAST")
    override fun conjunto(chave: String) = (mapa[chave] as Set<String>?) ?: emptySet()
    override fun limpar() = mapa.clear()
    override fun gravar(vararg pares: Pair<String, Any?>) = pares.forEach { (k, v) -> if (v == null) mapa.remove(k) else mapa[k] = v }
}

// Chaves do armazenamento (equivalem às "pastas" do banco na nuvem)
internal const val VERSAO_DADOS = 5
internal const val K_VERSAO = "versao_dados"
internal const val K_EMPRESAS = "empresas"
internal const val K_AUDITORIA = "auditoria_"
internal const val K_USUARIOS = "usuarios:"
internal const val K_UNIDADES = "unidades:"
internal const val K_ORDENS = "ordens:"
internal const val K_ULTIMO = "ultimo_numero:"
internal const val K_AVISOS = "avisos:"
internal const val K_ATRASOS = "atrasos_avisados:"
internal const val K_PLUGINS = "plugins:"
internal const val K_PEDIDOS = "pedidos_plugins"
internal const val K_ESTOQUE = "estoque:"
internal const val K_MOVIMENTOS = "movimentos:"
internal const val K_VALOR_HORA = "valor_hora:"
internal const val K_EXCLUSOES = "pedidos_exclusao"
internal const val K_REGRAS = "regras:"
internal const val S_EMPRESA = "sessao_empresa"
internal const val S_USUARIO = "sessao_usuario"
/** Código da empresa do suporte SYNCRONAG (recebe avisos de ADM travado). */
internal const val EMPRESA_SUPORTE = "syncronag"
