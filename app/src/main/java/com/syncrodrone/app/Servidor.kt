package com.syncrodrone.app

import android.content.Context
import org.json.JSONObject

/**
 * "Servidor" do app: todas as regras (quem pode o quê, o que é obrigatório,
 * alertas, estoque, financeiro). As telas só chamam estas funções.
 *
 * Os dados ficam no [Armazenamento]. Hoje é o celular (modo de teste); no
 * Firebase, troca-se o armazenamento e as regras continuam as mesmas. Cada
 * assunto fica no seu arquivo: ServidorEquipe, ServidorOrdens, ServidorAvisos,
 * ServidorPlugins, ServidorEstoque, ServidorFinanceiro (e JsonOrdens).
 *
 * Organização dos dados (igual à do banco na nuvem):
 *   empresas/{codigo}                 nome, ativa
 *   empresas/{codigo}/usuarios/{id}   login, nome, papel, unidade, senha (hash)
 *   empresas/{codigo}/ordens/{numero} dados da OS
 * Cada empresa só enxerga a própria pasta.
 */
class Servidor(
    internal val dados: Armazenamento,
    /** Modo de teste: cria os dados de exemplo (null = começa vazio, usado nos testes). */
    semearExemplos: (Servidor.() -> Unit)? = null,
) {
    init {
        // Quando a estrutura dos dados muda, os dados de exemplo são recriados
        if (dados.inteiro(K_VERSAO, 0) < VERSAO_DADOS) {
            dados.limpar()
            semearExemplos?.invoke(this)
            dados.gravar(K_VERSAO to VERSAO_DADOS)
        }
    }

    companion object {
        /** Servidor do app no celular (modo de teste), com os dados de exemplo. */
        fun doApp(context: Context): Servidor {
            val ctx = context.applicationContext
            return Servidor(ArmazenamentoCelular(ctx)) { semear(ctx) }
        }
    }
}

// ---------- Login e permissões ----------

fun Servidor.sessaoAtual(): Sessao? {
    val emp = dados.texto(S_EMPRESA) ?: return null
    val id = dados.texto(S_USUARIO) ?: return null
    val empresa = empresa(emp) ?: return null
    val u = usuarios(emp).firstOrNull { it.id == id } ?: return null
    if (!empresa.ativa || !u.ativo) return null
    return sessaoDe(empresa, u)
}

fun Servidor.entrar(empresaDigitada: String, loginDigitado: String, senha: String): Sessao {
    if (empresaDigitada.isBlank() || loginDigitado.isBlank() || senha.isEmpty())
        throw ErroServidor("Preencha empresa, usuário e senha.")
    val empresa = empresaPorNomeOuCodigo(empresaDigitada)
        ?: throw ErroServidor("Empresa não encontrada.")
    val u = usuarios(empresa.codigo).firstOrNull { it.login == normalizar(loginDigitado) && !it.excluido }
        ?: throw ErroServidor("Usuário ou senha incorretos.")
    verificarSenha(empresa.codigo, u.id, senha)?.let {
        auditar(empresa.codigo, u.nome, u.papel.rotulo, "Tentativa de entrar com senha errada ($it)")
        throw ErroServidor(it)
    }
    if (!empresa.ativa) throw ErroServidor("Acesso da empresa suspenso. Fale com o suporte SYNCRONAG.")
    if (!u.ativo) throw ErroServidor("Usuário bloqueado. Fale com o administrador da empresa.")
    dados.gravar(S_EMPRESA to empresa.codigo, S_USUARIO to u.id)
    return sessaoDe(empresa, u).also { auditar(it, "Entrou no app") }
}

fun Servidor.sair() {
    sessaoAtual()?.let { auditar(it, "Saiu do app") }
    dados.gravar(S_EMPRESA to null, S_USUARIO to null)
}

internal fun Servidor.sessaoDe(e: Empresa, u: Usuario) =
    Sessao(e.codigo, e.nome, u.id, u.login, u.nome, u.papel, u.unidadeId)

internal fun Servidor.exigeAdm(s: Sessao) {
    if (!s.adm) throw ErroServidor("Só o administrador da empresa pode fazer isso.")
}

internal fun Servidor.agora() = System.currentTimeMillis()

internal fun Servidor.empresa(codigo: String): Empresa? {
    val o = JSONObject((dados.texto(K_EMPRESAS) ?: "{}")).optJSONObject(codigo) ?: return null
    return Empresa(codigo, o.getString("nome"), o.getBoolean("ativa"))
}
