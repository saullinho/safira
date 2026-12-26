package br.com.safira.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import br.com.safira.Tema
import br.com.safira.dados.Foto
import br.com.safira.dados.Fotos
import br.com.safira.dados.Previsao
import kotlin.math.max

/** Tela 3: fotos de paisagens e animais. A hora, a data e o tempo trocam de lado a cada foto. */
class TelaFotos(ctx: Context) : FrameLayout(ctx) {
    private val fotos = Fotos(ctx)
    private val imagem = Imagem(ctx)
    private val frente = Frente(ctx)
    private var guardada: Pair<Bitmap, Foto>? = null
    private var buscando = false
    private var querTrocar = false

    init { addView(imagem); addView(frente) }

    /** Deixa a proxima foto pronta antes da hora. */
    fun preparar() {
        if (guardada != null || buscando) return
        buscando = true
        fotos.proxima(max(width, 1280)) { b, f ->
            buscando = false
            // Se falhou, so tenta de novo na proxima volta do looping.
            if (b != null && f != null) {
                guardada = b to f
                if (querTrocar) { querTrocar = false; trocar() }
            }
        }
    }

    fun trocar() {
        val g = guardada
        if (g == null) { querTrocar = true; preparar(); return }
        guardada = null
        imagem.mostrar(g.first)
        frente.trocar(g.second.credito)
        preparar()
    }

    val temFoto get() = imagem.tem || guardada != null

    fun previsao(p: Previsao?) { frente.previsao = p; frente.invalidate() }
    fun ligar(sim: Boolean) { imagem.ligar(sim); frente.ligar(sim) }

    private class Imagem(ctx: Context) : View(ctx) {
        private var atual: Bitmap? = null
        private var velha: Bitmap? = null
        private var desde = 0L
        private var desdeVelha = 0L
        private var ligada = false
        private val p = Paint(Paint.FILTER_BITMAP_FLAG)
        private val m = Matrix()
        val tem get() = atual != null

        fun mostrar(b: Bitmap) {
            velha = atual; desdeVelha = desde
            atual = b; desde = SystemClock.uptimeMillis()
            invalidate()
        }

        fun ligar(sim: Boolean) { ligada = sim; if (sim) invalidate() }

        override fun onDraw(c: Canvas) {
            c.drawColor(0xFF000000.toInt())
            val agora = SystemClock.uptimeMillis()
            val troca = ((agora - desde) / 900f).coerceIn(0f, 1f)
            if (troca < 1f) velha?.let { desenhar(c, it, desdeVelha, agora, 255) } else velha = null
            atual?.let { desenhar(c, it, desde, agora, if (velha == null) 255 else (troca * 255).toInt()) }
            // Movimento lento: 25 quadros por segundo bastam e poupam o processador.
            if (ligada && isShown) if (troca < 1f) postInvalidateOnAnimation() else postInvalidateDelayed(40)
        }

        private fun desenhar(c: Canvas, b: Bitmap, inicio: Long, agora: Long, alfa: Int) {
            val zoom = 1f + ((agora - inicio) / 14_000f).coerceAtMost(1.6f) * 0.05f
            val k = max(width.toFloat() / b.width, height.toFloat() / b.height) * zoom
            m.setScale(k, k)
            m.postTranslate((width - b.width * k) / 2, (height - b.height * k) / 2)
            p.alpha = alfa
            c.drawBitmap(b, m, p)
        }
    }

    private class Frente(ctx: Context) : Quadro(ctx) {
        var previsao: Previsao? = null
        private var credito = ""
        private var naDireita = true
        private var ligada = false
        private val sombra = Paint()
        private val tique = object : Runnable {
            override fun run() { if (ligada) { invalidate(); postDelayed(this, 60_000 - System.currentTimeMillis() % 60_000) } }
        }

        fun ligar(sim: Boolean) { ligada = sim; removeCallbacks(tique); if (sim) tique.run() }

        /** Some, muda de lado e volta junto com a foto nova. */
        fun trocar(novo: String) {
            Animar.mover(this, 350).alpha(0f).withEndAction {
                credito = novo
                naDireita = !naDireita
                invalidate()
                Animar.mover(this, 450).alpha(1f)
            }
        }

        override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
            super.onSizeChanged(w, h, ow, oh)
            sombra.shader = LinearGradient(0f, h * 0.42f, 0f, h.toFloat(), 0, 0xB8000000.toInt(), Shader.TileMode.CLAMP)
        }

        override fun onDraw(c: Canvas) {
            c.drawRect(0f, height * 0.42f, width.toFloat(), height.toFloat(), sombra)
            val branco = 0xFFFFFFFF.toInt()
            val lado = if (naDireita) Paint.Align.RIGHT else Paint.Align.LEFT
            val outro = if (naDireita) Paint.Align.LEFT else Paint.Align.RIGHT
            val fim = width / e
            fun x(margem: Float) = if (naDireita) fim - margem else margem
            previsao?.let {
                val larg = c.escrever("${it.agora}°", if (naDireita) fim - 48 else 116f, 466f, 42f, branco, alinhar = lado, sombra = true)
                val icone = if (naDireita) fim - 48 - larg - 42 else 74f
                Icones.clima(c, it.codigo, it.deDia, icone * e, 452 * e, 28 * e, branco, 0xFFFFD25E.toInt(), 0xFF9BD4FF.toInt())
            }
            c.escrever(Datas.media(), x(48f), 526f, 25f, branco, Tema.negrito, lado, sombra = true)
            c.escrever(Datas.hora(), x(40f), 652f, 138f, branco, Tema.fina, lado, sombra = true)
            // O credito fica do outro lado, acima do cartao da musica e dos botoes.
            c.escrever(credito, if (naDireita) 48f else fim - 48, 690f, 15f, 0xCCFFFFFF.toInt(), alinhar = outro, ate = 700f, sombra = true)
        }
    }
}
