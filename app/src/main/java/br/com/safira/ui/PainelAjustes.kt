package br.com.safira.ui

import android.app.AlertDialog
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import br.com.safira.Ajustes
import br.com.safira.MainActivity
import br.com.safira.Tema

/** Ajustes. Tudo que se toca fica abaixo do topo da tela, onde o toque deste tablet nao funciona. */
class PainelAjustes(private val a: MainActivity) : FrameLayout(a) {
    private val titulo = texto("", 30f, true)
    private val linhas = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
    private val rolagem = ScrollView(a).apply { addView(linhas); isVerticalScrollBarEnabled = false }
    private val fechar = texto("fechar", 24f, true)
    private val e = a.escala
    val aberto get() = visibility == VISIBLE

    init {
        visibility = GONE
        isClickable = true
        addView(titulo); addView(rolagem); addView(fechar)
        fechar.setOnClickListener { esconder() }
        fechar.gravity = Gravity.CENTER
    }

    private fun px(v: Float) = (v * e).toInt()

    private fun texto(t: String, tam: Float, forte: Boolean = false) = TextView(a).apply {
        text = t
        typeface = if (forte) Tema.negrito else Tema.mono
        setTextSize(TypedValue.COMPLEX_UNIT_PX, tam * a.escala)
    }

    fun mostrar() {
        montar()
        visibility = VISIBLE
        alpha = 0f
        Animar.mover(this, 220).alpha(1f)
    }

    fun esconder() {
        Animar.mover(this, 180).alpha(0f).withEndAction { visibility = GONE; a.ajustesFechados() }
    }

