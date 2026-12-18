package com.syncrodrone.app

import android.content.Context
import android.util.Patterns
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest

/** Erro com mensagem pronta para mostrar ao usuário. */
class ErroLogin(mensagem: String) : Exception(mensagem)

/**
 * Login por e-mail e senha.
 * Com o Firebase configurado, as contas ficam na nuvem (Google).
 * Sem ele, roda em modo de teste: as contas ficam salvas só neste celular.
 */
interface Autenticacao {
    val modoTeste: Boolean
    fun usuarioAtual(): String?
    suspend fun entrar(email: String, senha: String)
    suspend fun criarConta(email: String, senha: String)
    fun sair()

    companion object {
        fun criar(context: Context): Autenticacao =
            if (FirebaseApp.getApps(context).isNotEmpty()) AuthFirebase()
            else AuthLocal(context)

        /** Confere e-mail e senha antes de enviar. */
        fun validar(email: String, senha: String) {
            if (!Patterns.EMAIL_ADDRESS.matcher(email).matches())
                throw ErroLogin("Digite um e-mail válido.")
            if (senha.length < 6)
                throw ErroLogin("A senha precisa ter pelo menos 6 caracteres.")
        }
    }
}

private class AuthFirebase : Autenticacao {
    private val auth = FirebaseAuth.getInstance()
    override val modoTeste = false

    override fun usuarioAtual(): String? = auth.currentUser?.email

    override suspend fun entrar(email: String, senha: String) = traduz {
        auth.signInWithEmailAndPassword(email, senha).await()
    }

    override suspend fun criarConta(email: String, senha: String) = traduz {
        auth.createUserWithEmailAndPassword(email, senha).await()
    }

    override fun sair() = auth.signOut()

    private suspend fun traduz(bloco: suspend () -> Any?) {
        try {
            bloco()
        } catch (e: FirebaseAuthWeakPasswordException) {
            throw ErroLogin("Senha fraca: use pelo menos 6 caracteres.")
        } catch (e: FirebaseAuthUserCollisionException) {
            throw ErroLogin("Já existe uma conta com esse e-mail.")
        } catch (e: FirebaseAuthInvalidUserException) {
            throw ErroLogin("E-mail ou senha incorretos.")
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            throw ErroLogin("E-mail ou senha incorretos.")
        } catch (e: FirebaseNetworkException) {
            throw ErroLogin("Sem conexão com a internet.")
        } catch (e: Exception) {
            throw ErroLogin("Não foi possível entrar. Tente de novo.")
        }
    }
}

private class AuthLocal(context: Context) : Autenticacao {
    private val prefs = context.getSharedPreferences("contas_teste", Context.MODE_PRIVATE)
    override val modoTeste = true

    override fun usuarioAtual(): String? = prefs.getString(SESSAO, null)

    override suspend fun entrar(email: String, senha: String) {
        val salvo = prefs.getString(CONTA + email, null)
        if (salvo == null || salvo != hash(email, senha))
            throw ErroLogin("E-mail ou senha incorretos.")
        prefs.edit().putString(SESSAO, email).apply()
    }

    override suspend fun criarConta(email: String, senha: String) {
        if (prefs.contains(CONTA + email))
            throw ErroLogin("Já existe uma conta com esse e-mail.")
        prefs.edit()
            .putString(CONTA + email, hash(email, senha))
            .putString(SESSAO, email)
            .apply()
    }

    override fun sair() = prefs.edit().remove(SESSAO).apply()

    private fun hash(email: String, senha: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest("$email:$senha".toByteArray())
            .joinToString("") { "%02x".format(it) }

    private companion object {
        const val SESSAO = "sessao"
        const val CONTA = "conta:"
    }
}
