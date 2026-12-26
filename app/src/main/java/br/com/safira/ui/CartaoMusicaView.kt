package br.com.safira.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import br.com.safira.Tema
import br.com.safira.musica.Faixa
import kotlin.math.max

/** Cartao pequeno da musica, no rodape de todas as telas: capa, titulo, artista, progresso e botoes. Mede 500x74. */
class CartaoMusicaView(ctx: Context, private val acao: (String) -> Unit) : Quadro(ctx) {
    private var faixa: Faixa? = null
    private var capa: Bitmap? = null
    private val pintaCapa = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val pintaFundo = Paint(Paint.ANTI_ALIAS_FLAG)
    private var fundoEscuro: Boolean? = null
    private val r = RectF()
    private var apertado = 0
    private var ligado = false
    private val h = Handler(Looper.getMainLooper())
    private val segundo = object : Runnable {
        override fun run() { invalidate(); if (ligado && faixa?.tocando == true) h.postDelayed(this, 1000) }
    }

    private var aberto = false
    private val guardar = Runnable { abrir(false) }

    init { alpha = 0f; visibility = INVISIBLE }

    /** Aparece quando a musica toca e se recolhe 5 segundos depois que ela para. */
    fun musica(f: Faixa?) {
        if (f != null) mostrar(f)
        removeCallbacks(guardar)
        if (f != null && f.tocando) abrir(true)
        else if (f == null) abrir(false)
        else if (aberto) postDelayed(guardar, 5000)
    }

    private fun abrir(sim: Boolean) {
        if (sim == aberto) return
        aberto = sim
        if (sim) {
            visibility = VISIBLE
            translationY = 40 * e
            Animar.mover(this, 420).alpha(1f).translationY(0f)
        } else Animar.mover(this, 300).alpha(0f).translationY(40 * e).withEndAction { if (!aberto) visibility = INVISIBLE }
    }

    private fun mostrar(f: Faixa?) {
        faixa = f
        if (f?.capa !== capa) {
            capa = f?.capa
            pintaCapa.shader = capa?.let { b ->
                BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(encaixe(b)) }
            }
        }
        contar()
        invalidate()
    }

    fun ligar(sim: Boolean) { ligado = sim; contar() }

    private fun contar() {
        h.removeCallbacks(segundo)
        if (ligado && faixa?.tocando == true) h.postDelayed(segundo, 1000)
    }

    private fun encaixe(b: Bitmap): Matrix {
        val lado = 54 * e
        val k = max(lado / b.width, lado / b.height)
        return Matrix().apply {
            setScale(k, k)
            postTranslate(10 * e + (lado - b.width * k) / 2, 10 * e + (lado - b.height * k) / 2)
        }
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        e = w / 500f
        fundoEscuro = null
        val c = capa
        capa = null
        if (c != null) mostrar(faixa)
    }

    override fun onDraw(c: Canvas) {
        val f = faixa ?: return
        val escuro = Tema.cores.escuro
        val texto = if (escuro) 0xFFFFFFFF.toInt() else 0xFF141B22.toInt()
        val fraco = if (escuro) 0xFFA9AFB6.toInt() else 0xFF4C5660.toInt()
        if (fundoEscuro != escuro) {
            fundoEscuro = escuro
            val (a, b) = if (escuro) 0xFF1C1D1F.toInt() to 0xFF10293D.toInt() else 0xFFFFFFFF.toInt() to 0xFFD9ECF9.toInt()
            pintaFundo.shader = LinearGradient(0f, 0f, width.toFloat(), 0f, a, b, Shader.TileMode.CLAMP)
        }
        r.set(0f, 0f, width.toFloat(), height.toFloat())
        c.drawRoundRect(r, 18 * e, 18 * e, pintaFundo)
        // Capa
        r.set(10 * e, 10 * e, 64 * e, 64 * e)
        if (pintaCapa.shader != null) c.drawRoundRect(r, 9 * e, 9 * e, pintaCapa)
        else {
            pincel.color = if (escuro) 0xFF23303B.toInt() else 0xFFCFE5F5.toInt()
            c.drawRoundRect(r, 9 * e, 9 * e, pincel)
            c.escrever("♪", 37f, 47f, 28f, fraco, alinhar = Paint.Align.CENTER)
        }
        // Titulo, artista e progresso
        c.escrever(f.titulo, 78f, 31f, 19f, texto, Tema.negrito, ate = 232f)
        c.escrever(f.artista, 78f, 51f, 15f, fraco, ate = 232f)
        val feito = if (f.duracao > 0) f.posicao().toFloat() / f.duracao else 0f
        pincel.color = if (escuro) 0x33FFFFFF else 0x26141B22
        r.set(78 * e, 61 * e, 310 * e, 64 * e); c.drawRoundRect(r, 2 * e, 2 * e, pincel)
        pincel.color = texto
        r.right = (78 + 232 * feito) * e; c.drawRoundRect(r, 2 * e, 2 * e, pincel)
        // Botoes
        val y = 37 * e
        Icones.pular(c, 350 * e, y, 15 * e, false, if (apertado == 1) fraco else texto)
        pincel.color = if (apertado == 2) fraco else texto
        c.drawCircle(406 * e, y, 21 * e, pincel)
        val miolo = if (escuro) 0xFF080E14.toInt() else 0xFFFFFFFF.toInt()
        if (f.tocando) Icones.pausar(c, 406 * e, y, 15 * e, miolo) else Icones.tocar(c, 406 * e, y, 13 * e, miolo)
        Icones.pular(c, 462 * e, y, 15 * e, true, if (apertado == 3) fraco else texto)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(m: MotionEvent): Boolean {
        if (faixa == null) return false
        val x = m.x / e
        val qual = when { x in 318f..378f -> 1; x in 378f..434f -> 2; x > 434f -> 3; else -> 0 }
        when (m.actionMasked) {
            MotionEvent.ACTION_DOWN -> { if (qual == 0) return false; apertado = qual; invalidate() }
            MotionEvent.ACTION_UP -> {
                if (qual == apertado) acao(arrayOf("", "anterior", "alternar", "proxima")[qual])
                apertado = 0; invalidate()
            }
            MotionEvent.ACTION_CANCEL -> { apertado = 0; invalidate() }
        }
        return true
    }
}
