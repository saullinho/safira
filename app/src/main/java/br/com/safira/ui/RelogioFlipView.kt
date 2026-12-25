package br.com.safira.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Camera
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.text.format.DateFormat
import android.os.SystemClock
import android.view.View
import br.com.safira.Tema
import java.util.Calendar
import kotlin.math.min

/**
 * Relogio de folhas: tres cartoes (hora, minuto, segundo) partidos ao meio.
 * Cada cartao e desenhado uma vez numa imagem; a animacao so gira as metades,
 * para pesar pouco no tablet.
 */
class RelogioFlipView(ctx: Context) : View(ctx) {

    private class Cartao {
        var valor = -1
        var antes: Bitmap? = null
        var depois: Bitmap? = null
        var virando = false
    }

    private val cartoes = Array(3) { Cartao() }
    private val tinta = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val sombra = Paint()
    private val letra = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Tema.digitos; textAlign = Paint.Align.CENTER }
    private val camera = Camera()
    private val matriz = Matrix()
    private val origem = Rect()
    private val destino = RectF()
    private var lado = 0
    private var ligado = false
    private var giro = 1f
    private var inicioDoGiro = 0L

    private val tique = object : Runnable {
        override fun run() {
            if (!ligado) return
            atualizar(true)
            postDelayed(this, 1000 - System.currentTimeMillis() % 1000)
        }
    }

    fun ligar() {
        if (ligado) return
        ligado = true
        atualizar(false)
        postDelayed(tique, 1000 - System.currentTimeMillis() % 1000)
    }

    fun desligar() {
        ligado = false
        removeCallbacks(tique)
        pararGiro()
    }

    private fun pararGiro() {
        inicioDoGiro = 0
        cartoes.forEach { it.virando = false }
    }

    fun redesenhar() {
        cartoes.forEach { it.valor = -1 }
        if (lado > 0) atualizar(false)
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        // Proporcao do app original: cartoes de 365 px com vaos de 45 numa tela de 1280.
        val novo = min(h.toFloat(), w / 3.246f).toInt()
        if (novo != lado) {
            lado = novo
            redesenhar()
        }
    }

    private fun atualizar(animar: Boolean) {
        if (lado <= 0) return
        pararGiro()
        val c = Calendar.getInstance()
        val h24 = DateFormat.is24HourFormat(context)
        val hora = if (h24) c.get(Calendar.HOUR_OF_DAY) else c.get(Calendar.HOUR).let { if (it == 0) 12 else it }
        val periodo = if (h24) null else if (c.get(Calendar.AM_PM) == Calendar.AM) "AM" else "PM"
        val valores = intArrayOf(hora, c.get(Calendar.MINUTE), c.get(Calendar.SECOND))
        var mudou = false
        for (i in 0..2) {
            val k = cartoes[i]
            if (k.valor == valores[i]) continue
            val reuso = k.antes
            k.antes = k.depois
            k.depois = pintar(valores[i], if (i == 0) periodo else null, h24 || i > 0, reuso)
            k.virando = animar && k.antes != null
            k.valor = valores[i]
            mudou = true
        }
        if (mudou && animar) inicioDoGiro = SystemClock.uptimeMillis()
        if (mudou) invalidate()
    }

    private fun pintar(valor: Int, periodo: String?, doisDigitos: Boolean, reuso: Bitmap?): Bitmap {
        val cor = Tema.cores
        val b = if (reuso != null && reuso.width == lado) reuso.apply { eraseColor(0) }
        else Bitmap.createBitmap(lado, lado, Bitmap.Config.ARGB_8888)
        val tela = Canvas(b)
        val s = lado.toFloat()
        val raio = s * 0.1f
        val meio = s / 2
        tinta.style = Paint.Style.FILL
        destino.set(0f, 0f, s, s)
        tela.save(); tela.clipRect(0f, 0f, s, meio); tinta.color = cor.cartaoCima
        tela.drawRoundRect(destino, raio, raio, tinta); tela.restore()
        tela.save(); tela.clipRect(0f, meio, s, s); tinta.color = cor.cartaoBaixo
        tela.drawRoundRect(destino, raio, raio, tinta); tela.restore()
        letra.color = cor.digito
        letra.textSize = s * 0.86f
        val texto = if (doisDigitos) valor.toString().padStart(2, '0') else valor.toString()
        val caixa = Rect()
        letra.getTextBounds("0", 0, 1, caixa)
        tela.drawText(texto, meio, meio - caixa.exactCenterY(), letra)
        if (periodo != null) {
            letra.textSize = s * 0.085f
            letra.textAlign = Paint.Align.LEFT
            tela.drawText(periodo, s * 0.07f, s * 0.13f, letra)
            letra.textAlign = Paint.Align.CENTER
        }
        return b
    }

    override fun onDraw(tela: Canvas) {
        if (lado <= 0) return
        if (inicioDoGiro > 0) {
            // Conta o tempo aqui, sem depender da escala de animacoes do Android.
            giro = (SystemClock.uptimeMillis() - inicioDoGiro) / DURACAO
            if (giro < 1f) postInvalidateOnAnimation() else pararGiro()
        }
        val vao = lado * 0.123f
        var x = (width - (lado * 3 + vao * 2)) / 2
        val y = (height - lado) / 2f
        for (k in cartoes) {
            desenharCartao(tela, k, x, y)
            x += lado + vao
        }
    }

    private fun desenharCartao(tela: Canvas, k: Cartao, x: Float, y: Float) {
        val novo = k.depois ?: return
        val velho = k.antes
        if (!k.virando || velho == null) {
            tela.drawBitmap(novo, x, y, tinta)
        } else {
            metade(tela, novo, true, x, y)
            metade(tela, velho, false, x, y)
            // Folha que cai: primeiro a metade de cima antiga, depois a de baixo nova.
            val p = giro * giro * (3 - 2 * giro)
            val cima = p < 0.5f
            val angulo = if (cima) -180f * p else 180f * (1 - p)
            tela.save()
            camera.save()
            camera.setLocation(0f, 0f, -lado / 24f)
            camera.rotateX(angulo)
            camera.getMatrix(matriz)
            camera.restore()
            matriz.preTranslate(-lado / 2f, -lado / 2f)
            matriz.postTranslate(x + lado / 2f, y + lado / 2f)
            tela.concat(matriz)
            metade(tela, if (cima) velho else novo, cima, 0f, 0f)
            // Escurece a folha conforme ela fica de lado.
            sombra.color = ((if (cima) p else 1 - p) * 2 * 120).toInt() shl 24
            val r = lado * 0.1f
            destino.set(0f, 0f, lado.toFloat(), lado.toFloat())
            tela.clipRect(0f, if (cima) 0f else lado / 2f, lado.toFloat(), if (cima) lado / 2f else lado.toFloat())
            tela.drawRoundRect(destino, r, r, sombra)
            tela.restore()
        }
        tinta.color = Tema.cores.corte
        val e = lado * 0.0045f
        tela.drawRect(x, y + lado / 2f - e, x + lado, y + lado / 2f + e, tinta)
    }

    private fun metade(tela: Canvas, b: Bitmap, cima: Boolean, x: Float, y: Float) {
        val m = lado / 2
        if (cima) origem.set(0, 0, lado, m) else origem.set(0, m, lado, lado)
        destino.set(x, y + origem.top, x + lado, y + origem.bottom)
        tela.drawBitmap(b, origem, destino, tinta)
    }

    override fun onDetachedFromWindow() {
        desligar()
        super.onDetachedFromWindow()
    }

    private companion object { const val DURACAO = 460f }
}
