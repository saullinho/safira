package br.com.safira.cerebro

import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import br.com.safira.Ajustes
import br.com.safira.MainActivity
import br.com.safira.dados.Clima
import br.com.safira.dados.Clipe
import br.com.safira.dados.ClipesJw
import br.com.safira.dados.ListaJw
import br.com.safira.dados.Localizacao
import br.com.safira.dados.MusicaPorNome
import br.com.safira.dados.Previsao
import br.com.safira.dados.Rede
import br.com.safira.dados.Saber
import br.com.safira.musica.Musica
import br.com.safira.musica.Volume
import br.com.safira.ui.Datas
import br.com.safira.voz.Ditado
import br.com.safira.voz.Fala
import br.com.safira.voz.Ouvido
import br.com.safira.voz.Sons
import org.json.JSONArray
import java.util.Calendar
import kotlin.math.roundToInt

/** Liga a escuta, o entendimento e as acoes. */
class Safira(private val a: MainActivity) : Ouvido.Eventos {
    private val h = Handler(Looper.getMainLooper())
    private val som = a.getSystemService(AudioManager::class.java)
    private val ditado = Ditado(a)
    private val ouvido = Ouvido(a, this)
    private val ouvirDeNovo = Runnable { ouvido.pausar(false) }
    private var pendente: Comando? = null
    private var ligada = false
    private var ditando = false
    private var vez = 0
    private val fechar = Runnable { terminar() }

    init {
        // A caixa Bluetooth toca com atraso: so volta a ouvir quando o som acabou mesmo.
        Fala.iniciar(a) { falando ->
            h.removeCallbacks(ouvirDeNovo)
            if (falando) ouvido.pausar(true) else h.postDelayed(ouvirDeNovo, 350)
        }
    }

    /** Entre ouvir "Safira" e acabar de responder. */
    var ocupada = false; private set

