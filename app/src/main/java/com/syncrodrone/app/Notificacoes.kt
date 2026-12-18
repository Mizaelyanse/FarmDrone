package com.syncrodrone.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/** Notificações do celular do ADM, com o ícone da SYNCRO Drone. */
object Notificacoes {
    private const val CANAL = "avisos_os"
    const val EXTRA_OS = "abrir_os"

    fun criarCanal(ctx: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val canal = NotificationChannel(CANAL, "Avisos das ordens de serviço", NotificationManager.IMPORTANCE_DEFAULT)
            canal.description = "OS novas, mudanças de status, edições para confirmar e entregas"
            ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(canal)
        }
    }

    fun permitido(ctx: Context) =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun mostrar(ctx: Context, avisos: List<Aviso>, empresa: String) {
        if (avisos.isEmpty() || !permitido(ctx)) return
        criarCanal(ctx)
        val logo = BitmapFactory.decodeResource(ctx.resources, R.drawable.logo)
        val nm = NotificationManagerCompat.from(ctx)
        avisos.forEach { a ->
            // Toque na notificação abre o app direto nesta OS
            val abrir = Intent(ctx, MainActivity::class.java)
                .putExtra(EXTRA_OS, a.numero)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val pi = PendingIntent.getActivity(
                ctx, a.id.hashCode(), abrir, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val n = NotificationCompat.Builder(ctx, CANAL)
                .setSmallIcon(R.drawable.ic_logo_desenho) // desenho da logo SYNCRO (branco)
                .setLargeIcon(logo)
                .setColor(0xFF1877F2.toInt())
                .setContentTitle(a.titulo)
                .setContentText(a.texto)
                .setStyle(NotificationCompat.BigTextStyle().bigText(a.texto))
                .setSubText(empresa)
                .setWhen(a.em)
                .setShowWhen(true)
                .setContentIntent(pi)
                .setAutoCancel(true)
                .setGroup("os_$empresa")
                .build()
            runCatching { nm.notify(a.id.hashCode(), n) }
        }
    }
}
