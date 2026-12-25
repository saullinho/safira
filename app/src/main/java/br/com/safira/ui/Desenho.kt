package br.com.safira.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import android.view.View
import br.com.safira.Tema
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Quantos pixels reais valem um pixel do desenho de 1280x800. */
val Context.escala: Float get() = resources.displayMetrics.run { maxOf(widthPixels, heightPixels) / 1280f }

/** Base das telas desenhadas. As medidas sao as de uma tela de 1280x800 e [e] ajusta ao tamanho real. */
abstract class Quadro(ctx: Context) : View(ctx) {
    protected var e = 1f
    protected val pincel = Paint(Paint.ANTI_ALIAS_FLAG)
    protected val letra = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { e = minOf(w / 1280f, h / 800f) }

    /** Escreve com a linha de base em (x, y). Devolve a largura. [ate] corta com reticencias. */
    protected fun Canvas.escrever(
        t: String, x: Float, y: Float, tam: Float, cor: Int, fonte: Typeface = Tema.mono,
        alinhar: Paint.Align = Paint.Align.LEFT, ate: Float = 0f, sombra: Boolean = false
    ): Float {
        letra.typeface = fonte
        letra.textSize = tam * e
        letra.color = cor
        letra.textAlign = alinhar
        if (sombra) letra.setShadowLayer(10 * e, 0f, 1.5f * e, 0x99000000.toInt()) else letra.clearShadowLayer()
        val s = if (ate > 0) TextUtils.ellipsize(t, letra, ate * e, TextUtils.TruncateAt.END).toString() else t
        drawText(s, x * e, y * e, letra)
        return letra.measureText(s) / e
    }
}

object Datas {
    val DIAS = arrayOf("domingo", "segunda-feira", "terça-feira", "quarta-feira", "quinta-feira", "sexta-feira", "sábado")
    val CURTOS = arrayOf("dom", "seg", "ter", "qua", "qui", "sex", "sáb")
    val MESES = arrayOf(
        "janeiro", "fevereiro", "março", "abril", "maio", "junho", "julho", "agosto", "setembro", "outubro", "novembro", "dezembro"
    )

    fun dia(c: Calendar) = DIAS[c.get(Calendar.DAY_OF_WEEK) - 1]
    fun curto(c: Calendar) = CURTOS[c.get(Calendar.DAY_OF_WEEK) - 1]
    private fun numero(c: Calendar) = c.get(Calendar.DAY_OF_MONTH).let { if (it == 1) "1º" else "$it" }

    /** "sexta-feira, 25 de dezembro" */
    fun longa(c: Calendar = Calendar.getInstance()) = "${dia(c)}, ${numero(c)} de ${MESES[c.get(Calendar.MONTH)]}"

    /** "Sex, 25 de dez." como no Echo Show. */
    fun media(c: Calendar = Calendar.getInstance()) =
        "${curto(c).replaceFirstChar { it.uppercase() }}, ${numero(c)} de ${MESES[c.get(Calendar.MONTH)].take(3)}."

    fun hora(c: Calendar = Calendar.getInstance()) = "%d:%02d".format(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE))
}

/** Icones do tempo desenhados com formas simples. */
object Icones {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val caminho = Path()

    fun clima(c: Canvas, codigo: Int, deDia: Boolean, x: Float, y: Float, r: Float, nuvem: Int, astro: Int, agua: Int) {
        p.style = Paint.Style.FILL
        when (codigo) {
            0 -> astro(c, deDia, x, y, r * 0.95f, astro)
            1, 2 -> { astro(c, deDia, x + r * 0.32f, y - r * 0.3f, r * 0.62f, astro); nuvem(c, x - r * 0.12f, y + r * 0.22f, r * 0.8f, nuvem) }
            3 -> { nuvem(c, x + r * 0.28f, y - r * 0.22f, r * 0.6f, meio(nuvem)); nuvem(c, x - r * 0.1f, y + r * 0.15f, r * 0.85f, nuvem) }
            45, 48 -> {
                p.color = nuvem
                for (i in 0..3) {
                    val w = r * (if (i % 2 == 0) 0.85f else 0.6f)
                    c.drawRoundRect(x - w, y - r * 0.55f + i * r * 0.36f, x + w, y - r * 0.42f + i * r * 0.36f, r, r, p)
                }
            }
            else -> {
                nuvem(c, x, y - r * 0.2f, r * 0.85f, nuvem)
                when (codigo) {
                    in 95..99 -> raio(c, x, y + r * 0.2f, r * 0.7f, astro)
                    in 71..77, 85, 86 -> { p.color = nuvem; for (i in -1..1) c.drawCircle(x + i * r * 0.42f, y + r * (0.62f + 0.12f * (i and 1)), r * 0.1f, p) }
                    else -> {
                        p.color = agua; p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.strokeWidth = r * 0.12f
                        val n = if (codigo in 51..57 || codigo == 61 || codigo == 80) 1 else 2
                        for (i in -n..n) {
                            val px = x + i * r * (0.76f / n) * 0.62f
                            c.drawLine(px + r * 0.06f, y + r * 0.45f, px - r * 0.06f, y + r * 0.78f, p)
                        }
                        p.style = Paint.Style.FILL
                    }
                }
            }
        }
    }