    private val foco = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    ).setOnAudioFocusChangeListener {}.build()

    fun ligar() {
        ligada = true
        escutar()
    }

    fun desligar() {
        ligada = false
        ditando = false
        ditado.parar()
        ouvido.desligar()
        Fala.calar()
        terminar()
    }

    /** Amostra da voz escolhida nos ajustes. */
    fun provarVoz() = Fala.falar("Oi! Eu sou a Safira. É assim que eu vou falar com você.")

    private fun escutar() {
        if (ligada && !ditando && a.podeOuvir) ouvido.ligar() else a.ouvindo(false)
    }

    // ---- o que o ouvido conta ----

    override fun pronto() = a.ouvindo(true)

    override fun falhou(motivo: String) {
        a.ouvindo(false)
        // Outro app pode estar com o microfone: tenta de novo daqui a pouco.
        h.postDelayed({ escutar() }, 8000)
    }

    override fun acordou() {
        repetiu = false
        comecar()
        Fala.aquecer()
        Sons.alarme(false)
        Sons.abrirCaixa()
        a.voz.ouvindo()
    }

    override fun nivel(v: Float) = a.voz.nivel(v)

    override fun parcial(texto: String) = a.voz.ouvindo(texto)

    override fun ouviu(texto: String, comando: Comando, duvida: Boolean) {
        if (pendente != null) return entenderTexto(texto)
        a.voz.pensando(texto)
        emDuvida = duvida
        executar(comando)
    }

    override val temAjuda get() = Ajustes.temChave && !Gemini.descansando && Rede.online(a) && !a.avisoAberto

    override fun pedirAjuda(wav: ByteArray) {
        a.voz.pensando("...")
        perguntarAIA({ it.ouvir(wav) }) { f -> if (f.pedido.isEmpty()) ouvido.semAjuda() else wikipedia(f.pedido, f.fala) }
    }

    private var repetiu = false
    private var emDuvida = false

    override fun naoEntendeu() {
        // Com o alarme tocando pode ter sido engano, e a pessoa perderia a hora: ele continua.
        if (a.avisoAberto) return terminar()
        // Uma vez por conversa: com a TV ligada ela ficaria perguntando sem parar.
        if (repetiu) return responder("Desculpa, não entendi.")
        repetiu = true
        responder("Não entendi. Pode repetir?") { ditar() }
    }

    override fun ninguemFalou() = terminar()

    // ---- conversa ----

    private fun comecar() {
        vez++
        emDuvida = false
        h.removeCallbacks(fechar)
        Fala.calar()
        ocupada = true
        a.video.abaixar(true)
        a.musica.abaixarJw(true)
        som.requestAudioFocus(foco)
    }

    private fun terminar() {
        h.removeCallbacks(fechar)
        ocupada = false
        pendente = null
        a.voz.fechar()
        a.video.abaixar(false)
        a.musica.abaixarJw(false)
        som.abandonAudioFocusRequest(foco)
        if (a.avisoAberto) Sons.alarme(true)
    }

    /** Botao do microfone: ouve um pedido sem precisar do nome. */
    fun ouvirMais() {
        repetiu = false
        comecar()
        Fala.aquecer()
        a.voz.ouvindo()
        if (a.podeOuvir) ouvirSemInternet() else responder("Preciso da permissão do microfone para te ouvir.")
    }

    /** Frases livres (nomes, lembretes) ou o que nao deu para entender: usa o reconhecedor do Google, mais lento e mais certeiro. */
    private fun ditar() {
        comecar()
        a.voz.ouvindo()
        if (!Rede.online(a) || !ditado.existe) return ouvirSemInternet()
        ditando = true
        ouvido.desligar()
        ditado.ouvir({ a.voz.ouvindo(it) }, { a.voz.nivel(it) }) { t, defeito ->
            ditando = false
            escutar()
            if (t != null) entenderTexto(t) else if (defeito) ouvirSemInternet() else terminar()
        }
    }

    private fun ouvirSemInternet() = Sons.escutando { if (ocupada) ouvido.ouvirPedido() }

    fun entenderTexto(t: String) {
        comecar()
        a.voz.pensando(t)
        val p = pendente
        pendente = null
        executar(if (p == null) Interprete.entender(t) else Interprete.completar(p, t))
    }

    /** Com o volume do tablet em zero ninguem ouviria nada: sobe um pouco, a nao ser que tenham pedido "sem som". */
    private fun garantirSom() {
        if (som.getStreamVolume(AudioManager.STREAM_MUSIC) == 0 && Ajustes.texto("mudo") == null) Volume.por(som, 40)
    }

    private fun responder(texto: String, falado: String = texto, depois: (() -> Unit)? = null) {
        garantirSom()
        a.voz.responder(texto)
        Fala.falar(falado.replace("°", " graus")) {
            a.voz.quieto()
            if (depois != null) depois() else h.postDelayed(fechar, 2600)
        }
    }

    /** Mostra sem falar, para nao atrapalhar a musica. */
    private fun mostrar(texto: String) {
        a.voz.responder(texto)
        h.removeCallbacks(fechar)
        h.postDelayed(fechar, 2600)
    }

    fun tocarNaTela() {
        if (Fala.falando || ocupada && !ditando) { Fala.calar(); terminar() }
    }

    // ---- acoes ----

    /** [daIA]: o comando veio pronto do Gemini, e nao da fala da pessoa. */
    private fun executar(c: Comando, daIA: Boolean = false) {
        // Com o alarme tocando, "pare" e "desligue o alarme" falam dele, e nao dos outros que estao marcados.
        // O toque pode ter coberto o comeco do pedido: so "...o alarme" tambem vale.
        if (a.avisoAberto && (c is Comando.Parar || c is Comando.Pausar || c is Comando.Cancelar || c is Comando.CancelarTimer || c is Comando.LerAlarmes)) {
            a.pararAviso()
            return terminar()
        }
        if (Avisos.semHora && (c is Comando.Hora || c is Comando.Data || c is Comando.Timer || c is Comando.Alarme || c is Comando.Lembrete))
            return responder("O tablet perdeu a hora quando reiniciou. Com internet ele se acerta em um minuto.")
        when (c) {
            is Comando.Hora -> Calendar.getInstance().let { c ->
                val verbo = if (c.get(Calendar.HOUR_OF_DAY) in listOf(0, 1, 12, 13)) "É" else "São"
                responder("$verbo ${Datas.hora(c)}.", "$verbo ${hora(c)}.")
            }
            is Comando.Data -> Calendar.getInstance().let { d ->
                d.add(Calendar.DAY_OF_MONTH, c.mais)
                val dia = when (c.mais) { 0 -> "Hoje é"; 1 -> "Amanhã é"; 2 -> "Depois de amanhã é"; -1 -> "Ontem foi"; else -> "Anteontem foi" }
                responder("$dia ${Datas.longa(d)} de ${d.get(Calendar.YEAR)}.")
            }
            is Comando.Clima -> clima(c)
            is Comando.Timer -> {
                Avisos.criar(a, "timer", System.currentTimeMillis() + c.segundos * 1000L)
                a.avisosMudaram()
                responder("Timer de ${duracao(c.segundos)} começando agora.")
            }
            is Comando.Alarme -> {
                if (c.hora == null) return perguntar("Para que horas?", c)
                val t = Avisos.criar(a, "alarme", Avisos.proximaVez(c.hora, c.minuto, c.dia), "", c.dia.repete)
                a.avisosMudaram()
                responder("Alarme marcado ${para(t)}${quando(t)}.")
            }
            is Comando.Soneca -> {
                val t = a.avisoTocando ?: return responder("Não há nenhum alarme tocando.")
                Avisos.criar(a, t.tipo, System.currentTimeMillis() + c.minutos * 60_000L, t.texto)
                a.pararAviso()
                a.avisosMudaram()
                responder("Certo, eu toco de novo em ${duracao(c.minutos * 60)}.")
            }
            is Comando.Lembrete -> lembrete(c)
            is Comando.QuantoFalta -> {
                val t = Avisos.todos().filter { it.tipo == "timer" }
                responder(if (t.isEmpty()) "Não há nenhum timer ligado." else "Faltam " + t.joinToString(" e no outro ") { duracao(((it.quando - System.currentTimeMillis()) / 1000).toInt().coerceAtLeast(1)) } + ".")
            }
            is Comando.CancelarTimer -> Avisos.cancelar(a, "timer").let { n ->
                a.avisosMudaram()
                responder(if (n == 0) "Não há nenhum timer ligado." else if (n == 1) "Timer cancelado." else "$n timers cancelados.")
            }
            is Comando.Cancelar -> cancelar(c)
            is Comando.LerAlarmes -> {
                val l = Avisos.todos().filter { it.tipo != "timer" }
                responder(if (l.isEmpty()) "Não há nenhum alarme nem lembrete marcado." else "Você tem " + l.joinToString("; ") { nome(it) } + ".")
            }
            is Comando.Spotify -> spotify(null)
            is Comando.SpotifyBusca -> spotify(c.oQue)
            is Comando.ClipesJw -> {
                a.voz.responder("abrindo ${c.lista.nome} do jw.org...")
                fora({ ClipesJw.procurar(c.lista, c.qual) }) { r ->
                    val (l, primeiro) = r ?: (emptyList<Clipe>() to null)
                    if (l.isEmpty()) return@fora responder("Não consegui abrir as músicas do jw.org. Confira a internet do tablet.")
                    if (primeiro == null && ClipesJw.eNumero(c.qual)) return@fora responder("Não achei o cântico ${c.qual} no jw.org.")
                    garantirSom()
                    terminar()
                    if (c.lista == ListaJw.VIDEOS) { a.musica.pausar(); a.video.abrir(l) } else { a.video.fechar(); a.mostrarTela(0); a.musica.tocarJw(l, primeiro) }
                }
            }
            is Comando.Pausar -> { if (a.video.aberto) a.video.pausar() else a.musica.pausar(); mostrar("pausado") }
            is Comando.Continuar -> when {
                a.video.aberto -> { a.video.continuar(); terminar() }
                a.musica.temSessao -> { a.musica.continuar(); terminar() }
                else -> spotify(null)
            }
            is Comando.Proxima -> if (a.video.aberto) { a.video.proximo(); terminar() } else semMusica { a.musica.proxima() }
            is Comando.Anterior -> if (a.video.aberto) { a.video.anterior(); terminar() } else semMusica { a.musica.anterior() }
            is Comando.QualMusica -> {
                val f = a.musica.faixa()
                responder(
                    if (a.video.aberto) "Este é o clipe ${a.video.titulo}." else if (f == null) "Não há nenhuma música tocando."
                    else "Esta é ${f.titulo}" + (if (f.artista.isEmpty()) "." else if (f.artista == Musica.JW) ", do site jw.org." else ", de ${f.artista}.")
                )
            }
            is Comando.Parar -> {
                if (a.avisoAberto) a.pararAviso()
                else if (a.video.aberto) a.video.fechar()
                else if (a.musica.tocando) a.musica.pausar()
                terminar()
            }
            is Comando.Volume -> Volume.ler(som).let { atual ->
                // "Aumente 10" com o volume em 50 e para somar, e nao para descer ate 10.
                volume(if (c.sentido > 0 && c.porCento <= 20 && c.porCento < atual) atual + c.porCento else c.porCento)
            }
            is Comando.VolumePasso -> Volume.ler(som).let { atual -> volume((atual + c.pontos).coerceAtLeast(if (atual > 5) 5 else 0)) }
            is Comando.VolumeAtual -> responder("O volume está em ${Volume.ler(som)}%.")
            is Comando.ListaPor -> { gravarLista(lista() + c.itens); responder("Coloquei ${juntar(c.itens)} na lista de compras.") }
            is Comando.ListaTirar -> {
                val alvo = Interprete.simples(c.item)
                val (sai, fica) = lista().partition { Interprete.simples(it) == alvo }
                gravarLista(fica)
                responder(if (sai.isEmpty()) "Não achei ${c.item} na lista." else "Tirei ${c.item} da lista.")
            }
            is Comando.ListaLer -> lista().let { responder(if (it.isEmpty()) "A lista de compras está vazia." else "Na lista de compras: ${juntar(it)}.") }
            is Comando.ListaLimpar -> { gravarLista(emptyList()); responder("Limpei a lista de compras.") }
            is Comando.Tema -> {
                Ajustes.tema = c.qual
                a.aplicarTema()
                responder(if (c.qual == "auto") "Tema automático: claro de dia e escuro à noite." else "Tema ${c.qual} ligado.")
            }
            is Comando.Voz -> {
                val i = Ajustes.VOZES.indexOfFirst { it.nome == c.nome }
                Ajustes.voz = if (i >= 0) i else (Ajustes.voz + 1) % Ajustes.VOZES.size
                responder("Pronto, agora eu falo assim. Esta é a voz ${Ajustes.VOZES[Ajustes.voz].nome}.")
            }
            is Comando.Tela -> { a.video.fechar(); a.mostrarTela(c.qual); terminar() }
            is Comando.Abrir -> abrir(c.app)
            is Comando.Ajustes -> { terminar(); a.abrirAjustes() }
            is Comando.Conta -> responder(c.fala.replaceFirstChar { it.uppercase() })
            is Comando.Piada -> responder(Saber.piada())
            is Comando.Noticias -> fora({ Saber.noticias() }) {
                responder(if (it.isNullOrEmpty()) "Não consegui buscar as notícias agora." else "Notícias da Agência Brasil. " + it.joinToString(". ") + ".")
            }
            is Comando.Ajuda -> responder("Posso dizer as horas e a previsão do tempo, tocar o Spotify e as músicas do site JW, marcar timers, alarmes e lembretes, cuidar da lista de compras, fazer contas, mudar o volume e o tema, abrir aplicativos e responder perguntas.")
            is Comando.Conversa -> conversa(c.tipo)
            is Comando.Pergunta -> if (daIA) responder("Não entendi. Pode dizer de outro jeito?") else pergunta(c.texto)
            is Comando.Nada -> if (daIA) responder("Não entendi. Pode dizer de outro jeito?") else naoEntendeu()
        }
    }

    private fun semMusica(f: () -> Unit) {
        if (a.musica.temSessao) { f(); terminar() } else responder("Não há nenhuma música tocando.")
    }

    private fun spotify(busca: String?) {
        if (!a.musica.spotifyInstalado) return responder("O Spotify não está instalado neste tablet.")
        if (!a.musica.permitida) return responder("Para tocar o Spotify, abra os ajustes da Safira e toque em permitir, na linha do Spotify.")
        a.video.fechar()
        a.mostrarTela(0)
        garantirSom()
        if (busca != null) return tocarPeloNome(busca)
        a.voz.responder("abrindo o Spotify...")
        a.musica.tocarSpotify { ok ->
            if (ok) terminar()
            else if (a.musica.recadoDoSpotify() != null) responder("O Spotify deste tablet está sem conta. Abra o Spotify, entre na sua conta e me peça de novo.")
            else responder("O Spotify não tinha o que continuar. Toque uma música nele uma vez, e depois é só me pedir.")
        }
    }

    private fun tocarPeloNome(busca: String) {
        a.voz.responder("procurando $busca no Spotify...")
        fora({ MusicaPorNome.noSpotify(busca) ?: "" }) { endereco ->
            if (endereco.isNullOrEmpty()) responder("Não achei uma faixa certa. Vou abrir a busca do Spotify para você escolher.") {
                terminar()
                a.musica.abrirBusca(busca)
            }
            else a.musica.tocarEndereco(endereco) { ok -> if (ok) terminar() else responder("Não consegui tocar $busca no Spotify.") }
        }
    }

    private fun volume(v: Int) {
        Ajustes.guardar("mudo", if (v <= 0) "sim" else null)
        val ficou = Volume.por(som, v)
        val cheios = (ficou + 2) / 5
        mostrar("volume " + "█".repeat(cheios) + "░".repeat(20 - cheios) + " $ficou%")
    }

    private fun abrir(nome: String) {
        val pm = a.packageManager
        val alvo = Interprete.simples(nome).replace(" ", "")
        val apps = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { Interprete.simples(it.loadLabel(pm).toString()).replace(" ", "") to it }
        val app = (apps.firstOrNull { it.first == alvo } ?: apps.filter { it.first.contains(alvo) || alvo.contains(it.first) && it.first.length > 3 }.minByOrNull { it.first.length })?.second
            ?: return responder("Não achei o aplicativo $nome neste tablet.")
        responder("Abrindo ${app.loadLabel(pm)}.") {
            terminar()
            pm.getLaunchIntentForPackage(app.activityInfo.packageName)?.let { a.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }

    /** Fala a pergunta, abre o microfone e junta a resposta a [c]. */
    private fun perguntar(texto: String, c: Comando) = responder(texto) { ditar(); pendente = c }

    private fun lembrete(c: Comando.Lembrete) {
        val t = when {
            c.emSegundos != null -> System.currentTimeMillis() + c.emSegundos * 1000L
            c.hora != null -> Avisos.proximaVez(c.hora, c.minuto, c.dia)
            else -> return perguntar(if (c.texto.isEmpty()) "Do que você quer que eu te lembre?" else "Para que horas?", c)
        }
        val aviso = Avisos.criar(a, "lembrete", t, c.texto.ifEmpty { "lembrete" }, if (c.emSegundos != null) "" else c.dia.repete)
        a.avisosMudaram()
        val sobre = if (c.texto.isEmpty()) "." else ": ${c.texto}."
        responder("Combinado. Vou te lembrar " + (if (c.emSegundos != null) "daqui a ${duracao(c.emSegundos)}" else quando(aviso)) + sobre)
    }

    private fun cancelar(c: Comando.Cancelar) {
        val marcados = Avisos.todos().filter { it.tipo == c.tipo }
        if (marcados.isEmpty()) return responder("Não há nenhum ${c.tipo} marcado.")
        if (c.hora == null && !c.todos && marcados.size > 1) return responder(
            "Você tem ${marcados.size} ${c.tipo}s: ${marcados.joinToString("; ") { nome(it) }}. Diga a hora do que eu devo cancelar, ou peça para cancelar todos."
        )
        // "O das sete" pode ser o da noite, se nao houver um de manha.
        var n = Avisos.cancelar(a, c.tipo, c.hora, c.minuto)
        if (n == 0 && c.hora in 1..11) n = Avisos.cancelar(a, c.tipo, c.hora!! + 12, c.minuto)
        a.avisosMudaram()
        responder(if (n == 0) "Não achei nenhum ${c.tipo} para essa hora." else if (n == 1) "Pronto, cancelei o ${c.tipo}." else "Pronto, cancelei $n ${c.tipo}s.")
    }

    private fun clima(c: Comando.Clima) {
        val atual = a.previsao
        if (c.cidade == null) {
            if (atual != null && System.currentTimeMillis() - atual.buscada < 3600_000) return falarClima(c, atual)
            return a.buscarClima { p -> if (p != null) falarClima(c, p) else responder(a.motivoSemClima()) }
        }
        fora({ Clima.buscar(Localizacao.procurar(c.cidade)) }) { p ->
            if (p == null) responder("Não consegui a previsão para ${c.cidade}.") else falarClima(c, p)
        }
    }

    private fun falarClima(c: Comando.Clima, p: Previsao) {
        if (!a.video.aberto) a.mostrarTela(1, p)
        val onde = p.lugar.nome
        if (c.dia == -1) {
            return responder("Próximos dias em $onde: " + p.dias.drop(1).take(5).joinToString("; ") {
                "${Datas.dia(it.data).removeSuffix("-feira")}, máxima de ${it.max}° e mínima de ${it.min}°, ${ceu(it.codigo)}"
            } + ".")
        }
        val i = if (c.diaSemana > 0) p.dias.indexOfFirst { it.data.get(Calendar.DAY_OF_WEEK) == c.diaSemana }.coerceAtLeast(0) else c.dia
        val d = p.dias.getOrNull(i) ?: return responder("Ainda não tenho a previsão desse dia.")
        val nome = when (i) { 0 -> "Hoje"; 1 -> "Amanhã"; 2 -> if (c.diaSemana == 0) "Depois de amanhã" else Datas.dia(d.data); else -> Datas.dia(d.data) }
            .replaceFirstChar { it.uppercase() }
        val chuva = "${d.chuva}% de chance de chuva"
        responder(
            when {
                c.chuva && d.chuva >= 60 -> "Sim, deve chover: $nome há $chuva em $onde. Leve o guarda-chuva."
                    .replace("$nome há", nome.lowercase() + " há")
                c.chuva && d.chuva >= 30 -> "Pode chover: ${nome.lowercase()} há $chuva em $onde."
                c.chuva -> "Provavelmente não: ${nome.lowercase()} há só $chuva em $onde."
                i == 0 -> "Agora faz ${p.agora}° em $onde, ${ceu(p.codigo)}. Hoje a máxima é de ${d.max}° e a mínima de ${d.min}°, com $chuva."
                else -> "$nome em $onde: máxima de ${d.max}° e mínima de ${d.min}°, ${ceu(d.codigo)} e $chuva."
            }
        )
    }

    private fun ceu(codigo: Int) = "com " + (if (codigo == 2 || codigo == 3) "céu " else "") + Clima.descricao(codigo)

    private fun conversa(tipo: String) {
        val hora = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val saudacao = if (hora < 5) "Boa noite" else if (hora < 12) "Bom dia" else if (hora < 18) "Boa tarde" else "Boa noite"
        responder(
            when (tipo) {
                "obrigado" -> listOf("De nada!", "Por nada!", "Imagina, estou aqui para isso.").random()
                "tudo bem" -> "Tudo ótimo por aqui, obrigada por perguntar!"
                "quem" -> "Eu sou a Safira, a assistente virtual deste tablet."
                "ouvindo" -> "Estou sim, pode falar."
                "elogio" -> "Ah, obrigada! Fiquei até sem jeito."
                "tchau" -> "Tchau! Quando precisar, é só me chamar."
                else -> "$saudacao! " + (a.previsao?.let { "Agora faz ${it.agora}° em ${it.lugar.nome}." } ?: "Como posso ajudar?")
            }
        )
    }

    private fun pergunta(texto: String) {
        if (!Rede.online(a)) return responder("Estou sem internet para responder isso.")
        if (Ajustes.temChave && !Gemini.descansando) perguntarAIA({ it.perguntar(texto) }) { f -> wikipedia(texto, f.fala) }
        else wikipedia(texto, "Não achei uma resposta para isso.")
    }

    /** Responde so com a Wikipedia, sem IA. */
    private fun wikipedia(texto: String, senao: String) {
        // Pergunta sobre ela mesma: a Wikipedia responderia outra coisa.
        if (Regex("\\b(voce|te|teu|tua)\\b").containsMatchIn(Interprete.simples(texto))) return responder("Essa eu ainda não sei responder.")
        if (Saber.incompleta(texto)) return naoEntendeu()
        fora({ Saber.wikipedia(texto) ?: "" }) {
            // Sem resposta para um nome que pode ter saido torto ("rui santos dom"): pede para repetir.
            if (!it.isNullOrEmpty()) responder("$it (Wikipédia)", it) else if (emDuvida) naoEntendeu() else responder(senao)
        }
    }

    /** [semIA]: o que fazer se o Gemini nao responder. */
    private fun perguntarAIA(pedir: (Gemini) -> Gemini.Resposta, semIA: (Gemini.Falha) -> Unit) {
        val chave = Ajustes.chaveIA ?: return semIA(Gemini.Falha("Não consegui ler a chave do Gemini. Coloque de novo nos ajustes."))
        var falha = Gemini.Falha("Não consegui falar com o Gemini. Confira a internet.")
        fora({ try { pedir(Gemini(chave)) } catch (e: Gemini.Falha) { falha = e; null } }) { r ->
            if (r != null && r.pedido.isNotEmpty()) a.voz.pensando(r.pedido)
            when {
                r == null -> semIA(falha)
                r.texto.startsWith("/nada") -> terminar()
                r.texto.startsWith("/") -> executar(Interprete.entender(r.texto), daIA = true)
                else -> responder(if (r.daWikipedia) "${r.texto} (Wikipédia)" else r.texto, r.texto)
            }
        }
    }

    /** Depois de colocar a chave nos ajustes: confere se ela funciona. */
    fun provarIA() {
        Gemini.acordar()
        comecar()
        a.voz.pensando("testando a chave do Gemini...")
        perguntarAIA({ it.perguntar("Diga, com suas palavras, que a chave funcionou e que agora posso te perguntar qualquer coisa.") }) { responder(it.fala) }
    }

    /** Busca em segundo plano. Se enquanto isso a pessoa cancelar ou pedir outra coisa, o resultado e ignorado. */
    private fun <T> fora(tarefa: () -> T, pronto: (T?) -> Unit) {
        val minha = vez
        Rede.fora(tarefa) { if (minha == vez && ocupada) pronto(it) }
    }

    // ---- frases ----

    private fun lista(): List<String> = JSONArray(Ajustes.texto("compras") ?: "[]").let { j -> (0 until j.length()).map { j.getString(it) } }
    private fun gravarLista(l: List<String>) = Ajustes.guardar("compras", JSONArray(l).toString())
    private fun juntar(l: List<String>) = if (l.size < 2) l.joinToString() else l.dropLast(1).joinToString(", ") + " e " + l.last()

    private fun plural(n: Int, um: String, varios: String) = "$n ${if (n == 1) um else varios}"

    private fun duracao(s: Int): String = juntar(
        listOfNotNull(
            (s / 3600).takeIf { it > 0 }?.let { plural(it, "hora", "horas") },
            (s / 60 % 60).takeIf { it > 0 }?.let { plural(it, "minuto", "minutos") },
            (s % 60).takeIf { it > 0 }?.let { plural(it, "segundo", "segundos") }
        )
    )

    private val HORAS = arrayOf("meia-noite", "uma", "duas", "três", "quatro", "cinco", "seis", "sete", "oito", "nove", "dez", "onze", "meio-dia")

    /** "duas e 5 da tarde", como uma pessoa diria. */
    private fun hora(c: Calendar): String {
        val x = c.get(Calendar.HOUR_OF_DAY)
        val redonda = x == 0 || x == 12
        val minutos = when (val m = c.get(Calendar.MINUTE)) {
            0 -> if (redonda) "" else if (x % 12 == 1) " hora" else " horas"
            30 -> " e meia"
            else -> " e $m"
        }
        val parte = if (redonda) "" else if (x < 6) " da madrugada" else if (x < 12) " da manhã" else if (x < 19) " da tarde" else " da noite"
        return HORAS[if (x > 12) x - 12 else x] + minutos + parte
    }

    /** "às sete horas da manhã" */
    private fun aHora(t: Long): String {
        val c = Calendar.getInstance().apply { timeInMillis = t }
        return when (c.get(Calendar.HOUR_OF_DAY)) { 0, 1, 13 -> "à "; 12 -> "ao "; else -> "às " } + hora(c)
    }

    /** "amanhã, às sete horas da manhã"; "de segunda a sexta, às seis e meia da manhã" */
    private fun quando(v: Aviso): String {
        val dia = when (v.repete) {
            "" -> Calendar.getInstance().run {
                val meiaNoite = { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0); timeInMillis }
                val hoje = meiaNoite()
                timeInMillis = v.quando
                when (((meiaNoite() - hoje) / 86_400_000.0).roundToInt()) { 0 -> "hoje"; 1 -> "amanhã"; in 2..6 -> Datas.dia(this); else -> Datas.dia(this) + " que vem" }
            }
            "1234567" -> "todos os dias"
            "23456" -> "de segunda a sexta"
            else -> juntar(v.repete.map { (if (it == '1' || it == '7') "todo " else "toda ") + Datas.DIAS[it - '1'] })
        }
        return "$dia, " + aHora(v.quando)
    }

    /** "para amanhã", mas "de segunda a sexta". */
    private fun para(v: Aviso) = if (v.repete.isEmpty()) "para " else ""

    private fun nome(v: Aviso) = (if (v.tipo == "alarme") "alarme " else "lembrete de ${v.texto} ") + para(v) + quando(v)
}
