package br.com.safira.voz

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import br.com.safira.Ajustes
import br.com.safira.dados.Rede
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.util.Locale
import java.util.UUID
import java.util.concurrent.LinkedBlockingQueue
import kotlin.math.max

/**
 * A voz da Safira (sintetizador do Google que ja vem no tablet).
 * Com internet usa a versao de alta qualidade, que soa mais humana; sem internet, a que esta no tablet.
 *
 * O motor do Google so fabrica o som, frase por frase, e quem toca e a Safira. Mandar o motor parar no meio
 * de uma frase deixa ele preso num laco que gasta processador sem fim: por isso ele sempre termina a frase,
 * e para calar basta parar de tocar.
 */
object Fala {
    /** Quanto a voz de alta qualidade pode demorar para chegar, em milissegundos. */
    private const val ESPERA = 1500
    private const val VOZ = "pt-br-x-"
    private val h = Handler(Looper.getMainLooper())
    private lateinit var ctx: Context
    private lateinit var som: AudioManager
    private lateinit var tts: TextToSpeech
    private var mudou: (falando: Boolean) -> Unit = {}
    private var ligando = false
    private var pronta = false
    private var ligouEm = 0L
    private var usadaEm = 0L
    private var espera: Pair<String, () -> Unit>? = null
    private var vozes: List<Voice> = emptyList()
    private var naRede = false
    private var contador = 0
    @Volatile private var atual: Resposta? = null
    val falando get() = atual != null

    private class Resposta(val id: Int, val frases: List<String>, val fim: () -> Unit) {
        /** Falso depois que a internet falhou no meio: o resto sai com a voz que esta no tablet. */
        var rede = true
        @Volatile var alto: Alto? = null
        @Volatile var taxa = 24000
        @Volatile var recebido = ByteArrayOutputStream()
        var mandou = 0L
        /** A internet demorou e o motor usou a voz que esta no tablet. */
        @Volatile var reserva = false
    }

