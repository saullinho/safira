package br.com.safira.voz

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** Sinos curtos feitos na hora, sem arquivos de som. */
object Sons {
    private const val TAXA = 22050
    private val h = Handler(Looper.getMainLooper())

    private fun sino(vararg notas: Pair<Double, Double>, dura: Double): ShortArray {
        val s = ShortArray((TAXA * dura).toInt())
        for (i in s.indices) {
            val t = i.toDouble() / TAXA
            var v = 0.0
            for ((inicio, hz) in notas) if (t >= inicio) {
                val u = t - inicio
                v += exp(-u * 6) * (sin(2 * PI * hz * u) + 0.35 * sin(4 * PI * hz * u) + 0.12 * sin(6 * PI * hz * u)) * (1 - exp(-u * 400))
            }
            s[i] = (v * 9000).coerceIn(-32000.0, 32000.0).toInt().toShort()
        }
        return s
    }

    private val escutando by lazy { sino(0.0 to 880.0, 0.09 to 1318.5, dura = 0.45) }
    private val alarme by lazy { sino(0.0 to 784.0, 0.18 to 987.8, 0.36 to 1174.7, 0.54 to 1568.0, dura = 1.5) }

    private fun tocar(s: ShortArray, uso: Int, fim: () -> Unit = {}): AudioTrack {
        val t = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(uso).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            .setAudioFormat(
                AudioFormat.Builder().setSampleRate(TAXA).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()
            )
            .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(s.size * 2).build()
        t.write(s, 0, s.size)
        t.play()
        h.postDelayed({ t.release(); fim() }, s.size * 1000L / TAXA + 60)
        return t
    }

    /** A caixa Bluetooth dorme quando nao ha som. Dois segundos de silencio a acordam antes da resposta. */
    fun abrirCaixa() { tocar(ShortArray(TAXA * 2), AudioAttributes.USAGE_ASSISTANT) }

    fun escutando(fim: () -> Unit) { tocar(escutando, AudioAttributes.USAGE_ASSISTANT, fim) }

    private var tocandoAlarme = false
    private val repetir = object : Runnable {
        override fun run() {
            if (!tocandoAlarme) return
            tocar(alarme, AudioAttributes.USAGE_ALARM)
            // Sao 3 segundos de pausa entre os toques: por cima deles o microfone nao ouve o "Safira, pare".
            h.postDelayed(this, 4500)
        }
    }

    fun alarme(ligar: Boolean) {
        h.removeCallbacks(repetir)
        tocandoAlarme = ligar
        if (ligar) h.post(repetir)
    }
}