    fun montar() {
        val cor = Tema.cores
        setBackgroundColor(cor.fundo)
        titulo.text = "Safira · ajustes"
        titulo.setTextColor(cor.azul)
        titulo.layoutParams = LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { leftMargin = px(46f); topMargin = px(120f) }
        rolagem.layoutParams = LayoutParams(MATCH_PARENT, px(470f)).apply { topMargin = px(210f) }
        fechar.layoutParams = LayoutParams(px(190f), px(66f), Gravity.BOTTOM or Gravity.END).apply { rightMargin = px(46f); bottomMargin = px(22f) }
        fechar.setTextColor(cor.fundo)
        fechar.background = forma(cor.azul, 0)
        linhas.removeAllViews()

        opcoes("tema", listOf("escuro" to "escuro", "claro" to "claro", "auto" to "automático"), Ajustes.tema) {
            Ajustes.tema = it; a.aplicarTema(); montar()
        }
        opcoes("tempo em cada tela", listOf("10" to "10 s", "20" to "20 s", "40" to "40 s", "60" to "1 min"), Ajustes.segundos.toString()) {
            Ajustes.segundos = it.toInt(); montar()
        }
        opcoes("escutar \"Safira\"", listOf("sim" to "ligado", "nao" to "desligado"), if (Ajustes.escuta) "sim" else "nao") {
            Ajustes.escuta = it == "sim"; a.escutaMudou(); montar()
        }
        opcoes("voz da Safira", Ajustes.VOZES.mapIndexed { i, v -> "$i" to v.nome }, Ajustes.voz.toString()) {
            Ajustes.voz = it.toInt(); montar(); a.provarVoz()
        }
        val cidade = a.previsao?.lugar?.nome ?: "não encontrada"
        linha("cidade: $cidade", if (Ajustes.cidade.isEmpty()) "achada pela localização do tablet" else "escolhida por você") { l ->
            l.addView(botao("trocar") { perguntar("Qual é a cidade?", Ajustes.cidade, false) { Ajustes.cidade = it; a.cidadeMudou(); montar() } })
            if (Ajustes.cidade.isNotEmpty()) l.addView(botao("usar localização") { Ajustes.cidade = ""; a.cidadeMudou(); montar() })
        }
        linha("Spotify", if (a.musica.permitida) "conectado ao app deste tablet" else "falta permitir o acesso à música que está tocando") { l ->
            if (!a.musica.permitida) l.addView(botao("permitir") { a.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) })
        }
        linha(
            "inteligência artificial (Gemini)",
            if (Ajustes.temChave) "ligada, no plano grátis: as perguntas e o que eu não entendo sozinha vão para o Google, que pode usar isso para melhorar os produtos dele"
            else "opcional e grátis: precisa de uma chave de aistudio.google.com/apikey. Sem ela, respondo com a Wikipédia"
        ) { l ->
            l.addView(botao(if (Ajustes.temChave) "trocar chave" else "colocar chave") {
                perguntar("Chave do Gemini", "", true) { if (it.isNotBlank()) { Ajustes.chaveIA = it; montar(); a.provarIA() } }
            })
            if (Ajustes.temChave) l.addView(botao("apagar") { Ajustes.chaveIA = null; montar() })
        }
        linhas.addView(texto(
            "Voz: Vosk (sem internet) e Google. Respostas: Gemini e Wikipédia. Tempo: Open-Meteo. Fotos: Wikimedia Commons. Clipes: jw.org. Letra: JetBrains Mono.\n" +
                "A Safira só escuta com este app aberto na tela. O som não é guardado; só o pedido que ela não entende sozinha vai para o Google.", 18f
        ).apply { setTextColor(cor.fraco); setPadding(px(46f), px(18f), px(46f), px(30f)) })
    }

    private fun forma(cor: Int, borda: Int) = GradientDrawable().apply {
        cornerRadius = 16 * e; setColor(cor); if (borda != 0) setStroke(px(2f), borda)
    }

    private fun linha(nome: String, detalhe: String?, direita: (LinearLayout) -> Unit) {
        val cor = Tema.cores
        val l = LinearLayout(a).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(px(46f), px(12f), px(46f), px(12f)) }
        val textos = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        textos.addView(texto(nome, 25f).apply { setTextColor(cor.texto) })
        if (detalhe != null) textos.addView(texto(detalhe, 18f).apply { setTextColor(cor.fraco) })
        l.addView(textos, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        direita(l)
        linhas.addView(l)
    }

    private fun opcoes(nome: String, lista: List<Pair<String, String>>, atual: String, escolheu: (String) -> Unit) =
        linha(nome, null) { l -> lista.forEach { (v, t) -> l.addView(botao(t, v == atual) { escolheu(v) }) } }

    private fun botao(t: String, ligado: Boolean = false, f: () -> Unit) = texto(t, 23f, ligado).apply {
        val cor = Tema.cores
        gravity = Gravity.CENTER
        setTextColor(if (ligado) cor.fundo else cor.texto)
        background = forma(if (ligado) cor.azul else 0, if (ligado) 0 else cor.contorno)
        setPadding(px(24f), 0, px(24f), 0)
        layoutParams = LinearLayout.LayoutParams(WRAP_CONTENT, px(62f)).apply { leftMargin = px(14f) }
        setOnClickListener { f() }
    }

    private fun perguntar(titulo: String, inicial: String, segredo: Boolean, pronto: (String) -> Unit) {
        val campo = EditText(a).apply {
            setText(inicial)
            isSingleLine = true
            inputType = if (segredo) InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            else InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            backgroundTintList = ColorStateList.valueOf(Tema.cores.azul)
        }
        val margem = FrameLayout(a).apply { setPadding(px(22f), px(8f), px(22f), 0); addView(campo) }
        val tema = if (Tema.cores.escuro) android.R.style.Theme_Material_Dialog_Alert else android.R.style.Theme_Material_Light_Dialog_Alert
        val d = AlertDialog.Builder(a, tema).setTitle(titulo).setView(margem)
            .setPositiveButton("salvar") { _, _ -> pronto(campo.text.toString().trim()) }
            .setNegativeButton("cancelar", null)
            .setNeutralButton("colar", null).create()
        campo.setOnEditorActionListener { _, _, _ -> pronto(campo.text.toString().trim()); d.dismiss(); true }
        d.window!!.apply {
            // Entre a faixa de cima (sem toque) e o teclado.
            setGravity(Gravity.TOP)
            attributes = attributes.apply { y = px(150f) }
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
        }
        // O teclado ficaria aberto por cima dos ajustes.
        d.setOnDismissListener { postDelayed({ a.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(windowToken, 0) }, 120) }
        d.show()
        for (b in listOf(AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_NEUTRAL)) d.getButton(b).setTextColor(Tema.cores.azul)
        d.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
            val c = a.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            c.primaryClip?.getItemAt(0)?.coerceToText(a)?.let { campo.setText(it.toString().trim()) }
        }
        campo.requestFocus()
    }
}
