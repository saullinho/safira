package br.com.safira.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.widget.FrameLayout
import br.com.safira.Tema
import br.com.safira.dados.Clipe
import br.com.safira.musica.TocadorJw
import kotlin.math.hypot

/** Os clipes musicais do jw.org com o video, em tela cheia. */
class PainelVideo(ctx: Context, private val fechou: () -> Unit, falhou: () -> Unit) : FrameLayout(ctx) {
    private val video = SurfaceView(ctx)
    private val controles: Controles = Controles(ctx)
    private val tocador: TocadorJw = TocadorJw({ controles.aparecer() }) { fechar(); falhou() }
    private var espera: List<Clipe>? = null
    val aberto get() = visibility == VISIBLE
    val titulo get() = tocador.clipe?.titulo

    init {
        visibility = GONE
        setBackgroundColor(0xFF000000.toInt())
        addView(video, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT, android.view.Gravity.CENTER))
        addView(controles)
        tocador.aoMedir = { w, h -> caber(w, h) }
        video.holder.addCallback(object : SurfaceHolder.Callback {
            override fun surfaceCreated(h: SurfaceHolder) { tocador.tela = h; espera?.let { espera = null; tocador.abrir(it) } }
            override fun surfaceChanged(h: SurfaceHolder, f: Int, w: Int, a: Int) {}
            override fun surfaceDestroyed(h: SurfaceHolder) { tocador.tela = null }
        })
    }

    fun abrir(clipes: List<Clipe>) {
        visibility = VISIBLE
        if (tocador.tela != null) tocador.abrir(clipes) else espera = clipes
        controles.aparecer()
    }

    private fun caber(w: Int, h: Int) {
        val k = minOf(width.toFloat() / w, height.toFloat() / h)
        video.layoutParams = LayoutParams((w * k).toInt(), (h * k).toInt(), android.view.Gravity.CENTER)
    }

    fun proximo() = tocador.proximo()
    fun anterior() = tocador.anterior()
    fun pausar() = tocador.pausar()
    fun continuar() = tocador.continuar()
    fun abaixar(sim: Boolean) = tocador.abaixar(sim)

    fun fechar() {
        if (!aberto) return
        espera = null
        tocador.fechar()
        visibility = GONE
        fechou()
    }

    @SuppressLint("ViewConstructor")
    private inner class Controles(ctx: Context) : Quadro(ctx) {
        private var ate = 0L
        private val botoes = listOf("anterior" to 500f, "alternar" to 610f, "proximo" to 720f, "fechar" to 1204f)

        fun aparecer() { ate = System.currentTimeMillis() + 6000; invalidate() }

        override fun onDraw(c: Canvas) {
            val (toca, pronto) = tocador.tocando to tocador.pronto
            if (System.currentTimeMillis() >= ate && toca && pronto) return
            val branco = 0xFFFFFFFF.toInt()
            pincel.color = 0x99000000.toInt()
            c.drawRect(0f, 640 * e, width.toFloat(), height.toFloat(), pincel)
            c.escrever(if (pronto) titulo.orEmpty() else "carregando ${titulo.orEmpty()}...", 46f, 690f, 27f, branco, Tema.negrito, ate = 1080f)
            c.escrever("clipes musicais · jw.org", 46f, 745f, 20f, 0xFF7FD0FF.toInt())
            Icones.pular(c, 500 * e, 742 * e, 24 * e, false, branco)
            pincel.color = branco
            c.drawCircle(610 * e, 742 * e, 34 * e, pincel)
            if (toca) Icones.pausar(c, 610 * e, 742 * e, 24 * e, 0xFF000000.toInt()) else Icones.tocar(c, 610 * e, 742 * e, 20 * e, 0xFF000000.toInt())
            Icones.pular(c, 720 * e, 742 * e, 24 * e, true, branco)
            pincel.strokeWidth = 4 * e; pincel.strokeCap = Paint.Cap.ROUND
            c.drawLine(1188 * e, 726 * e, 1220 * e, 758 * e, pincel)
            c.drawLine(1220 * e, 726 * e, 1188 * e, 758 * e, pincel)
            if (toca) postInvalidateDelayed(500)
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(m: MotionEvent): Boolean {
            if (m.actionMasked != MotionEvent.ACTION_UP) return true
            val mostrando = System.currentTimeMillis() < ate || !tocador.tocando
            val b = botoes.firstOrNull { hypot(m.x / e - it.second, m.y / e - 742) < 52 }?.first
            aparecer()
            if (mostrando) when (b) {
                "anterior" -> anterior()
                "alternar" -> if (tocador.tocando) pausar() else continuar()
                "proximo" -> proximo()
                "fechar" -> fechar()
            }
            return true
        }
    }
}
