package br.com.safira

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.widget.FrameLayout
import br.com.safira.cerebro.Avisos
import br.com.safira.cerebro.Safira
import br.com.safira.dados.Clima
import br.com.safira.dados.Localizacao
import br.com.safira.dados.Lugar
import br.com.safira.dados.Previsao
import br.com.safira.dados.Rede
import br.com.safira.musica.Musica
import br.com.safira.ui.BarraView
import br.com.safira.ui.CartaoMusicaView
import br.com.safira.ui.Carrossel
import br.com.safira.ui.PainelAjustes
import br.com.safira.ui.PainelAviso
import br.com.safira.ui.PainelVideo
import br.com.safira.ui.PainelVoz
import br.com.safira.ui.TelaClima
import br.com.safira.ui.TelaFotos
import br.com.safira.ui.TelaRelogio
import br.com.safira.ui.escala
import br.com.safira.voz.Sons

/** Monta as telas e cuida do looping: relogio, previsao do tempo, fotos, e de volta. */
class MainActivity : Activity() {
    private val h = Handler(Looper.getMainLooper())
    private lateinit var relogio: TelaRelogio
    private lateinit var clima: TelaClima
    private lateinit var fotos: TelaFotos
    private lateinit var telas: Carrossel
    private lateinit var cartao: CartaoMusicaView
    private lateinit var barra: BarraView
    private lateinit var ajustes: PainelAjustes
    private lateinit var aviso: PainelAviso
    lateinit var voz: PainelVoz; private set
    lateinit var video: PainelVideo; private set
    lateinit var musica: Musica; private set
    private lateinit var safira: Safira

    var previsao: Previsao? = null; private set
    private var lugar: Lugar? = null
    private var lugarVistoEm = 0L
    private var buscandoClima = false
    private var vezClima = 0
    private var fotosVistas = 0
    private var naFrente = false

