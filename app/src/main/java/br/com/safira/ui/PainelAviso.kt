package br.com.safira.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import br.com.safira.Tema
import br.com.safira.cerebro.Aviso

/** Tela cheia quando um timer, alarme ou lembrete toca. */
class PainelAviso(ctx: Context, parar: () -> Unit) : Quadro(ctx) {
    var aviso: Aviso? = null; private set

    init { visibility = GONE; setOnClickListener { parar() } }

    fun mostrar(a: Aviso?) {
        aviso = a
        visibility = if (a == null) GONE else VISIBLE
        invalidate()
    }

    override fun onDraw(c: Canvas) {
        val a = aviso ?: return
        val cor = Tema.cores
        c.drawColor(cor.fundo)
        val m = width / e / 2
        val brilha = System.currentTimeMillis() / 700 % 2 == 0L
        c.escrever(if (a.tipo == "timer") "timer" else a.tipo, m, 190f, 34f, cor.azul, Tema.negrito, Paint.Align.CENTER)
        c.escrever(if (a.tipo == "timer") "0:00" else Datas.hora(), m, 430f, 230f, if (brilha) cor.texto else cor.fraco, Tema.negrito, Paint.Align.CENTER)
        val t = if (a.tipo == "timer") "o tempo acabou" else a.texto.ifEmpty { "está na hora" }
        c.escrever(t, m, 530f, 38f, cor.texto, alinhar = Paint.Align.CENTER, ate = 1150f)
        c.escrever("toque na tela ou diga \"Safira, pare\"", m, 690f, 24f, cor.fraco, alinhar = Paint.Align.CENTER)
        postInvalidateDelayed(700 - System.currentTimeMillis() % 700)
    }
}
