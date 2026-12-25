package br.com.safira.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.MotionEvent
import br.com.safira.Tema
import kotlin.math.hypot

/** Rodape: setas das fotos, microfone e ajustes. Fica escondido ate alguem tocar na tela. */
class BarraView(ctx: Context, private val acao: (String) -> Unit) : Quadro(ctx) {
    private var tela = 0
    var ouvindo = false          // microfone aberto, esperando "Safira"
        set(v) { field = v; invalidate() }
    private var apertado: String? = null

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { e = h / 96f }

    fun tela(i: Int) { tela = i; invalidate() }

    init { visibility = INVISIBLE; alpha = 0f }

    private val sumir = Runnable { Animar.mover(this, 300).alpha(0f).withEndAction { visibility = INVISIBLE } }

    fun aparecer() {
        removeCallbacks(sumir)
        if (visibility != VISIBLE) { visibility = VISIBLE; Animar.mover(this, 180).alpha(1f) }
        postDelayed(sumir, 6000)
    }

    private val largura get() = width / e
    private fun botoes() = listOf("ajustes" to largura - 76, "ouvir" to largura - 156) +
        if (tela == 2) listOf("volta" to 78f, "vai" to 156f) else emptyList()

    override fun onDraw(c: Canvas) {
        val cor = Tema.cores
        val sobreFoto = tela != 0
        val texto = if (sobreFoto) 0xFFFFFFFF.toInt() else cor.texto
        val fraco = if (sobreFoto) 0xCCFFFFFF.toInt() else cor.fraco
        val azul = if (sobreFoto) 0xFF7FD0FF.toInt() else cor.azul
        val vidro = if (sobreFoto) 0x3DFFFFFF else cor.contorno
        for ((nome, x) in botoes()) {
            val fundo = if (apertado == nome) azul else vidro
            when (nome) {
                "volta" -> Icones.seta(c, x * e, 48 * e, 32 * e, false, fundo, texto)
                "vai" -> Icones.seta(c, x * e, 48 * e, 32 * e, true, fundo, texto)
                "ajustes" -> {
                    pincel.color = fundo; c.drawCircle(x * e, 48 * e, 32 * e, pincel)
                    pincel.color = texto; pincel.strokeWidth = 3 * e; pincel.strokeCap = Paint.Cap.ROUND
                    for (i in -1..1) c.drawLine((x - 13) * e, (48 + i * 9) * e, (x + 13) * e, (48 + i * 9) * e, pincel)
                }
                else -> {
                    pincel.color = fundo; c.drawCircle(x * e, 48 * e, 32 * e, pincel)
                    val m = if (ouvindo) azul else fraco
                    pincel.color = m
                    c.drawRoundRect((x - 6) * e, 31 * e, (x + 6) * e, 53 * e, 6 * e, 6 * e, pincel)
                    pincel.style = Paint.Style.STROKE; pincel.strokeWidth = 2.6f * e; pincel.strokeCap = Paint.Cap.ROUND
                    c.drawArc((x - 11) * e, 38 * e, (x + 11) * e, 59 * e, 15f, 150f, false, pincel)
                    c.drawLine(x * e, 59 * e, x * e, 65 * e, pincel)
                    if (!ouvindo) c.drawLine((x - 13) * e, 33 * e, (x + 13) * e, 63 * e, pincel)
                    pincel.style = Paint.Style.FILL
                }
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(m: MotionEvent): Boolean {
        val qual = botoes().firstOrNull { hypot(m.x / e - it.second, m.y / e - 48) < 40 }?.first
        when (m.actionMasked) {
            MotionEvent.ACTION_DOWN -> { if (qual == null) return false; aparecer(); apertado = qual; invalidate() }
            MotionEvent.ACTION_UP -> { if (qual != null && qual == apertado) acao(qual); apertado = null; invalidate() }
            MotionEvent.ACTION_CANCEL -> { apertado = null; invalidate() }
        }
        return true
    }
}
