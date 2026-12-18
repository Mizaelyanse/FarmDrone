package com.syncrodrone.app

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import java.io.File
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Locale

/** PDF do orçamento para o cliente aprovar: peças, mão de obra estimada, desconto e total. */
object PdfOrcamento {
    private const val L = 595
    private const val A = 842
    private const val M = 40f
    private val AZUL = Color.rgb(24, 119, 242)
    const val VALIDADE_DIAS = 7

    fun nomeArquivo(os: OrdemServico) = "Orcamento-OS-%04d.pdf".format(os.numero)

    fun gerarArquivo(ctx: Context, os: OrdemServico, empresa: String, codigo: String, itens: List<ItemValor>, valorHora: Double): File {
        val f = File(File(ctx.cacheDir, "pdf").apply { mkdirs() }, nomeArquivo(os))
        f.outputStream().use { escrever(ctx, os, empresa, codigo, itens, valorHora, it) }
        return f
    }

    fun escrever(
        ctx: Context, os: OrdemServico, empresa: String, codigo: String,
        itens: List<ItemValor>, valorHora: Double, saida: OutputStream,
    ) {
        val orc = os.orcamento ?: Orcamento()
        val doc = PdfDocument()
        val pg = doc.startPage(PdfDocument.PageInfo.Builder(L, A, 1).create())
        val c = pg.canvas
        val dh = SimpleDateFormat("dd/MM/yyyy", Locale("pt", "BR"))

        // Cabeçalho com a logo da empresa
        val logo = Fotos.logo(ctx, codigo) ?: BitmapFactory.decodeResource(ctx.resources, R.drawable.logo)
        val largura = minOf(44f * logo.width / logo.height.coerceAtLeast(1), 120f)
        val altura = largura * logo.height / logo.width.coerceAtLeast(1)
        c.drawBitmap(logo, null, RectF(M, 52f - altura / 2, M + largura, 52f + altura / 2), Paint(Paint.FILTER_BITMAP_FLAG))
        c.drawText(empresa, M + largura + 12f, 50f, t(16f, true, AZUL))
        c.drawText("Orçamento de manutenção", M + largura + 12f, 68f, t(10f))
        c.drawText("OS nº %04d".format(os.numero), L - M, 50f, t(16f, true).apply { textAlign = Paint.Align.RIGHT })
        c.drawText("Emitido em ${dh.format(System.currentTimeMillis())}", L - M, 68f, t(9f, cor = Color.GRAY).apply { textAlign = Paint.Align.RIGHT })
        c.drawRect(M, 84f, L - M, 86f, Paint().apply { color = AZUL })
        var y = 110f

        fun linha(rotulo: String, valor: String) {
            c.drawText(rotulo.uppercase(), M, y, t(8f, true, AZUL)); y += 14f
            val lay = StaticLayout.Builder.obtain(valor, 0, valor.length, t(11f), (L - 2 * M).toInt())
                .setAlignment(Layout.Alignment.ALIGN_NORMAL).build()
            c.save(); c.translate(M, y - 10f); lay.draw(c); c.restore()
            y += lay.height + 8f
        }
        linha("Cliente", os.cliente + " · " + os.telefone)
        linha("Aeronave", "${os.aeronave} · Nº de série ${os.serie}")
        linha("Problema apresentado", (if (os.categoria.isNotBlank()) "${os.categoria}: " else "") + os.problema.ifBlank { os.tipo.rotulo })

        // Tabela de valores
        y += 6f
        val cinza = Paint().apply { color = Color.rgb(220, 226, 235) }
        val dir = { tam: Float, neg: Boolean -> t(tam, neg).apply { textAlign = Paint.Align.RIGHT } }
        c.drawText("Descrição", M, y, t(9f, true)); c.drawText("Qtd.", 380f, y, dir(9f, true))
        c.drawText("Unitário", 465f, y, dir(9f, true)); c.drawText("Total", L - M, y, dir(9f, true))
        y += 6f; c.drawRect(M, y, L - M, y + 1f, cinza); y += 16f
        itens.forEach { i ->
            c.drawText(i.nome, M, y, t(11f)); c.drawText("${i.quantidade}", 380f, y, dir(11f, false))
            c.drawText(reais(i.preco), 465f, y, dir(11f, false)); c.drawText(reais(i.total), L - M, y, dir(11f, false))
            y += 6f; c.drawRect(M, y, L - M, y + 1f, cinza); y += 16f
        }
        val mao = valorHora * orc.minutosEstimados / 60.0
        c.drawText("Mão de obra estimada (${formatarHoras(orc.minutosEstimados)})", M, y, t(11f))
        c.drawText(reais(valorHora) + "/h", 465f, y, dir(11f, false)); c.drawText(reais(mao), L - M, y, dir(11f, false))
        y += 6f; c.drawRect(M, y, L - M, y + 1f, cinza); y += 20f
        val pecas = itens.sumOf { it.total }
        if (orc.desconto > 0) {
            c.drawText("Desconto", 465f, y, dir(11f, false)); c.drawText("− " + reais(orc.desconto), L - M, y, dir(11f, false)); y += 18f
        }
        c.drawText("TOTAL", 465f, y, dir(13f, true)); c.drawText(reais((pecas + mao - orc.desconto).coerceAtLeast(0.0)), L - M, y, dir(13f, true))
        y += 30f

        val aviso = "Orçamento válido por $VALIDADE_DIAS dias. O serviço começa após a aprovação do cliente. " +
            "Valores de mão de obra são estimados e podem variar conforme o diagnóstico; peças adicionais só com nova autorização."
        val lay = StaticLayout.Builder.obtain(aviso, 0, aviso.length, t(9f, cor = Color.DKGRAY), (L - 2 * M).toInt()).build()
        c.save(); c.translate(M, y); lay.draw(c); c.restore()
        y += lay.height + 50f

        // Campo de aceite
        c.drawRect(M, y, M + 220f, y + 1f, Paint().apply { color = Color.GRAY })
        c.drawRect(L - M - 160f, y, L - M, y + 1f, Paint().apply { color = Color.GRAY })
        y += 14f
        c.drawText("De acordo: ${os.cliente}", M, y, t(9f, cor = Color.DKGRAY))
        c.drawText("Data", L - M - 160f, y, t(9f, cor = Color.DKGRAY))

        c.drawText("Documento gerado pelo app SYNCRONAG", M, A - 24f, t(8f, cor = Color.GRAY))
        doc.finishPage(pg)
        doc.writeTo(saida)
        doc.close()
    }

    private fun t(tam: Float, negrito: Boolean = false, cor: Int = Color.rgb(25, 28, 32)) =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = tam; color = cor; typeface = if (negrito) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }

    @Suppress("unused") private fun naoUsado(c: Canvas) = c
}
