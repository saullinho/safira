package br.com.safira.ui

import android.animation.ValueAnimator
import android.content.Context
import android.provider.Settings
import android.view.View
import android.view.animation.DecelerateInterpolator

/** Animacoes com a duracao pedida, mesmo se o tablet estiver com as animacoes aceleradas. */
object Animar {
    fun tempo(ctx: Context, ms: Long): Long {
        val k = Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        return if (k <= 0f) 0 else (ms / k).toLong()
    }

    fun mover(v: View, ms: Long = 420) = v.animate().setInterpolator(DecelerateInterpolator(1.8f)).setDuration(tempo(v.context, ms))
        .setStartDelay(0).withEndAction(null)

    fun valor(ctx: Context, de: Float, ate: Float, ms: Long, cada: (Float) -> Unit) = ValueAnimator.ofFloat(de, ate).apply {
        duration = tempo(ctx, ms); interpolator = DecelerateInterpolator()
        addUpdateListener { cada(it.animatedValue as Float) }
        start()
    }
}
