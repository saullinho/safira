package br.com.safira.musica

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import br.com.safira.MainActivity
import br.com.safira.dados.Clipe
import br.com.safira.dados.Rede
import java.net.URL

class Faixa(
    val titulo: String, val artista: String, val capa: Bitmap?, val duracao: Long,
    val tocando: Boolean, private val posicaoBase: Long, private val em: Long, private val ritmo: Float
) {
    fun posicao(): Long {
        val p = if (tocando) posicaoBase + ((SystemClock.elapsedRealtime() - em) * ritmo).toLong() else posicaoBase
        return if (duracao > 0) p.coerceIn(0, duracao) else p.coerceAtLeast(0)
    }
}

/** Controla o Spotify (ou outro tocador) pela sessao de midia do Android, e toca as musicas do jw.org. */
class Musica(private val ctx: Context, private val mudou: (Faixa?) -> Unit, falhouJw: () -> Unit) {
    private val som = ctx.getSystemService(AudioManager::class.java)
    private val gerente = ctx.getSystemService(MediaSessionManager::class.java)
    private val eu = ComponentName(ctx, AcessoMusica::class.java)
    private val h = Handler(Looper.getMainLooper())
    private var controle: MediaController? = null
    private var ligado = false
    private var capaDe: String? = null
    private var capa: Bitmap? = null

    /** Enquanto uma lista do jw.org estiver aberta, os botoes e os pedidos sao com ela. */
    private val jw: TocadorJw = TocadorJw({ avisar() }) { fecharJw(); falhouJw() }
    private var jwEspera = false
    private val focoJw = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
        .setOnAudioFocusChangeListener({
            when (it) {
                // Outro app comecou a tocar.
                AudioManager.AUDIOFOCUS_LOSS -> fecharJw()
                // Um alarme, uma ligacao...: espera acabar.
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> if (jw.tocando) { jwEspera = true; jw.pausar() }
                AudioManager.AUDIOFOCUS_GAIN -> if (jwEspera) { jwEspera = false; jw.continuar() }
            }
        }, h).build()

    val permitida: Boolean
        get() = Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners")
            ?.split(':')?.any { ComponentName.unflattenFromString(it)?.packageName == ctx.packageName } == true

    val spotifyInstalado get() = ctx.packageManager.getLaunchIntentForPackage(SPOTIFY) != null

    private val lista = MediaSessionManager.OnActiveSessionsChangedListener { escolher(it) }

    private val retorno = object : MediaController.Callback() {
        override fun onMetadataChanged(m: MediaMetadata?) = avisar()
        override fun onPlaybackStateChanged(s: PlaybackState?) { escolher(sessoes()); avisar() }
        override fun onSessionDestroyed() = escolher(sessoes())
    }

    fun ligar() {
        if (ligado || !permitida) return
        try {
            gerente.addOnActiveSessionsChangedListener(lista, eu, h)
            ligado = true
            escolher(sessoes())
        } catch (e: SecurityException) {
            Log.w("Safira", "sem acesso a musica: $e")
        }
    }

    fun desligar() {
        fecharJw()
        if (!ligado) return
        gerente.removeOnActiveSessionsChangedListener(lista)
        controle?.unregisterCallback(retorno)
        controle = null
        ligado = false
    }

    private fun sessoes(): List<MediaController> =
        try { gerente.getActiveSessions(eu) } catch (e: SecurityException) { emptyList() }

    private fun MediaController.toca() = when (playbackState?.state) {
        PlaybackState.STATE_PLAYING, PlaybackState.STATE_BUFFERING -> true
        else -> false
    }

    /** Fica com quem esta tocando; se ninguem toca, com o Spotify. */
    private fun escolher(todas: List<MediaController>?) {
        val l = (todas ?: emptyList()).filter { it.packageName != ctx.packageName }
        val novo = l.firstOrNull { it.toca() }
            ?: l.firstOrNull { it.packageName == SPOTIFY }
            ?: l.firstOrNull { it.sessionToken == controle?.sessionToken }
        if (novo?.sessionToken == controle?.sessionToken) return
        controle?.unregisterCallback(retorno)
        controle = novo
        novo?.registerCallback(retorno, h)
        avisar()
    }

