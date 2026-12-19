package com.syncrodrone.app

import android.content.Intent
import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Foto carregada em segundo plano, no tamanho pedido. */
@Composable
fun FotoMiniatura(
    nome: String,
    tamanho: Dp,
    modifier: Modifier = Modifier,
    ladoPx: Int = 400,
    escala: ContentScale = ContentScale.Crop,
) {
    val ctx = LocalContext.current
    val bmp by produceState<Bitmap?>(null, nome) {
        value = withContext(Dispatchers.IO) { Fotos.miniatura(ctx, nome, ladoPx) }
    }
    Box(
        modifier
            .size(tamanho)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        bmp?.let {
            Image(it.asImageBitmap(), contentDescription = "Foto", contentScale = escala, modifier = Modifier.size(tamanho))
        }
    }
}

/** Fotos da OS em linha; toque para ver grande. Com [remover], mostra o X em cada uma. */
@Composable
fun LinhaFotos(fotos: List<String>, remover: ((String) -> Unit)? = null) {
    var grande by remember { mutableStateOf<String?>(null) }
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        fotos.forEachIndexed { i, nome ->
            Box {
                FotoMiniatura(nome, 92.dp, Modifier.clickable { grande = nome })
                if (remover != null) {
                    IconButton(
                        onClick = { remover(nome) },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(2.dp)
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(Color(0x99000000)),
                    ) { Icon(Icons.Filled.Close, "Remover foto ${i + 1}", tint = Color.White, modifier = Modifier.size(16.dp)) }
                }
            }
        }
    }
    grande?.let { nome ->
        Dialog(onDismissRequest = { grande = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Color.Black)
                    .padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                FotoMiniatura(nome, 380.dp, ladoPx = 1600, escala = ContentScale.Fit)
                TextButton(onClick = { grande = null }) { Text("Fechar", color = Color.White) }
            }
        }
    }
}

/** Baixar o PDF (escolhe onde salvar) ou compartilhar (WhatsApp, e-mail...). */
@Composable
fun BotoesPdf(os: OrdemServico, sessao: Sessao) {
    val pdf = rememberAcoesPdf(os, sessao)
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = pdf.baixar, modifier = Modifier.weight(1f)) { Text("Baixar PDF") }
        OutlinedButton(onClick = pdf.compartilhar, modifier = Modifier.weight(1f)) { Text("Compartilhar") }
    }
}

/**
 * Tela com dados de clientes: bloqueia print/gravação de tela e esconde o conteúdo
 * na lista de apps recentes enquanto estiver aberta.
 */
@Composable
fun ProtegerTela() {
    val act = LocalContext.current as? android.app.Activity ?: return
    androidx.compose.runtime.DisposableEffect(Unit) {
        act.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { act.window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE) }
    }
}

/** Baixar e compartilhar o PDF da OS (para usar em botões ou menus). */
class AcoesPdf(val baixar: () -> Unit, val compartilhar: () -> Unit)

@Composable
fun rememberAcoesPdf(os: OrdemServico, sessao: Sessao, registrar: (String) -> Unit = {}): AcoesPdf {
    val empresa = sessao.empresaNome
    val ctx = LocalContext.current
    val escopo = rememberCoroutineScope()
    val salvarComo = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) escopo.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    ctx.contentResolver.openOutputStream(uri)!!.use { Pdf.escrever(ctx, os, empresa, it, sessao.empresa) }
                }.isSuccess
            }
            Toast.makeText(ctx, if (ok) "PDF salvo." else "Não foi possível salvar o PDF.", Toast.LENGTH_SHORT).show()
        }
    }
    return AcoesPdf(
        baixar = { registrar("Baixou o PDF da OS"); salvarComo.launch(Pdf.nomeArquivo(os)) },
        compartilhar = {
            registrar("Compartilhou o PDF da OS")
            escopo.launch {
                val f = withContext(Dispatchers.IO) { Pdf.gerarArquivo(ctx, os, empresa, sessao.empresa) }
                val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.arquivos", f)
                val envio = Intent(Intent.ACTION_SEND)
                    .setType("application/pdf")
                    .putExtra(Intent.EXTRA_STREAM, uri)
                    .putExtra(Intent.EXTRA_SUBJECT, "OS nº %04d – %s".format(os.numero, os.cliente))
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                ctx.startActivity(Intent.createChooser(envio, "Compartilhar PDF"))
            }
        },
    )
}

/** Logo da empresa logada; sem logo cadastrada, a da SYNCRONAG. [versao] força recarregar após trocar. */
@Composable
fun LogoEmpresa(empresa: String, tamanho: Dp, modifier: Modifier = Modifier, versao: Int = 0) {
    val ctx = LocalContext.current
    val bmp by produceState<Bitmap?>(null, empresa, versao) {
        value = withContext(Dispatchers.IO) { Fotos.logo(ctx, empresa) }
    }
    val b = bmp
    if (b != null) {
        Image(b.asImageBitmap(), contentDescription = "Logo da empresa", contentScale = ContentScale.Fit, modifier = modifier.size(tamanho))
    } else {
        Image(
            androidx.compose.ui.res.painterResource(R.drawable.logo),
            contentDescription = "Logo SYNCRONAG",
            modifier = modifier.size(tamanho),
        )
    }
}

/** Assinatura do cliente no formato original (larga e baixa), fundo branco. */
@Composable
fun ImagemAssinatura(nome: String) {
    val ctx = LocalContext.current
    val bmp by produceState<Bitmap?>(null, nome) {
        value = withContext(Dispatchers.IO) { Fotos.miniatura(ctx, nome, 600) }
    }
    bmp?.let {
        Image(
            it.asImageBitmap(),
            contentDescription = "Assinatura do cliente",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxWidth(0.8f)
                .aspectRatio(it.width.toFloat() / it.height.coerceAtLeast(1))
                .background(Color.White, RoundedCornerShape(8.dp))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp)),
        )
    }
}

/** Botão que salva uma planilha (CSV) onde o ADM escolher (Downloads, Drive...). */
@Composable
fun BotaoExportar(
    rotulo: String,
    nomeArquivo: String,
    modifier: Modifier = Modifier,
    registrar: (String) -> Unit = {},
    gerar: () -> String,
) {
    val ctx = LocalContext.current
    val escopo = rememberCoroutineScope()
    val salvar = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) escopo.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { ctx.contentResolver.openOutputStream(uri)!!.use { it.write(gerar().toByteArray(Charsets.UTF_8)) } }.isSuccess
            }
            Toast.makeText(ctx, if (ok) "Planilha salva." else "Não foi possível salvar a planilha.", Toast.LENGTH_SHORT).show()
        }
    }
    OutlinedButton(onClick = { registrar("Exportou a planilha $nomeArquivo"); salvar.launch(nomeArquivo) }, modifier = modifier) { Text(rotulo) }
}
