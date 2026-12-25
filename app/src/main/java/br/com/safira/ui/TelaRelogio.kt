package br.com.safira.ui

import android.content.Context
import android.graphics.Canvas
import android.view.ViewGroup
import br.com.safira.Tema
import br.com.safira.cerebro.Avisos
import br.com.safira.dados.Previsao
import br.com.safira.musica.Faixa
import java.util.Calendar

/** Tela 1: relogio de folhas, sempre do mesmo tamanho, e um cartao pequeno do Spotify no rodape enquanto ha musica. */
class TelaRelogio(ctx: Context, acaoMusica: (String) -> Unit) : ViewGroup(ctx) {
    private val relogio = RelogioFlipView(ctx)
    private val info = Info(ctx)
    private val cartao = CartaoMusicaView(ctx, acaoMusica)
    private var comMusica = false
    private var e = 1f

    init {
        // A folha que cai passa um pouco da borda do cartao.
        clipChildren = false
        addView(relogio); addView(info); addView(cartao)
        cartao.alpha = 0f
        cartao.visibility = INVISIBLE
    }

    override fun onMeasure(wm: Int, hm: Int) {
        setMeasuredDimension(MeasureSpec.getSize(wm), MeasureSpec.getSize(hm))
        for (i in 0 until childCount) getChildAt(i).measure(wm, hm)
    }

    override fun onLayout(mudou: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val w = r - l
        e = minOf(w / 1280f, (b - t) / 800f)
        fun por(v: android.view.View, x: Float, y: Float, larg: Float, alt: Float) {
            val x0 = (w - 1280 * e) / 2 + x * e
            v.layout(x0.toInt(), (y * e).toInt(), (x0 + larg * e).toInt(), ((y + alt) * e).toInt())
        }
        por(relogio, 36f, 168f, 1208f, 372f)
        por(info, 0f, 572f, 1280f, 70f)
        por(cartao, 390f, 714f, 500f, 74f)
        arrumar(false)
    }

    private fun arrumar(animado: Boolean) {
        if (animado) {
            if (comMusica) {
                cartao.visibility = VISIBLE
                cartao.translationY = 40 * e
                Animar.mover(cartao, 420).alpha(1f).translationY(0f)
            } else Animar.mover(cartao, 300).alpha(0f).translationY(40 * e).withEndAction { if (!comMusica) cartao.visibility = INVISIBLE }
        } else {
            cartao.alpha = if (comMusica) 1f else 0f
            cartao.translationY = 0f
            cartao.visibility = if (comMusica) VISIBLE else INVISIBLE
        }
    }

    private val guardarCartao = Runnable { mostrarCartao(false) }

    /** O cartao aparece quando a musica toca e se recolhe 5 segundos depois que ela para. */
    fun musica(f: Faixa?) {
        if (f != null) cartao.mostrar(f)
        removeCallbacks(guardarCartao)
        if (f != null && f.tocando) mostrarCartao(true)
        else if (f == null) mostrarCartao(false)
        else if (comMusica) postDelayed(guardarCartao, 5000)
    }

    private fun mostrarCartao(sim: Boolean) {
        if (sim == comMusica) return
        comMusica = sim
        if (width > 0) arrumar(isShown)
    }

    fun previsao(p: Previsao?) { info.previsao = p; info.invalidate() }

    fun ligar(sim: Boolean) {
        if (sim) relogio.ligar() else relogio.desligar()
        cartao.ligar(sim)
        info.ligar(sim)
    }

    fun tema() { setBackgroundColor(Tema.cores.fundo); relogio.redesenhar(); info.invalidate(); cartao.invalidate() }

    fun avisosMudaram() = info.ligar(info.ligada)

    /** "sexta-feira, 25 de dezembro   31°   timer 4:59" */
    private class Info(ctx: Context) : Quadro(ctx) {
        var previsao: Previsao? = null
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
            val p = previsao
            val temp = p?.let { "${it.agora}°" }
            val vao = 34f
            var total = letra.measureText(data) / e
            if (temp != null) total += vao + 48 + letra.measureText(temp) / e
            if (textoAviso != null) total += vao + letra.measureText(textoAviso) / e
            var x = (width / e - total) / 2
            x += c.escrever(data, x, 44f, 27f, cor.fraco) + vao
            if (p != null && temp != null) {
                Icones.clima(c, p.codigo, p.deDia, (x + 18) * e, 35 * e, 20 * e, if (cor.escuro) 0xFFD5D8DB.toInt() else 0xFF8B9299.toInt(), 0xFFF2B53A.toInt(), 0xFF4DA3E8.toInt())
                x += 48
                x += c.escrever(temp, x, 44f, 27f, cor.texto) + vao
            }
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
