package br.com.safira.musica

import android.media.AudioManager
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * O volume de 0 a 100. O Android so tem 15 degraus: vai para o mais perto do numero pedido e guarda o numero,
 * para o proximo "aumente" ou "abaixe" partir dele.
 */
object Volume {
    private const val MUSICA = AudioManager.STREAM_MUSIC
    private var pedido = -1

    /** Acima de zero nunca fica mudo. */
    fun degrau(v: Int, degraus: Int) = if (v <= 0) 0 else max(1, (v * degraus / 100f).roundToInt())

    fun ler(som: AudioManager): Int {
        val d = som.getStreamVolume(MUSICA)
        val todos = som.getStreamMaxVolume(MUSICA)
        // Se mexeram nos botoes do tablet ou da caixa, o numero pedido nao vale mais.
        return if (pedido >= 0 && degrau(pedido, todos) == d) pedido else (d * 100f / todos).roundToInt()
    }

    fun por(som: AudioManager, v: Int): Int {
        pedido = v.coerceIn(0, 100)
        som.setStreamVolume(MUSICA, degrau(pedido, som.getStreamMaxVolume(MUSICA)), 0)
        return pedido
    }
}
