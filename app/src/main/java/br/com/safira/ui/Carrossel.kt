package br.com.safira.ui

import android.annotation.SuppressLint
import android.content.Context
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import kotlin.math.abs

/** As tres telas em looping. Tambem troca com o dedo, para os lados. */
class Carrossel(
    ctx: Context, private val telas: List<View>,
    private val trocou: (Int) -> Unit, private val tocou: () -> Unit, private val passou: (Int) -> Unit
) : FrameLayout(ctx) {
    var atual = 0; private set
    private var x0 = 0f
    private var y0 = 0f
    private val folga = ViewConfiguration.get(ctx).scaledTouchSlop * 3

    init {
        telas.forEachIndexed { i, v ->
            v.visibility = if (i == 0) VISIBLE else INVISIBLE
            addView(v, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        }
    }

    fun ir(i: Int, sentido: Int = 1) {
        if (i == atual) return
        val sai = telas[atual]
        val entra = telas[i]
        atual = i
        telas.forEach { if (it !== sai && it !== entra) { it.animate().cancel(); it.visibility = INVISIBLE } }
        entra.visibility = VISIBLE
        entra.translationX = (width * sentido).toFloat()
        trocou(i)
        Animar.mover(entra, 560).translationX(0f)
        Animar.mover(sai, 560).translationX((-width * sentido).toFloat()).withEndAction {
            if (telas[atual] !== sai) sai.visibility = INVISIBLE
            sai.translationX = 0f
        }
    }

    override fun onInterceptTouchEvent(m: MotionEvent): Boolean {
        when (m.actionMasked) {
            MotionEvent.ACTION_DOWN -> { x0 = m.x; y0 = m.y }
            MotionEvent.ACTION_MOVE -> if (abs(m.x - x0) > folga && abs(m.x - x0) > abs(m.y - y0) * 1.5f) return true
        }
        return false
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(m: MotionEvent): Boolean {
        when (m.actionMasked) {
            MotionEvent.ACTION_DOWN -> { x0 = m.x; y0 = m.y }
            MotionEvent.ACTION_UP -> {
                val d = m.x - x0
                if (abs(d) > width * 0.08f && abs(d) > abs(m.y - y0)) passou(if (d < 0) 1 else -1)
                else if (abs(d) < folga && abs(m.y - y0) < folga) tocou()
            }
        }
        return true
    }
}
