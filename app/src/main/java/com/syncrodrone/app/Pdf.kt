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

/** Gera o PDF de uma OS: cabeçalho, todos os dados, assinatura e as fotos pequenas no fim. */
object Pdf {
    private const val L = 595 // A4 em pontos
    private const val A = 842
    private const val M = 40f // margem
    private val AZUL = Color.rgb(24, 119, 242)

    fun nomeArquivo(os: OrdemServico) = "OS-%04d.pdf".format(os.numero)

    /** Gera em um arquivo temporário (para compartilhar). */
    fun gerarArquivo(ctx: Context, os: OrdemServico, empresa: String, codigoEmpresa: String): File {
        val f = File(File(ctx.cacheDir, "pdf").apply { mkdirs() }, nomeArquivo(os))
        f.outputStream().use { escrever(ctx, os, empresa, it, codigoEmpresa) }
        return f
    }

    fun escrever(ctx: Context, os: OrdemServico, empresa: String, saida: OutputStream, codigoEmpresa: String = "") {
        val logoEmpresa = if (codigoEmpresa.isNotEmpty()) Fotos.logo(ctx, codigoEmpresa) else null
        val doc = PdfDocument()
        var pagina = 0
        lateinit var pg: PdfDocument.Page
        lateinit var c: Canvas
        var y = 0f

        fun novaPagina() {
            if (pagina > 0) doc.finishPage(pg)
            pagina++
            pg = doc.startPage(PdfDocument.PageInfo.Builder(L, A, pagina).create())
            c = pg.canvas
            // Cabeçalho: logo e nome da empresa (sem logo cadastrada, usa a da SYNCRONAG)
            val logo = logoEmpresa ?: BitmapFactory.decodeResource(ctx.resources, R.drawable.logo)
            val lw = 44f * logo.width / logo.height.coerceAtLeast(1)
            val largura = minOf(lw, 120f)
            val altura = largura * logo.height / logo.width.coerceAtLeast(1)
            c.drawBitmap(logo, null, RectF(M, 52f - altura / 2, M + largura, 52f + altura / 2), Paint(Paint.FILTER_BITMAP_FLAG))
            c.drawText(empresa, M + largura + 12f, 50f, texto(16f, true, AZUL))
            c.drawText("Ordem de serviço", M + largura + 12f, 68f, texto(10f))
            val dir = texto(16f, true).apply { textAlign = Paint.Align.RIGHT }
            c.drawText("OS nº %04d".format(os.numero), L - M, 50f, dir)
            c.drawText("Página $pagina", L - M, 68f, texto(9f, cor = Color.GRAY).apply { textAlign = Paint.Align.RIGHT })
            c.drawRect(M, 84f, L - M, 86f, Paint().apply { color = AZUL })
            y = 108f
        }

        fun cabe(altura: Float) { if (y + altura > A - 50f) novaPagina() }

        fun bloco(rotulo: String, valor: String) {
            val lay = layout(valor.ifBlank { "—" }, texto(11f), (L - 2 * M).toInt())
            cabe(16f + lay.height + 10f)
            c.drawText(rotulo.uppercase(), M, y, texto(8f, true, AZUL))
            y += 6f
            c.save(); c.translate(M, y); lay.draw(c); c.restore()
            y += lay.height + 12f
        }

        novaPagina()
        val dataHora = SimpleDateFormat("dd/MM/yyyy 'às' HH:mm", Locale("pt", "BR"))
        bloco("Status", os.status.rotulo + if (os.unidadeNome.isNotBlank()) " · Unidade ${os.unidadeNome}" else "")
        bloco("Data de entrada", formatarData(os.data))
        bloco("Cliente", os.cliente + if (os.telefone.isNotBlank()) " · ${os.telefone}" else "")
        bloco("Aeronave", os.aeronave + if (os.serie.isNotBlank()) " · Nº de série ${os.serie}" else "")
        bloco("Tipo de manutenção", os.tipo.rotulo + if (os.tipo == TipoManutencao.Corretiva && os.categoria.isNotBlank()) " · ${os.categoria}" else "")
        if (os.tipo == TipoManutencao.Corretiva) bloco("Problema / quadro apresentado", os.problema)

        // Peças em tabela
        cabe(40f)
        c.drawText("PEÇAS TROCADAS NA ENTRADA", M, y, texto(8f, true, AZUL))
        y += 14f
        if (os.pecas.isEmpty()) {
            c.drawText("Nenhuma", M, y + 4f, texto(11f)); y += 22f
        } else {
            val linha = Paint().apply { color = Color.rgb(220, 226, 235) }
            c.drawText("Qtd.", M, y + 4f, texto(9f, true)); c.drawText("Peça", M + 50f, y + 4f, texto(9f, true))
            y += 10f; c.drawRect(M, y, L - M, y + 1f, linha); y += 4f
            os.pecas.forEach { p ->
                val lay = layout(p.nome, texto(11f), (L - 2 * M - 50f).toInt())
                cabe(lay.height + 8f)
                c.drawText("${p.quantidade}", M, y + 12f, texto(11f, true))
                c.save(); c.translate(M + 50f, y); lay.draw(c); c.restore()
                y += lay.height + 4f; c.drawRect(M, y, L - M, y + 1f, linha); y += 4f
            }
            y += 10f
        }

        // Quem registrou a entrada
        var assin = "Entrada assinada eletronicamente por ${os.tecnicoNome} em ${dataHora.format(os.assinadaEm)}, " +
            "com a senha pessoal do mecânico."
        if (os.registradaPorNome.isNotBlank() && os.registradaPorNome != os.tecnicoNome)
            assin += " Registrada no celular de ${os.registradaPorNome}."
        if (os.editadaPorNome.isNotBlank()) {
            assin += " Última edição: ${os.editadaPorNome} em ${dataHora.format(os.editadaEm)}"
            assin += if (os.confirmadaPorNome.isNotBlank()) ", confirmada por ${os.confirmadaPorNome}." else "."
        }
        bloco("Responsável técnico", assin)

        if (os.versoes.isNotEmpty()) {
            bloco(
                "Auditoria",
                "Entrada editada ${os.versoes.size} vez(es); as versões anteriores ficam guardadas no sistema e não podem ser apagadas.",
            )
        }

        // Finalização
        os.finalizacao?.let { f ->
            bloco("Serviço executado", f.servicoExecutado)
            bloco("Mão de obra", formatarHoras(f.minutosMaoDeObra))
            bloco("Teste de voo", (if (f.testeVoo) "Sim" else "Não") + if (f.testeVooObs.isNotBlank()) " — ${f.testeVooObs}" else "")
            if (f.checklist.isNotEmpty()) {
                bloco("Checklist da preventiva", f.checklist.joinToString("   ") { (if (it.ok) "[OK] " else "[  ] ") + it.nome })
            }
            if (f.pecasExtras.isNotEmpty()) {
                bloco("Peças adicionais", f.pecasExtras.joinToString("\n") { "${it.quantidade}× ${it.nome}" })
            }
            if (f.observacao.isNotBlank()) bloco("Observações", f.observacao)
            bloco(
                "Finalização",
                "Assinada eletronicamente por ${f.tecnicoNome} em ${dataHora.format(f.assinadaEm)}.",
            )
        }


        // Entrega com a assinatura do cliente
        os.entrega?.let { e ->
            bloco(
                "Entrega",
                "Retirado por ${e.retiradoPor}" + (if (e.cpf.isNotBlank()) " (CPF ${formatarCpf(e.cpf)})" else "") +
                    (if (e.terceiro) ", em nome do proprietário ${e.proprietarioNome} (CPF ${formatarCpf(e.cpfProprietario)})" else if (e.cpf.isNotBlank()) ", proprietário" else "") +
                    " em ${dataHora.format(e.em)}" +
                    (if (e.unidadeNome.isNotBlank()) ", na unidade ${e.unidadeNome}." else ".") +
                    (if (e.cpf.isNotBlank()) " Declarou estar retirando a aeronave após a conclusão do serviço." else ""),
            )
            val assinatura = BitmapFactory.decodeFile(Fotos.arquivo(ctx, e.assinatura).path)
            if (assinatura != null) {
                val w = 200f
                val h = w * assinatura.height / assinatura.width
                cabe(h + 30f)
                c.drawBitmap(assinatura, null, RectF(M, y, M + w, y + h), Paint(Paint.FILTER_BITMAP_FLAG))
                y += h + 4f
                c.drawRect(M, y, M + w, y + 1f, Paint().apply { color = Color.GRAY })
                y += 12f
                c.drawText("Assinatura de quem retirou: ${e.retiradoPor}", M, y, texto(9f, cor = Color.DKGRAY))
                y += 20f
            }
        }

        // Fotos pequenas no fim
        if (os.fotos.isNotEmpty()) {
            val porLinha = 4
            val gap = 10f
            val lado = (L - 2 * M - gap * (porLinha - 1)) / porLinha
            cabe(24f + lado)
            c.drawText("FOTOS", M, y, texto(8f, true, AZUL))
            y += 8f
            os.fotos.forEachIndexed { i, nome ->
                if (i % porLinha == 0 && i > 0) y += lado + gap
                if (i % porLinha == 0) cabe(lado)
                val x = M + (i % porLinha) * (lado + gap)
                val bmp = Fotos.miniatura(ctx, nome, 400) ?: return@forEachIndexed
                // recorta no centro para ficar quadrada
                val s = minOf(bmp.width, bmp.height)
                val src = android.graphics.Rect((bmp.width - s) / 2, (bmp.height - s) / 2, (bmp.width + s) / 2, (bmp.height + s) / 2)
                c.drawBitmap(bmp, src, RectF(x, y, x + lado, y + lado), Paint(Paint.FILTER_BITMAP_FLAG))
            }
            y += lado + gap
        }

        // Rodapé
        c.drawText(
            "Documento gerado pelo app SYNCRONAG em ${dataHora.format(System.currentTimeMillis())}",
            M, A - 24f, texto(8f, cor = Color.GRAY),
        )
        doc.finishPage(pg)
        doc.writeTo(saida)
        doc.close()
    }

    private fun texto(tam: Float, negrito: Boolean = false, cor: Int = Color.rgb(25, 28, 32)) =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = tam
            color = cor
            typeface = if (negrito) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }

    private fun layout(t: String, p: TextPaint, largura: Int): StaticLayout =
        StaticLayout.Builder.obtain(t, 0, t.length, p, largura)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(2f, 1f)
            .build()
}