    private val atributos = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANT)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    private val foco = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(atributos).setOnAudioFocusChangeListener {}.build()

    /** Pode ser chamado de novo quando a tela for refeita: o motor continua o mesmo. */
    fun iniciar(c: Context, aoMudar: (falando: Boolean) -> Unit) {
        mudou = aoMudar
        if (::ctx.isInitialized) return
        ctx = c.applicationContext
        som = ctx.getSystemService(AudioManager::class.java)
        ligarMotor()
        Thread({ limpar() }, "limpar").start()
    }

    private fun ligarMotor() {
        pronta = false
        ligando = true
        ligouEm = SystemClock.elapsedRealtime()
        tts = TextToSpeech(ctx) { r -> h.post { iniciou(r) } }
    }

    private fun iniciou(r: Int) {
        ligando = false
        if (r == TextToSpeech.SUCCESS) {
            try {
                vozes = tts.voices?.filter { it.features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) != true }.orEmpty()
            } catch (e: Exception) { /* fica com a voz padrao */ }
            if (vozes.none { it.name.startsWith(VOZ) }) tts.language = Locale("pt", "BR")
            tts.setOnUtteranceProgressListener(ouvinte)
            pronta = true
            // O motor so carrega a voz na primeira frase: gasta esse tempo agora, sem som. A reserva demora mais e vai depois.
            preparar(true)
            h.postDelayed({ if (pronta && atual == null) preparar(false) }, 20_000)
        }
        espera?.let { (t, f) -> espera = null; falar(t, f) }
    }

    private fun preparar(rede: Boolean): Boolean { escolherVoz(rede); return fabricar("Olá.", "0 0") }

    private fun fabricar(frase: String, id: String): Boolean {
        usadaEm = SystemClock.elapsedRealtime()
        // Internet lenta: desiste logo e a frase sai com a voz que esta no tablet.
        val pressa = Bundle().apply {
            putString(TextToSpeech.Engine.KEY_FEATURE_NETWORK_TIMEOUT_MS, "$ESPERA")
            putString(TextToSpeech.Engine.KEY_FEATURE_NETWORK_RETRIES_COUNT, "0")
        }
        return tts.synthesizeToFile(frase, pressa, File(ctx.cacheDir, "fala.wav"), id) == TextToSpeech.SUCCESS
    }

    /** Depois de um tempo parado o motor demora na primeira frase: acorda junto com a Safira, enquanto a pessoa ainda fala. */
    fun aquecer() {
        val agora = SystemClock.elapsedRealtime()
        if (ligando || atual != null || agora - usadaEm < 45_000) return
        if (pronta && preparar(true)) return
        if (agora - ligouEm > 15_000) ligarMotor()
    }

    /** Escolhe a voz dos ajustes: a de alta qualidade se houver internet, ou a que esta no tablet. */
    private fun escolherVoz(rede: Boolean) {
        val timbre = Ajustes.VOZES[Ajustes.voz]
        tts.setPitch(timbre.tom)
        tts.setSpeechRate(timbre.ritmo)
        val nome = "$VOZ${timbre.base}-"
        val v = (if (rede && Rede.online(ctx)) vozes.firstOrNull { it.name == nome + "network" } else null)
            ?: vozes.firstOrNull { it.name == nome + "local" } ?: return
        naRede = v.name.endsWith("network")
        tts.setVoice(v)
    }

    // ---- fala ----

    fun falar(texto: String, fim: () -> Unit = {}) {
        calar()
        if (ligando) { espera = texto to fim; return }
        val r = Resposta(++contador, dividir(texto), fim)
        atual = r
        mudou(true)
        som.requestAudioFocus(foco)
        // Sem voz nenhuma, espera o tempo de ler. Com voz, isto so serve de garantia se ela travar.
        val leitura = 2500L + texto.length * 65
        h.postDelayed({ if (r.alto == null) terminou(r) }, max(12_000L, leitura))
        h.postDelayed({ if (atual === r) { r.alto?.calar(); terminou(r) } }, 12_000L + leitura * 3)
        if (r.frases.isEmpty()) terminou(r) else frase(r, 0)
    }

    /** Pedacos pequenos: o primeiro sai mais rapido, e calar no meio desperdica menos. */
    private fun dividir(t: String): List<String> {
        val l = ArrayList<String>()
        for (f in t.split(Regex("(?<=[.!?;:,])\\s+"))) {
            val u = l.lastOrNull()
            if (u != null && u.length + f.length < (if (u.endsWith(",")) 110 else 60)) l[l.lastIndex] = "$u $f" else l.add(f)
        }
        return l.filter { it.isNotBlank() }
    }

    private fun frase(r: Resposta, i: Int) {
        if (atual !== r) return
        guardada(r.frases[i])?.let { (taxa, som) ->
            r.taxa = taxa
            tocar(r, som)
            return depoisDe(r, i)
        }
        r.recebido = ByteArrayOutputStream()
        r.mandou = SystemClock.elapsedRealtime()
        if (pronta) escolherVoz(r.rede)
        if (pronta && fabricar(r.frases[i], "${r.id} $i")) return
        // O Android fechou o motor para poupar memoria: liga de novo e continua desta frase.
        if (SystemClock.elapsedRealtime() - ligouEm > 15_000) {
            atual = null
            r.alto?.fechar()
            espera = r.frases.drop(i).joinToString(" ") to r.fim
            ligarMotor()
        }
    }

    private fun depoisDe(r: Resposta, i: Int) {
        if (atual !== r) return
        if (i + 1 < r.frases.size) frase(r, i + 1) else r.alto?.fechar()
    }

    private fun tocar(r: Resposta, pedaco: ByteArray) {
        val a = r.alto ?: Alto(r.taxa, atributos) { h.post { terminou(r) } }.also {
            r.alto = it
            it.start()
        }
        a.por(pedaco)
    }

    /** O motor avisa por outra linha de execucao. O id e "resposta frase"; o que for de uma resposta ja calada e ignorado. */
    private val ouvinte = object : UtteranceProgressListener() {
        private fun <T> da(id: String, f: (Resposta, Int) -> T): T? {
            val r = atual ?: return null
            return if (id.substringBefore(' ') == r.id.toString()) f(r, id.substringAfter(' ').toInt()) else null
        }
        override fun onStart(id: String) {}
        override fun onBeginSynthesis(id: String, taxa: Int, formato: Int, canais: Int) { da(id) { r, _ -> r.taxa = taxa } }
        override fun onAudioAvailable(id: String, pedaco: ByteArray) {
            da(id) { r, _ ->
                if (r.recebido.size() == 0) r.reserva = SystemClock.elapsedRealtime() - r.mandou > ESPERA
                tocar(r, pedaco)
                r.recebido.write(pedaco)
            }
        }
        override fun onDone(id: String) { h.post { da(id) { r, i -> guardar(r, i); depoisDe(r, i) } } }
        @Deprecated("exigido pela classe") override fun onError(id: String) = onError(id, 0)
        /** A internet falhou no meio: repete a frase com a voz que esta no tablet. */
        override fun onError(id: String, codigo: Int) { h.post { da(id) { r, i -> if (r.rede) { r.rede = false; frase(r, i) } else r.alto?.fechar() ?: terminou(r) } } }
    }

    private fun terminou(r: Resposta) {
        if (atual !== r) return
        silencio()
        r.fim()
    }

    fun calar() {
        espera = null
        atual?.alto?.calar()
        if (atual != null) silencio()
    }

    private fun silencio() {
        atual = null
        som.abandonAudioFocusRequest(foco)
        mudou(false)
    }

    // ---- frases ja faladas: saem na hora, mesmo sem internet ----

    private val pasta get() = File(ctx.cacheDir, "falas").apply { mkdirs() }

    private fun arquivo(frase: String): File {
        val t = Ajustes.VOZES[Ajustes.voz]
        return File(pasta, UUID.nameUUIDFromBytes("${t.base} ${t.tom} ${t.ritmo} $frase".toByteArray()).toString())
    }

    private fun guardada(frase: String): Pair<Int, ByteArray>? = try {
        val f = arquivo(frase)
        if (!f.exists()) null else {
            f.setLastModified(System.currentTimeMillis())
            val b = ByteBuffer.wrap(f.readBytes())
            b.getInt() to ByteArray(b.remaining()).also { b.get(it) }
        }
    } catch (e: Exception) { null }

    /** So as curtas e de alta qualidade; as longas quase nunca se repetem. */
    private fun guardar(r: Resposta, i: Int) {
        val som = r.recebido.toByteArray()
        if (!naRede || !r.rede || r.reserva || r.frases[i].length > 90 || som.isEmpty()) return
        try {
            val f = arquivo(r.frases[i])
            val parte = File(f.path + ".parte")
            parte.writeBytes(ByteBuffer.allocate(4 + som.size).putInt(r.taxa).put(som).array())
            parte.renameTo(f)
        } catch (e: Exception) { Log.w("Safira", "nao guardou a frase: $e") }
    }

    private fun limpar() {
        var total = 0L
        pasta.listFiles().orEmpty().sortedByDescending { it.lastModified() }.forEach { total += it.length(); if (total > 25_000_000) it.delete() }
    }

    /** Toca os pedacos de som conforme eles chegam. */
    private class Alto(taxa: Int, atributos: AudioAttributes, private val acabou: () -> Unit) : Thread("alto") {
        private val fila = LinkedBlockingQueue<ByteArray>()
        private val folga = max(AudioTrack.getMinBufferSize(taxa, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT), taxa / 2)
        private val trilha = AudioTrack.Builder().setAudioAttributes(atributos).setAudioFormat(
            AudioFormat.Builder().setSampleRate(taxa).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()
        ).setTransferMode(AudioTrack.MODE_STREAM).setBufferSizeInBytes(folga).build()
        @Volatile private var vivo = true

        fun por(b: ByteArray) { fila.put(b) }
        /** Nao vem mais nada: toca o que falta e avisa. */
        fun fechar() { fila.put(ByteArray(0)) }
        /** Silencio agora. */
        fun calar() { vivo = false; try { trilha.pause() } catch (e: IllegalStateException) { /* ja tinha acabado */ }; fechar() }

        private fun escrever(b: ByteArray): Int {
            var n = 0
            while (vivo && n < b.size) { val k = trilha.write(b, n, b.size - n); if (k <= 0) break; n += k }
            return n
        }

        override fun run() {
            var quadros = 0
            if (vivo) trilha.play()
            while (vivo) {
                val b = fila.take()
                if (b.isEmpty()) break
                quadros += escrever(b) / 2
            }
            // O silencio empurra para fora o que ainda esta guardado na saida de som.
            if (vivo) escrever(ByteArray(folga))
            val limite = SystemClock.elapsedRealtime() + 4000
            while (vivo && trilha.playbackHeadPosition < quadros && SystemClock.elapsedRealtime() < limite) sleep(20)
            val fim = vivo
            vivo = false
            synchronized(this) { trilha.release() }
            if (fim) acabou()
        }
    }
}
