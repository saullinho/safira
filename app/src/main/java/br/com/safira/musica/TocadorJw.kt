package br.com.safira.musica

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.SurfaceHolder
import br.com.safira.dados.Clipe

/** Toca uma lista de musicas do jw.org, uma depois da outra: so o som ou, com uma [tela], tambem o video. */
class TocadorJw(private val mudou: () -> Unit, private val falhou: () -> Unit) {
    private val h = Handler(Looper.getMainLooper())
    private var tocador: MediaPlayer? = null
    private var lista: List<Clipe> = emptyList()
    private var i = 0
    private var erros = 0
    private var baixo = false

    val aberto get() = lista.isNotEmpty()
    val clipe get() = lista.getOrNull(i)
    /** Falso so quando pediram pausa: enquanto carrega ja conta como tocando. */
    var tocando = false; private set
    var pronto = false; private set
    val posicao get() = if (pronto) tocador?.currentPosition?.toLong() ?: 0L else 0L

    var tela: SurfaceHolder? = null
        set(t) { field = t; tocador?.setDisplay(t) }
    var aoMedir: (largura: Int, altura: Int) -> Unit = { _, _ -> }

    /** Comeca pelo [primeiro], se houver, e segue com os outros em ordem aleatoria. */
    fun abrir(clipes: List<Clipe>, primeiro: Clipe? = null) {
        lista = listOfNotNull(primeiro) + clipes.filter { it !== primeiro }.shuffled()
        i = 0
        erros = 0
        carregar()
    }

    private fun carregar() {
        soltar()
        val c = clipe ?: return
        tocando = true
        val m = MediaPlayer()
        tocador = m
        m.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
        m.setDisplay(tela)
        m.setOnPreparedListener {
            if (it !== tocador) return@setOnPreparedListener
            pronto = true
            erros = 0
            volume()
            if (tocando) it.start()
            mudou()
        }
        m.setOnVideoSizeChangedListener { _, w, h -> if (w > 0 && h > 0) aoMedir(w, h) }
        m.setOnCompletionListener { if (it === tocador) proximo() }
        m.setOnErrorListener { _, o, x -> h.post { if (m === tocador) defeito("$o $x") }; true }
        try { m.setDataSource(c.url); m.prepareAsync() } catch (e: Exception) { return defeito(e.toString()) }
        mudou()
    }

    /** Um clipe com defeito e pulado; varios seguidos querem dizer internet fora. */
    private fun defeito(motivo: String) {
        Log.w("Safira", "clipe falhou: $motivo")
        if (++erros >= 3) { fechar(); falhou() } else proximo()
    }

    private fun pular(n: Int) { if (aberto) { i = (i + n + lista.size) % lista.size; carregar() } }
    fun proximo() = pular(1)
    fun anterior() = pular(-1)
    fun pausar() { if (!aberto) return; tocando = false; if (pronto) tocador?.pause(); mudou() }
    fun continuar() { if (!aberto) return; tocando = true; if (pronto) tocador?.start(); mudou() }

    /** Abaixa o som enquanto a Safira ouve ou fala. */
    fun abaixar(sim: Boolean) { baixo = sim; volume() }
    private fun volume() { if (pronto) (if (baixo) 0.12f else 1f).let { tocador?.setVolume(it, it) } }

    private fun soltar() {
        pronto = false
        tocador?.let { it.setOnErrorListener(null); it.setOnCompletionListener(null); it.reset(); it.release() }
        tocador = null
    }

    fun fechar() {
        soltar()
        lista = emptyList()
        tocando = false
    }
}
