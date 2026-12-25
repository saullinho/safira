package br.com.safira.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import br.com.safira.Tema
import kotlin.math.abs
import kotlin.math.sin

/** Sobe do rodape quando a Safira ouve ou responde, como uma janela de terminal. */
class PainelVoz(ctx: Context) : LinearLayout(ctx) {
    private val ondas = Ondas(ctx)
    private val pedido = TextView(ctx)
    private val resposta = TextView(ctx)
    private val e = ctx.escala
    private var cheio = ""
    private var escritos = 0
    var aberto = false; private set

    private val digitar = object : Runnable {
        override fun run() {
            escritos = minOf(cheio.length, escritos + 2)
            resposta.text = if (escritos < cheio.length) cheio.substring(0, escritos) + "█" else cheio
            if (escritos < cheio.length) postDelayed(this, 28)
        }
    }

    init {
        orientation = VERTICAL
        gravity = Gravity.TOP
        visibility = INVISIBLE
        isClickable = true
        clipChildren = false
        clipToPadding = false
        val lado = (46 * e).toInt()
        setPadding(lado, 0, lado, (34 * e).toInt())
        minimumHeight = (216 * e).toInt()
        addView(ondas, LayoutParams(LayoutParams.MATCH_PARENT, (62 * e).toInt()))
        addView(pedido, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(resposta, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply { topMargin = (14 * e).toInt() })
        pedido.setTextSize(TypedValue.COMPLEX_UNIT_PX, 24 * e)
        pedido.typeface = Tema.mono
        resposta.typeface = Tema.mono
        resposta.setLineSpacing(0f, 1.18f)
        resposta.maxLines = 7
    }

    fun tema() {
        setBackgroundColor(Tema.cores.painel)
        pintarPedido(dito)
        resposta.setTextColor(Tema.cores.texto)
        ondas.invalidate()
    }

    fun abrir() {
        if (aberto) return
        aberto = true
        tema()
        visibility = VISIBLE
        translationY = (if (height > 0) height else 300).toFloat()
        Animar.mover(this, 260).translationY(0f)
    }

    fun fechar() {
        if (!aberto) return
        aberto = false
        ondas.modo(0)
        Animar.mover(this, 260).translationY(height.toFloat()).withEndAction { if (!aberto) visibility = INVISIBLE }
    }

    private var dito = ""

    private fun pintarPedido(t: String) {
        dito = t
        val s = SpannableString("Safira $t")
        s.setSpan(ForegroundColorSpan(Tema.cores.texto), 0, s.length, 0)
        s.setSpan(ForegroundColorSpan(Tema.cores.azul), 0, 6, 0)
        pedido.text = s
    }

    fun ouvindo(parcial: String = "") {
        abrir()
        ondas.modo(1)
        pintarPedido(if (parcial.isEmpty()) "ouvindo..." else "$parcial█")
        limpar()
    }

    fun pensando(texto: String) {
        abrir()
        ondas.modo(2)
        pintarPedido(texto)
        limpar()
    }

    fun responder(texto: String) {
        abrir()
        ondas.modo(3)
        removeCallbacks(digitar)
        cheio = texto
        escritos = 0
        resposta.setTextSize(TypedValue.COMPLEX_UNIT_PX, (if (texto.length > 260) 25 else 32) * e)
        post(digitar)
    }

    fun quieto() = ondas.modo(0)
    fun nivel(v: Float) = ondas.nivel(v)

    private fun limpar() { removeCallbacks(digitar); cheio = ""; resposta.text = "" }

    /** modo: 0 parado, 1 ouvindo, 2 pensando, 3 falando */
    private class Ondas(ctx: Context) : View(ctx) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private var modo = 0
        private var alvo = 0f
        private var valor = 0f
        private var fase = 0f

        fun modo(m: Int) { modo = m; alvo = 0f; invalidate() }
        fun nivel(v: Float) { alvo = v }

        override fun onDraw(c: Canvas) {
            val azul = Tema.cores.azul
            p.color = azul
            c.drawRect(-paddingLeft - 200f, 0f, width + 200f, height * 0.045f, p)
            fase += 0.16f
            valor += (alvo - valor) * 0.35f
            val n = 56
            val passo = width / n.toFloat()
            for (i in 0 until n) {
                val longe = 1 - abs(i - (n - 1) / 2f) / (n / 2f)
                val v = when (modo) {
                    1 -> 0.06f + valor * longe * (0.55f + 0.45f * sin(i * 0.9f + fase * 2.1f))
                    2 -> 0.06f + 0.45f * longe * maxOf(0f, sin(i * 0.22f - fase * 1.4f))
                    3 -> 0.08f + 0.5f * longe * abs(sin(i * 0.55f + fase) * sin(fase * 0.7f + i * 0.13f))
                    else -> 0.04f
                }
                val a = height * 0.72f * v.coerceIn(0.03f, 1f)
                val y = height * 0.52f
                p.alpha = (90 + 165 * longe).toInt()
                c.drawRoundRect(i * passo + passo * 0.3f, y - a / 2, (i + 1) * passo - passo * 0.3f, y + a / 2, passo, passo, p)
            }
            if (modo != 0 && isShown) postInvalidateDelayed(33)
        }
    }
}
