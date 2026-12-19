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

/** Dados guardados no próprio celular (modo de teste). */
class ArmazenamentoCelular(context: Context) : Armazenamento {
    private val prefs = context.getSharedPreferences("servidor_teste", Context.MODE_PRIVATE)
    override fun texto(chave: String) = prefs.getString(chave, null)
    override fun inteiro(chave: String, padrao: Int) = prefs.getInt(chave, padrao)
    override fun conjunto(chave: String): Set<String> = prefs.getStringSet(chave, emptySet()) ?: emptySet()
    override fun limpar() = prefs.edit().clear().apply()
    override fun gravar(vararg pares: Pair<String, Any?>) {
        val e = prefs.edit()
        pares.forEach { (k, v) ->
            @Suppress("UNCHECKED_CAST")
            when (v) {
                null -> e.remove(k)
                is String -> e.putString(k, v)
                is Int -> e.putInt(k, v)
                is Boolean -> e.putBoolean(k, v)
                is Set<*> -> e.putStringSet(k, v as Set<String>)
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
