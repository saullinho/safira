package br.com.safira.voz

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log

/**
 * Reconhecimento do Google, mais preciso para frases livres. Precisa de internet e do
 * microfone so para ele, por isso o Ouvido e desligado antes.
 */
class Ditado(private val ctx: Context) {
    private var r: SpeechRecognizer? = null

    val existe get() = SpeechRecognizer.isRecognitionAvailable(ctx)

    /** [fim] recebe o texto, ou null; o segundo valor diz se o reconhecedor nao funcionou. */
    fun ouvir(parcial: (String) -> Unit, nivel: (Float) -> Unit, fim: (String?, Boolean) -> Unit) {
        parar()
        val s = SpeechRecognizer.createSpeechRecognizer(ctx)
        r = s
        var acabou = false
        fun acabar(t: String?, defeito: Boolean = false) {
            if (acabou) return
            acabou = true
            parar()
            fim(t?.ifBlank { null }, defeito)
        }
        fun melhor(b: Bundle?) = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
        s.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(b: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(db: Float) = nivel(((db + 2) / 12).coerceIn(0.04f, 1f))
            override fun onBufferReceived(b: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onError(e: Int) {
                Log.i("Safira", "ditado: erro $e")
                acabar(null, e != SpeechRecognizer.ERROR_NO_MATCH && e != SpeechRecognizer.ERROR_SPEECH_TIMEOUT)
            }
            override fun onResults(b: Bundle?) = acabar(melhor(b))
            override fun onPartialResults(b: Bundle?) { melhor(b)?.takeIf { it.isNotBlank() && !acabou }?.let(parcial) }
            override fun onEvent(t: Int, b: Bundle?) {}
        })
        s.startListening(
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
                .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, ctx.packageName)
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        )
    }

    fun parar() {
        r?.let { it.setRecognitionListener(null); it.cancel(); it.destroy() }
        r = null
    }
}
