package com.syncrodrone.app

import android.app.Activity
import android.content.Context
import com.google.android.play.core.review.ReviewManagerFactory

/**
 * Pedido de avaliação na Play Store (janela oficial do Google, sem sair do app).
 *
 * Regras (as do Google também valem: ele decide se mostra a janela e limita as vezes):
 * - só para o administrador, na tela inicial (nunca no meio de um registro ou assinatura);
 * - depois de um bom uso: 5 OS entregues, ou 7 dias de uso com pelo menos 1 OS entregue;
 * - no máximo uma vez a cada 120 dias da nossa parte;
 * - sem perguntar antes "está gostando?" (o Google proíbe filtrar quem avalia).
 * Só funciona com o app instalado pela Play Store; no APK de teste não aparece nada.
 */
object Avaliacao {
    const val OS_ENTREGUES = 5
    const val DIAS_DE_USO = 7
    const val INTERVALO_DIAS = 120
    private const val DIA = 86_400_000L

    /** Decide se é um bom momento para pedir (regra pura, testada). */
    fun devePedir(agora: Long, primeiroUso: Long, ultimoPedido: Long, entregues: Int): Boolean {
        if (ultimoPedido > 0 && agora - ultimoPedido < INTERVALO_DIAS * DIA) return false
        if (entregues >= OS_ENTREGUES) return true
        return entregues >= 1 && primeiroUso > 0 && agora - primeiroUso >= DIAS_DE_USO * DIA
    }

    /** Chamado na tela inicial do ADM: registra o primeiro uso e, na hora certa, pede a avaliação. */
    fun talvezPedir(activity: Activity, entregues: Int) {
        val prefs = activity.getSharedPreferences("avaliacao", Context.MODE_PRIVATE)
        val agora = System.currentTimeMillis()
        if (prefs.getLong("primeiro_uso", 0) == 0L) prefs.edit().putLong("primeiro_uso", agora).apply()
        if (!devePedir(agora, prefs.getLong("primeiro_uso", agora), prefs.getLong("ultimo_pedido", 0), entregues)) return
        prefs.edit().putLong("ultimo_pedido", agora).apply()
        val gerente = ReviewManagerFactory.create(activity)
        gerente.requestReviewFlow().addOnCompleteListener { pedido ->
            if (pedido.isSuccessful) gerente.launchReviewFlow(activity, pedido.result)
        }
    }
}
