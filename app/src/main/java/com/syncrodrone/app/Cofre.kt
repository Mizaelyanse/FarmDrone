package com.syncrodrone.app

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Criptografia dos dados no celular (AES-256-GCM).
 * A chave fica no cofre do Android (Keystore): não sai do aparelho e não dá para
 * copiar junto com os arquivos — copiados para outro lugar, os dados ficam ilegíveis.
 */
object Cofre {
    private const val ALIAS = "syncronag_dados"
    private const val PREFIXO_TEXTO = "e1:"
    private val CABECALHO_ARQUIVO = "SYC1".toByteArray()
    private const val IV = 12

    private val chave: SecretKey by lazy {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as SecretKey?) ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build(),
            )
            generateKey()
        }
    }

    fun cifrar(dados: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, chave) }
        return c.iv + c.doFinal(dados)
    }

    fun decifrar(dados: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, chave, GCMParameterSpec(128, dados, 0, IV))
        return c.doFinal(dados, IV, dados.size - IV)
    }

    fun cifrarTexto(t: String): String = PREFIXO_TEXTO + java.util.Base64.getEncoder().encodeToString(cifrar(t.toByteArray()))

    /** Texto gravado antes da criptografia (sem o prefixo) volta como está. Null se não der para abrir. */
    fun decifrarTexto(t: String): String? =
        if (!t.startsWith(PREFIXO_TEXTO)) t
        else runCatching { String(decifrar(java.util.Base64.getDecoder().decode(t.substring(PREFIXO_TEXTO.length)))) }.getOrNull()

    fun cifrado(t: String) = t.startsWith(PREFIXO_TEXTO)

    // ---------- Arquivos (fotos e assinaturas) ----------

    fun cifrarArquivo(dados: ByteArray): ByteArray = CABECALHO_ARQUIVO + cifrar(dados)

    /** Arquivo antigo (sem cabeçalho) volta como está. */
    fun decifrarArquivo(dados: ByteArray): ByteArray? =
        if (dados.size < CABECALHO_ARQUIVO.size || !dados.copyOfRange(0, CABECALHO_ARQUIVO.size).contentEquals(CABECALHO_ARQUIVO)) dados
        else runCatching { decifrar(dados.copyOfRange(CABECALHO_ARQUIVO.size, dados.size)) }.getOrNull()
}