    private val som by lazy { getSystemService(AudioManager::class.java) }
    /** Enquanto o alarme toca a musica fica em pausa, e depois continua sozinha. */
    private val focoAlarme = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()).setOnAudioFocusChangeListener {}.build()

    val podeOuvir get() = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    val avisoTocando get() = aviso.aviso
    val avisoAberto get() = avisoTocando != null

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (android.os.Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }

        relogio = TelaRelogio(this)
        clima = TelaClima(this)
        fotos = TelaFotos(this)
        telas = Carrossel(this, listOf(relogio, clima, fotos), { trocouTela(it) }, { safira.tocarNaTela(); barra.aparecer() }, { passar(it) })
        cartao = CartaoMusicaView(this) { acaoMusica(it) }
        barra = BarraView(this) { acaoBarra(it) }
        voz = PainelVoz(this)
        val clipeFalhou = { voz.abrir(); voz.responder("Não consegui tocar o clipe. Confira a internet do tablet."); h.postDelayed({ voz.fechar() }, 5000); Unit }
        video = PainelVideo(this, { proximaTroca() }, clipeFalhou)
        aviso = PainelAviso(this) { pararAviso() }
        ajustes = PainelAjustes(this)
        musica = Musica(this, { f -> cartao.musica(f) }, clipeFalhou)
        safira = Safira(this)

        setContentView(FrameLayout(this).apply {
            val altura = (96 * escala).toInt()
            addView(telas, MATCH_PARENT, MATCH_PARENT)
            addView(cartao, FrameLayout.LayoutParams((500 * escala).toInt(), (74 * escala).toInt(), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = (12 * escala).toInt() })
            addView(barra, FrameLayout.LayoutParams(MATCH_PARENT, altura, Gravity.BOTTOM))
            addView(video, MATCH_PARENT, MATCH_PARENT)
            addView(ajustes, MATCH_PARENT, MATCH_PARENT)
            addView(aviso, MATCH_PARENT, MATCH_PARENT)
            addView(voz, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM))
        })

        previsaoChegou(Clima.guardada())
        // Cidade escolhida a mao e procurada de novo pelo nome; a automatica parte da ultima conhecida.
        if (Ajustes.cidade.isEmpty()) lugar = previsao?.lugar
        aplicarTema()
        barra.tela(0)
        receber(intent)
        Avisos.reprogramar(this)
        val faltam = arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.ACCESS_COARSE_LOCATION)
            .filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (faltam.isNotEmpty()) requestPermissions(faltam.toTypedArray(), 1)
    }

    override fun onRequestPermissionsResult(c: Int, p: Array<String>, r: IntArray) {
        if (naFrente && Ajustes.escuta) safira.ligar()
        cidadeMudou()
    }

    override fun onNewIntent(i: Intent) { super.onNewIntent(i); receber(i) }

    private fun receber(i: Intent) {
        val id = i.getIntExtra("aviso", 0)
        if (id != 0) {
            i.removeExtra("aviso")
            Avisos.tocou(this, id)?.let { ajustes.visibility = View.GONE; aviso.mostrar(it); som.requestAudioFocus(focoAlarme); Sons.alarme(true) }
            avisosMudaram()
            // Ninguem em casa: para sozinho depois de 10 minutos.
            h.removeCallbacks(silenciar)
            h.postDelayed(silenciar, 600_000)
        }
    }

    private val silenciar = Runnable { pararAviso() }

    override fun onResume() {
        super.onResume()
        naFrente = true
        cartao.ligar(true)
        telaCheia()
        musica.ligar()
        if (Ajustes.escuta) safira.ligar()
        trocouTela(telas.atual)
        minuto.run()
    }

    override fun onPause() {
        naFrente = false
        h.removeCallbacks(girar)
        h.removeCallbacks(minuto)
        // Fora da tela nada escuta nem anima: o tablet fica livre para o outro app.
        safira.desligar()
        relogio.ligar(false); clima.ligar(false); fotos.ligar(false); cartao.ligar(false)
        video.pausar()
        super.onPause()
    }

    override fun onDestroy() {
        safira.desligar()
        musica.desligar()
        Sons.alarme(false)
        super.onDestroy()
    }

    override fun onWindowFocusChanged(tem: Boolean) { super.onWindowFocusChanged(tem); if (tem) telaCheia() }

    @Suppress("DEPRECATION")
    private fun telaCheia() {
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
    }

    @SuppressLint("MissingSuperCall")
    override fun onBackPressed() {
        when {
            ajustes.aberto -> ajustes.esconder()
            video.aberto -> video.fechar()
            else -> moveTaskToBack(true)
        }
    }

    // ---- looping ----

    private val girar = Runnable {
        if (safira.ocupada || video.aberto || ajustes.aberto || avisoAberto) proximaTroca()
        else if (telas.atual == 2 && ++fotosVistas < 3) { fotos.trocar(); proximaTroca() }
        else telas.ir(depoisDe(telas.atual))
    }

    private fun depoisDe(i: Int): Int {
        val n = (i + 1) % 3
        // Sem internet na primeira vez ainda nao ha fotos: pula direto para o relogio.
        return if (n == 2 && !fotos.temFoto) { fotos.preparar(); 0 } else n
    }

    private fun proximaTroca(espera: Long = 0) {
        h.removeCallbacks(girar)
        val s = Ajustes.segundos * 1000L
        h.postDelayed(girar, if (espera > 0) espera else when (telas.atual) { 0 -> s; 1 -> s * 3 / 4; else -> s / 2 })
    }

    private fun trocouTela(i: Int) {
        relogio.ligar(i == 0 && naFrente)
        clima.ligar(i == 1 && naFrente)
        fotos.ligar(i == 2 && naFrente)
        if (i == 1) clima.previsao = previsao
        if (i == 2) { fotosVistas = 0; fotos.trocar() } else fotos.preparar()
        barra.tela(i)
        proximaTroca()
    }

    /** Dedo para o lado: troca de tela e espera mais um pouco nela. */
    private fun passar(sentido: Int) {
        telas.ir((telas.atual + sentido + 3) % 3, sentido)
        proximaTroca(maxOf(30_000L, Ajustes.segundos * 1000L))
    }

    fun mostrarTela(i: Int, p: Previsao? = null) {
        telas.ir(i)
        if (i == 1 && p != null) clima.previsao = p
        proximaTroca(maxOf(20_000L, Ajustes.segundos * 1000L))
    }

    private fun acaoBarra(qual: String) = when (qual) {
        "ajustes" -> abrirAjustes()
        "ouvir" -> safira.ouvirMais()
        "vai" -> { fotos.trocar(); proximaTroca(30_000) }
        else -> passar(-1)
    }

    private fun acaoMusica(qual: String) = when (qual) {
        "proxima" -> musica.proxima()
        "anterior" -> musica.anterior()
        else -> musica.alternar()
    }

    // ---- usado pela Safira e pelos ajustes ----

    fun ouvindo(sim: Boolean) { barra.ouvindo = sim }
    fun abrirAjustes() { video.fechar(); ajustes.mostrar() }
    fun ajustesFechados() { telaCheia(); proximaTroca() }
    fun avisosMudaram() = relogio.avisosMudaram()
    fun provarVoz() = safira.provarVoz()
    fun provarIA() = safira.provarIA()
    fun pararAviso() { h.removeCallbacks(silenciar); Sons.alarme(false); som.abandonAudioFocusRequest(focoAlarme); aviso.mostrar(null) }
    fun escutaMudou() { if (Ajustes.escuta) safira.ligar() else safira.desligar(); if (!Ajustes.escuta) ouvindo(false) }

    fun aplicarTema() {
        Tema.recalcular()
        relogio.tema(); clima.tema(); cartao.invalidate(); voz.tema(); barra.invalidate(); aviso.invalidate()
        if (ajustes.aberto) ajustes.montar()
    }

    private val minuto = object : Runnable {
        override fun run() {
            h.removeCallbacks(this)
            if (!naFrente) return
            if (Ajustes.tema == "auto" && Tema.recalcular()) aplicarTema()
            musica.ligar()
            val p = previsao
            if (p == null || System.currentTimeMillis() - p.buscada > 30 * 60_000) buscarClima {}
            h.postDelayed(this, if (previsao == null) 20_000 else 60_000)
        }
    }

    // ---- previsao do tempo ----

    private fun previsaoChegou(p: Previsao?) {
        if (p == null) return
        previsao = p
        clima.previsao = p
        fotos.previsao(p)
    }

    fun cidadeMudou() {
        lugar = null
        lugarVistoEm = 0
        vezClima++
        buscandoClima = false
        buscarClima { if (it != null && ajustes.aberto) ajustes.montar() }
    }

    fun motivoSemClima() = when {
        !Rede.online(this) -> "Estou sem internet para ver a previsão do tempo."
        lugar == null -> "Ainda não sei em que cidade estamos. Diga, por exemplo: Safira, previsão do tempo em Salvador."
        else -> "Não consegui buscar a previsão do tempo agora."
    }

    fun buscarClima(pronto: (Previsao?) -> Unit) {
        if (buscandoClima) return pronto(previsao)
        buscandoClima = true
        val vez = ++vezClima
        val fim = { p: Previsao? ->
            // Se a cidade mudou no meio do caminho, esta resposta ja nao serve para a tela.
            if (vez == vezClima) {
                buscandoClima = false
                previsaoChegou(p)
                if (previsao == null) clima.recado = if (Rede.online(this)) "não achei a cidade: escolha nos ajustes" else "sem internet para buscar a previsão"
            }
            pronto(p)
        }
        val seguir = { l: Lugar? ->
            val destino = l ?: lugar
            if (vez == vezClima) lugar = destino
            if (destino == null) fim(null) else Rede.fora({ Clima.buscarEGuardar(destino) }, fim)
        }
        val conhecido = lugar
        val agora = System.currentTimeMillis()
        when {
            Ajustes.cidade.isNotEmpty() -> if (conhecido != null) seguir(conhecido) else Rede.fora({ Localizacao.procurar(Ajustes.cidade) }, seguir)
            conhecido != null && agora - lugarVistoEm < 6 * 3600_000L -> seguir(conhecido)
            else -> Localizacao.descobrir(this) { if (it != null) lugarVistoEm = agora; seguir(it) }
        }
    }
}