    private fun meio(cor: Int) = (cor and 0xFFFFFF) or (((cor ushr 24) * 0.55f).toInt() shl 24)

    fun astro(c: Canvas, deDia: Boolean, x: Float, y: Float, r: Float, cor: Int) {
        p.color = cor
        if (!deDia) {
            caminho.rewind()
            caminho.addCircle(x, y, r * 0.8f, Path.Direction.CW)
            val corte = Path().apply { addCircle(x + r * 0.42f, y - r * 0.28f, r * 0.68f, Path.Direction.CW) }
            caminho.op(corte, Path.Op.DIFFERENCE)
            c.drawPath(caminho, p)
            return
        }
        c.drawCircle(x, y, r * 0.52f, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = r * 0.12f; p.strokeCap = Paint.Cap.ROUND
        for (i in 0 until 8) {
            val a = i * PI / 4
            c.drawLine(
                x + cos(a).toFloat() * r * 0.74f, y + sin(a).toFloat() * r * 0.74f,
                x + cos(a).toFloat() * r * 0.96f, y + sin(a).toFloat() * r * 0.96f, p
            )
        }
        p.style = Paint.Style.FILL
    }

    fun nuvem(c: Canvas, x: Float, y: Float, r: Float, cor: Int) {
        caminho.rewind()
        caminho.addCircle(x - r * 0.5f, y + r * 0.12f, r * 0.36f, Path.Direction.CW)
        caminho.addCircle(x - r * 0.08f, y - r * 0.18f, r * 0.5f, Path.Direction.CW)
        caminho.addCircle(x + r * 0.48f, y + r * 0.06f, r * 0.42f, Path.Direction.CW)
        caminho.addRoundRect(x - r * 0.86f, y - r * 0.02f, x + r * 0.9f, y + r * 0.48f, r * 0.25f, r * 0.25f, Path.Direction.CW)
        p.style = Paint.Style.FILL
        p.color = cor
        c.drawPath(caminho, p)
    }

    private fun raio(c: Canvas, x: Float, y: Float, r: Float, cor: Int) {
        caminho.rewind()
        caminho.moveTo(x + r * 0.15f, y); caminho.lineTo(x - r * 0.3f, y + r * 0.62f); caminho.lineTo(x, y + r * 0.62f)
        caminho.lineTo(x - r * 0.12f, y + r * 1.15f); caminho.lineTo(x + r * 0.38f, y + r * 0.42f); caminho.lineTo(x + r * 0.06f, y + r * 0.42f)
        caminho.close()
        p.color = cor
        c.drawPath(caminho, p)
    }

    /** Seta "<" ou ">" dentro de um circulo translucido, como no Echo Show. */
    fun seta(c: Canvas, x: Float, y: Float, r: Float, direita: Boolean, fundo: Int, cor: Int) {
        p.style = Paint.Style.FILL; p.color = fundo
        c.drawCircle(x, y, r, p)
        val s = if (direita) 1 else -1
        p.style = Paint.Style.STROKE; p.color = cor; p.strokeWidth = r * 0.11f; p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND
        caminho.rewind()
        caminho.moveTo(x - s * r * 0.16f, y - r * 0.34f); caminho.lineTo(x + s * r * 0.2f, y); caminho.lineTo(x - s * r * 0.16f, y + r * 0.34f)
        c.drawPath(caminho, p)
        p.style = Paint.Style.FILL
    }

    fun tocar(c: Canvas, x: Float, y: Float, r: Float, cor: Int) {
        caminho.rewind()
        caminho.moveTo(x - r * 0.42f, y - r * 0.6f); caminho.lineTo(x + r * 0.66f, y); caminho.lineTo(x - r * 0.42f, y + r * 0.6f); caminho.close()
        p.style = Paint.Style.FILL_AND_STROKE; p.strokeJoin = Paint.Join.ROUND; p.strokeWidth = r * 0.14f; p.color = cor
        c.drawPath(caminho, p)
        p.style = Paint.Style.FILL
    }

    fun pausar(c: Canvas, x: Float, y: Float, r: Float, cor: Int) {
        p.style = Paint.Style.FILL; p.color = cor
        c.drawRoundRect(x - r * 0.44f, y - r * 0.58f, x - r * 0.14f, y + r * 0.58f, r * 0.1f, r * 0.1f, p)
        c.drawRoundRect(x + r * 0.14f, y - r * 0.58f, x + r * 0.44f, y + r * 0.58f, r * 0.1f, r * 0.1f, p)
    }

    fun pular(c: Canvas, x: Float, y: Float, r: Float, direita: Boolean, cor: Int) {
        val s = if (direita) 1 else -1
        p.style = Paint.Style.FILL_AND_STROKE; p.strokeJoin = Paint.Join.ROUND; p.strokeWidth = r * 0.12f; p.color = cor
        for (d in floatArrayOf(-0.62f, 0.06f)) {
            caminho.rewind()
            caminho.moveTo(x + s * r * d, y - r * 0.5f); caminho.lineTo(x + s * r * (d + 0.62f), y); caminho.lineTo(x + s * r * d, y + r * 0.5f)
            caminho.close()
            c.drawPath(caminho, p)
        }
        p.style = Paint.Style.FILL
    }
}
