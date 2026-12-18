package com.syncrodrone.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.util.UUID
import kotlin.math.max

/**
 * Fotos das OS. Toda foto é reduzida (lado maior 1600 px, JPEG 75%) antes de
 * ser guardada: fica com uns 200–400 KB em vez dos 3–5 MB da câmera.
 */
object Fotos {
    const val MAXIMO_POR_OS = 8
    private const val LADO_MAXIMO = 1600
    private const val QUALIDADE = 75

    fun pasta(ctx: Context) = File(ctx.filesDir, "fotos").apply { mkdirs() }

    fun arquivo(ctx: Context, nome: String) = File(pasta(ctx), nome)

    /** Arquivo temporário para a câmera gravar a foto original. */
    fun uriParaCamera(ctx: Context): Uri {
        val f = File(File(ctx.cacheDir, "camera").apply { mkdirs() }, "captura.jpg")
        return FileProvider.getUriForFile(ctx, "${ctx.packageName}.arquivos", f)
    }

    /** Lê a foto (câmera ou galeria), corrige a rotação, reduz e guarda. Devolve o nome do arquivo. */
    fun guardar(ctx: Context, uri: Uri): String? = runCatching {
        val r = ctx.contentResolver
        val limites = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        r.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, limites) }
        var amostra = 1
        while (max(limites.outWidth, limites.outHeight) / (amostra * 2) >= LADO_MAXIMO) amostra *= 2
        val bruto = r.openInputStream(uri)!!.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = amostra })
        }!!
        val graus = r.openInputStream(uri)!!.use {
            when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        }
        val escala = minOf(1f, LADO_MAXIMO.toFloat() / max(bruto.width, bruto.height))
        val m = Matrix().apply { postScale(escala, escala); postRotate(graus) }
        val final = Bitmap.createBitmap(bruto, 0, 0, bruto.width, bruto.height, m, true)
        val nome = UUID.randomUUID().toString() + ".jpg"
        arquivo(ctx, nome).outputStream().use { final.compress(Bitmap.CompressFormat.JPEG, QUALIDADE, it) }
        nome
    }.getOrNull()

    /** Versão pequena para mostrar na tela ou no PDF. */
    fun miniatura(ctx: Context, nome: String, lado: Int): Bitmap? {
        val f = arquivo(ctx, nome)
        if (!f.exists()) return null
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        var amostra = 1
        while (max(o.outWidth, o.outHeight) / (amostra * 2) >= lado) amostra *= 2
        return BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = amostra })
    }

    // ---------- Logo da empresa ----------

    /** Arquivo da logo da empresa (existe só se foi cadastrada). */
    fun arquivoLogo(ctx: Context, empresa: String) = File(pasta(ctx), "logo_$empresa.png")

    /** Guarda a logo reduzida (lado maior 512 px), mantendo o fundo transparente. */
    fun guardarLogo(ctx: Context, empresa: String, uri: Uri): Boolean = runCatching {
        val bruto = ctx.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it) }!!
        val escala = minOf(1f, 512f / max(bruto.width, bruto.height))
        val final = Bitmap.createScaledBitmap(
            bruto, (bruto.width * escala).toInt().coerceAtLeast(1), (bruto.height * escala).toInt().coerceAtLeast(1), true,
        )
        arquivoLogo(ctx, empresa).outputStream().use { final.compress(Bitmap.CompressFormat.PNG, 100, it) }
        true
    }.getOrDefault(false)

    /** Logo da empresa, ou null se ela não tem logo cadastrada. */
    fun logo(ctx: Context, empresa: String): Bitmap? =
        arquivoLogo(ctx, empresa).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) }

    fun apagar(ctx: Context, nomes: List<String>) = nomes.forEach { arquivo(ctx, it).delete() }
}