    private fun avisar() = mudou(faixa())

    fun faixa(): Faixa? {
        jw.clipe?.let {
            if (it.capa != null) buscarCapa(it.capa)
            return Faixa(it.titulo, JW, capa.takeIf { _ -> capaDe == it.capa }, it.duracao, jw.tocando, jw.posicao, SystemClock.elapsedRealtime(), if (jw.pronto) 1f else 0f)
        }
        val c = controle ?: return null
        val m = c.metadata ?: return null
        val s = c.playbackState
        val titulo = m.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: m.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE) ?: return null
        val artista = m.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: m.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE) ?: ""
        val imagem = m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: m.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: m.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        if (imagem == null) enderecoDaCapa(m)?.let { buscarCapa(it) }
        return Faixa(
            titulo, artista, imagem ?: capa.takeIf { capaDe == enderecoDaCapa(m) },
            m.getLong(MediaMetadata.METADATA_KEY_DURATION), c.toca(),
            s?.position ?: 0, s?.lastPositionUpdateTime ?: SystemClock.elapsedRealtime(), s?.playbackSpeed ?: 1f
        )
    }

    private fun enderecoDaCapa(m: MediaMetadata) = m.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI)
        ?: m.getString(MediaMetadata.METADATA_KEY_ART_URI) ?: m.getString(MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI)

    /** O jw.org e alguns apps mandam so o endereco da capa, e nao a imagem. */
    private fun buscarCapa(e: String) {
        if (e == capaDe) return
        capaDe = e
        capa = null
        baixarCapa(e, 4)
    }

    /** Quando a musica acabou de trocar, o Spotify as vezes ainda nao tem a imagem: tenta de novo. */
    private fun baixarCapa(e: String, vezes: Int) {
        // No cartao ela aparece pequena: nao precisa ocupar memoria no tamanho original.
        val pequena = BitmapFactory.Options().apply { inSampleSize = 4 }
        Rede.fora({
            if (e.startsWith("https://")) URL(e).openStream().use { BitmapFactory.decodeStream(it, null, if (jw.aberto) pequena else null) }
            else ctx.contentResolver.openInputStream(Uri.parse(e))?.use { BitmapFactory.decodeStream(it) }
        }) {
            if (e != capaDe) return@fora
            if (it != null) { capa = it; avisar() } else if (vezes > 1) h.postDelayed({ if (e == capaDe) baixarCapa(e, vezes - 1) }, 2500)
        }
    }

    /** O Spotify avisa pela sessao quando nao ha conta conectada ("Faça login para usar o Spotify."). */
    fun recadoDoSpotify(): String? = sessoes().firstOrNull { it.packageName == SPOTIFY }?.playbackState
        ?.takeIf { it.state == PlaybackState.STATE_ERROR }?.errorMessage?.toString()

    val tocando get() = if (jw.aberto) jw.tocando else controle?.toca() == true
    val temSessao get() = jw.aberto || controle != null

    fun pausar() { if (jw.aberto) { jwEspera = false; jw.pausar() } else controle?.transportControls?.pause() }
    fun continuar() { if (jw.aberto) { som.requestAudioFocus(focoJw); jw.continuar() } else controle?.transportControls?.play() }
    fun alternar() { if (tocando) pausar() else continuar() }
    fun proxima() { if (jw.aberto) jw.proximo() else controle?.transportControls?.skipToNext() }
    fun anterior() { if (jw.aberto) jw.anterior() else controle?.transportControls?.skipToPrevious() }

    fun tocarJw(clipes: List<Clipe>, primeiro: Clipe?) {
        pausar()
        jwEspera = false
        som.requestAudioFocus(focoJw)
        jw.abrir(clipes, primeiro)
    }

    fun fecharJw() {
        if (!jw.aberto) return
        jw.fechar()
        som.abandonAudioFocusRequest(focoJw)
        avisar()
    }

    /** O Android abaixa sozinho o som dos outros apps enquanto a Safira fala, mas nao o dela mesma. */
    fun abaixarJw(sim: Boolean) = jw.abaixar(sim)

    /**
     * Continua a ultima musica ou playlist da conta do Spotify que esta no tablet: pela sessao,
     * se ele estiver aberto; senao abre o Spotify, manda tocar e volta para ca.
     */
    fun tocarSpotify(pronto: (Boolean) -> Unit) {
        fecharJw()
        val c = sessoes().firstOrNull { it.packageName == SPOTIFY } ?: return abrirETocar(pronto)
        c.transportControls.play()
        esperar(4_000) { if (it) pronto(true) else if (recadoDoSpotify() != null) pronto(false) else abrirETocar(pronto) }
    }

    private fun abrirETocar(pronto: (Boolean) -> Unit) {
        val i = ctx.packageManager.getLaunchIntentForPackage(SPOTIFY) ?: return pronto(false)
        ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        var voltas = 0
        esperar(18_000, cada = {
            // Assim que o Spotify abrir a sessao manda tocar, e insiste: o primeiro pedido pode chegar cedo demais.
            sessoes().firstOrNull { it.packageName == SPOTIFY }?.let { if (voltas++ % 8 == 0) it.transportControls.play() }
        }) { voltar(); pronto(it) }
    }

    /** Toca uma faixa pelo endereco ("spotify:track:...") e volta para ca. */
    fun tocarEndereco(endereco: String, pronto: (Boolean) -> Unit) {
        fecharJw()
        val antes = faixa()?.titulo
        try {
            ctx.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("$endereco:play")).setPackage(SPOTIFY).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: ActivityNotFoundException) { return pronto(false) }
        val inicio = SystemClock.elapsedRealtime()
        fun ver() {
            val passou = SystemClock.elapsedRealtime() - inicio
            val s = sessoes().firstOrNull { it.packageName == SPOTIFY && it.toca() }
            val mudouDeMusica = s?.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE).let { it != null && it != antes }
            when {
                mudouDeMusica || s != null && passou > 7_000 -> { voltar(); pronto(true) }
                passou > 16_000 -> { voltar(); pronto(false) }
                else -> h.postDelayed(::ver, 300)
            }
        }
        h.postDelayed(::ver, 1_000)
    }

    /** Abre a busca do Spotify para a pessoa escolher. */
    fun abrirBusca(oQue: String) {
        fecharJw()
        try {
            ctx.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("spotify:search:" + Uri.encode(oQue))).setPackage(SPOTIFY).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: ActivityNotFoundException) { Log.w("Safira", "busca do Spotify: $e") }
    }

    private fun voltar() {
        h.postDelayed({
            ctx.startActivity(
                Intent(ctx, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            )
        }, 700)
    }

    private fun esperar(prazo: Long, cada: () -> Unit = {}, fim: (Boolean) -> Unit) {
        val inicio = SystemClock.elapsedRealtime()
        val limite = inicio + prazo
        fun ver() {
            cada()
            val toca = sessoes().any { it.packageName == SPOTIFY && it.playbackState?.state == PlaybackState.STATE_PLAYING }
            when {
                toca -> fim(true)
                SystemClock.elapsedRealtime() > limite -> fim(false)
                // O recado de erro pode ser velho: so vale se continuar depois do pedido.
                recadoDoSpotify() != null && SystemClock.elapsedRealtime() > inicio + 2_000 -> fim(false)
                else -> h.postDelayed(::ver, 300)
            }
        }
        h.postDelayed(::ver, 300)
    }

    companion object {
        const val SPOTIFY = "com.spotify.music"
        const val JW = "jw.org"
    }
}
