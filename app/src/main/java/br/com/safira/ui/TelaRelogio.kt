package br.com.safira.ui

import android.content.Context
import android.graphics.Canvas
import android.view.ViewGroup
import br.com.safira.Tema
import br.com.safira.cerebro.Avisos
import java.util.Calendar

/** Tela 1: relogio de folhas e, embaixo, a data e o proximo aviso. */
class TelaRelogio(ctx: Context) : ViewGroup(ctx) {
    private val relogio = RelogioFlipView(ctx)
    private val info = Info(ctx)

    init {
        // A folha que cai passa um pouco da borda do cartao.
        clipChildren = false
        addView(relogio); addView(info)
    }

    override fun onMeasure(wm: Int, hm: Int) {
        setMeasuredDimension(MeasureSpec.getSize(wm), MeasureSpec.getSize(hm))
        for (i in 0 until childCount) getChildAt(i).measure(wm, hm)
    }

    override fun onLayout(mudou: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val w = r - l
        val e = minOf(w / 1280f, (b - t) / 800f)
        fun por(v: android.view.View, x: Float, y: Float, larg: Float, alt: Float) {
            val x0 = (w - 1280 * e) / 2 + x * e
            v.layout(x0.toInt(), (y * e).toInt(), (x0 + larg * e).toInt(), ((y + alt) * e).toInt())
        }
        por(relogio, 36f, 168f, 1208f, 372f)
        por(info, 0f, 572f, 1280f, 70f)
    }

    fun ligar(sim: Boolean) {
        if (sim) relogio.ligar() else relogio.desligar()
        info.ligar(sim)
    }

    fun tema() { setBackgroundColor(Tema.cores.fundo); relogio.redesenhar(); info.invalidate() }

    fun avisosMudaram() = info.ligar(info.ligada)

    /** "sexta-feira, 25 de dezembro   timer 4:59" */
    private class Info(ctx: Context) : Quadro(ctx) {
        var ligada = false
        private val tique = object : Runnable {
            override fun run() {
                if (!ligada) return
                invalidate()
                // So conta de segundo em segundo quando ha um timer correndo.
                val espera = if (Avisos.todos().any { it.tipo == "timer" }) 1000L else 60_000L
                postDelayed(this, espera - System.currentTimeMillis() % espera)
            }
        }

        fun ligar(sim: Boolean) { ligada = sim; removeCallbacks(tique); if (sim) tique.run() }
        override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { e = h / 70f }

        override fun onDraw(c: Canvas) {
            val cor = Tema.cores
            val aviso = Avisos.todos().firstOrNull()
            val textoAviso = aviso?.let {
                if (it.tipo == "timer") "timer " + restante(it.quando)
                else Calendar.getInstance().run {
                    val longe = it.quando - timeInMillis > 86_400_000
                    timeInMillis = it.quando
                    it.tipo + (if (longe) " " + Datas.curto(this) else "") + " " + Datas.hora(this)
                }
            }
            letra.typeface = Tema.mono; letra.textSize = 27 * e
            val data = Datas.longa()
            val vao = 34f
            var total = letra.measureText(data) / e
            if (textoAviso != null) total += vao + letra.measureText(textoAviso) / e
            var x = (width / e - total) / 2
            x += c.escrever(data, x, 44f, 27f, cor.fraco) + vao
            if (textoAviso != null) c.escrever(textoAviso, x, 44f, 27f, cor.azul)
        }
    }

    companion object {
        fun restante(quando: Long): String {
            val s = ((quando - System.currentTimeMillis() + 999) / 1000).coerceAtLeast(0)
            return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
        }
    }
}
