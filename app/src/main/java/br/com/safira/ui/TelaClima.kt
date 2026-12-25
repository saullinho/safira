package br.com.safira.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import br.com.safira.Tema
import br.com.safira.dados.Clima
import br.com.safira.dados.Previsao
import java.util.Calendar
import java.util.Random

/** Tela 2: previsao do tempo sobre um ceu desenhado, como no Echo Show. */
class TelaClima(ctx: Context) : Quadro(ctx) {
    var previsao: Previsao? = null
        set(v) { field = v; ceu = null; invalidate() }
    /** O que mostrar enquanto nao ha previsao. */
    var recado = "buscando a previsão do tempo..."
        set(v) { field = v; invalidate() }

    private var ceu: LinearGradient? = null
    private val pintaCeu = Paint(Paint.DITHER_FLAG)
    private val r = RectF()
    private var ligada = false
    private val sorte = Random(7)
    private val pontos = FloatArray(180) { sorte.nextFloat() }

    fun ligar(sim: Boolean) { ligada = sim; if (sim) invalidate() }
    fun tema() { ceu = null; invalidate() }

    private fun cores(p: Previsao?): IntArray {
        val fechado = p != null && p.codigo >= 3
        return if (Tema.cores.escuro) {
            if (fechado) intArrayOf(0xFF080B10.toInt(), 0xFF1B2732.toInt())
            else if (p?.deDia == false) intArrayOf(0xFF03070F.toInt(), 0xFF10304F.toInt())
            else intArrayOf(0xFF061523.toInt(), 0xFF17466E.toInt())
        } else if (p?.deDia == false) {
            intArrayOf(0xFF14284A.toInt(), 0xFF41618F.toInt())
        } else {
            if (fechado) intArrayOf(0xFF4C6377.toInt(), 0xFF8FA5B7.toInt()) else intArrayOf(0xFF2369B3.toInt(), 0xFF7DBDEB.toInt())
        }
    }

    override fun onDraw(c: Canvas) {
        val p = previsao
        val escuro = Tema.cores.escuro
        val g = ceu ?: cores(p).let { LinearGradient(0f, 0f, 0f, height.toFloat(), it[0], it[1], Shader.TileMode.CLAMP) }.also { ceu = it }
        pintaCeu.shader = g
        c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), pintaCeu)
        paisagem(c, p, escuro)

        val branco = 0xFFFFFFFF.toInt()
        val suave = 0xD9FFFFFF.toInt()
        val hoje = Calendar.getInstance()
        c.escrever("${Datas.dia(hoje)}, ${hoje.get(Calendar.DAY_OF_MONTH)} ${Datas.MESES[hoje.get(Calendar.MONTH)]} ${hoje.get(Calendar.YEAR)}".uppercase(), 46f, 72f, 25f, branco, Tema.negrito)
        if (p == null) {
            c.escrever(recado, 640f, 400f, 30f, branco, alinhar = Paint.Align.CENTER, ate = 1180f)
            return
        }
        c.escrever(p.lugar.nome + if (p.lugar.estado.isNotEmpty()) ", ${p.lugar.estado}" else "", 46f, 108f, 23f, suave)

        // Maxima | minima, como na referencia
        val h = p.dias.firstOrNull()
        val meio = width / e / 2
        c.escrever("${h?.max ?: p.agora}°", meio - 44, 372f, 190f, branco, Tema.negrito, Paint.Align.RIGHT)
        pincel.color = 0x99FFFFFF.toInt()
        c.drawRect((meio - 1.5f) * e, 232 * e, (meio + 1.5f) * e, 382 * e, pincel)
        c.escrever("${h?.min ?: p.agora}°", meio + 40, 372f, 190f, branco, Tema.fina)
        c.escrever("agora ${p.agora}° · ${Clima.descricao(p.codigo)} · sensação ${p.sensacao}° · umidade ${p.umidade}% · vento ${p.vento} km/h", meio, 444f, 23f, suave, alinhar = Paint.Align.CENTER, ate = 1190f)

        // Proximos dias
        r.set(46 * e, 486 * e, width - 46 * e, 668 * e)
        pincel.color = if (escuro) 0x59000000 else 0x33063A66
        c.drawRoundRect(r, 22 * e, 22 * e, pincel)
        val dias = p.dias.drop(1).take(6)
        val passo = (width / e - 92) / dias.size.coerceAtLeast(1)
        dias.forEachIndexed { i, d ->
            val x = 46 + passo * (i + 0.5f)
            c.escrever(if (i == 0) "amanhã" else Datas.curto(d.data), x, 528f, 22f, suave, alinhar = Paint.Align.CENTER)
            Icones.clima(c, d.codigo, true, x * e, 572 * e, 25 * e, branco, 0xFFFFD25E.toInt(), 0xFF9BD4FF.toInt())
            c.escrever("${d.max}° ${d.min}°", x, 626f, 24f, branco, Tema.negrito, Paint.Align.CENTER)
            c.escrever("chuva ${d.chuva}%", x, 654f, 17f, suave, alinhar = Paint.Align.CENTER)
        }
        if (ligada && isShown) postInvalidateDelayed(if (p.codigo >= 51) 40 else 66)
    }

    private fun paisagem(c: Canvas, p: Previsao?, escuro: Boolean) {
        val t = SystemClock.uptimeMillis() / 1000f
        val w = width.toFloat()
        val codigo = p?.codigo ?: 1
        val dia = p?.deDia ?: true
        if (!dia && codigo < 3) {
            for (i in 0 until 60) {
                pincel.color = ((60 + pontos[i * 3 + 2] * 150).toInt() shl 24) or 0xFFFFFF
                c.drawCircle(pontos[i * 3] * w, pontos[i * 3 + 1] * 460 * e, (0.7f + pontos[i * 3 + 2] * 1.3f) * e, pincel)
            }
        }
        if (codigo < 3) {
            val x = w - 190 * e
            val y = 170 * e
            for (i in 3 downTo 1) { pincel.color = if (dia) 0x14FFE08A else 0x0EFFFFFF; c.drawCircle(x, y, (74 + i * 34) * e, pincel) }
            if (dia) { pincel.color = 0xFFFFD25E.toInt(); c.drawCircle(x, y, 74 * e, pincel) }
            else Icones.astro(c, false, x, y, 84 * e, 0xFFE9EDF2.toInt())
        }
        if (codigo >= 1) {
            val cor = if (escuro) 0x2EFFFFFF else 0x59FFFFFF
            val n = if (codigo >= 3) 5 else 3
            for (i in 0 until n) {
                val tam = (110 + pontos[i] * 90) * e
                val vai = (pontos[i + 20] * (w + 4 * tam) + t * (5 + i * 2.2f) * e) % (w + 4 * tam) - 2 * tam
                Icones.nuvem(c, vai, (110 + pontos[i + 40] * 190) * e, tam, cor)
            }
        }
        if (codigo in 51..67 || codigo in 80..82 || codigo >= 95) {
            pincel.color = if (escuro) 0x55A9D4FF else 0x80EAF6FF.toInt()
            pincel.strokeWidth = 2 * e
            for (i in 0 until 60) {
                val y = (pontos[i * 3 + 1] + t * (0.7f + pontos[i * 3 + 2] * 0.5f)) % 1f * 700 * e
                val x = pontos[i * 3] * w
                c.drawLine(x, y, x - 4 * e, y + 22 * e, pincel)
            }
        }
    }
}
