package br.com.safira.voz

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import android.util.Log
import br.com.safira.cerebro.Comando
import br.com.safira.cerebro.Interprete
import org.json.JSONArray
import org.json.JSONObject
import org.vosk.LibVosk
import org.vosk.LogLevel
import org.vosk.Model
import org.vosk.Recognizer
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipInputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Escuta o microfone o tempo todo, sem internet, esperando "Safira".
 *
 * Em silencio quase nao gasta processador: o reconhecedor so recebe som quando ha som.
 * O audio fica na memoria por poucos segundos e nunca e gravado. So sai do tablet o pedido que ele nao entendeu,
 * e so se o usuario tiver colocado a chave da IA nos ajustes.
 */
class Ouvido(private val ctx: Context, private val ao: Eventos) {

    interface Eventos {
        fun pronto()
        fun acordou()
        fun nivel(v: Float)
        /** O que ja deu para entender enquanto a pessoa ainda fala. */
        fun parcial(texto: String)
        /** Pedido entendido na mesma frase de "Safira". [duvida]: alguma palavra pode ter saido errada. */
        fun ouviu(texto: String, comando: Comando, duvida: Boolean = false)
        /** Ha uma IA que entende pelo som o que esta fora da lista de comandos. */
        val temAjuda: Boolean
        fun pedirAjuda(wav: ByteArray)
        /** Alguem pediu algo, mas nao deu para entender. */
        fun naoEntendeu()
        /** Esperou um pedido e ninguem falou. */
        fun ninguemFalou()
        fun falhou(motivo: String)
    }

    /** Uma vez com o microfone aberto. Quem ja terminou nao manda mais eventos. */
    private class Sessao { @Volatile var viva = true; lateinit var linha: Thread }

    private val tela = Handler(Looper.getMainLooper())
    private val som = ctx.getSystemService(AudioManager::class.java)
    private var sessao: Sessao? = null
    @Volatile private var pausado = false
    @Volatile private var direto = false

    fun ligar() {
        pausado = false
        if (sessao?.viva == true) return
        val s = Sessao()
        sessao = s
        s.linha = Thread({ trabalhar(s) }, "ouvido").apply { start() }
    }

    /** Solta o microfone; volta com [ligar]. */
    fun desligar() {
        val s = sessao ?: return
        sessao = null
        s.viva = false
        s.linha.join(1500)
    }

    /** Continua com o microfone aberto, mas ignora o que ouve (enquanto a Safira fala). */
    fun pausar(sim: Boolean) { pausado = sim }

    /** Ouve o proximo pedido sem precisar do nome (depois de "Safira" ou do botao), sem internet. */
    fun ouvirPedido() { direto = true; ligar() }

    private fun avisar(s: Sessao, f: Eventos.() -> Unit) { tela.post { if (s.viva) ao.f() } }

    private fun trabalhar(s: Sessao): Unit = synchronized(UM_POR_VEZ) {
        if (!s.viva) return
        try {
            val v = vozes ?: Vozes(ctx).also { vozes = it }
            avisar(s) { pronto() }
            v.aquecer()
            escutar(s, v)
        } catch (e: Throwable) {
            Log.e("Safira", "ouvido parou", e)
            tela.post { if (s.viva) { s.viva = false; ao.falhou(e.message ?: e.toString()) } }
        }
    }

    @SuppressLint("MissingPermission")
    private fun abrirMicrofone(): AudioRecord {
        val min = AudioRecord.getMinBufferSize(TAXA, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        // Folga de 2 s, para nao perder som enquanto o reconhecedor trabalha.
        val r = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION, TAXA,
            AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, max(min, TAXA * 4)
        )
        if (r.state != AudioRecord.STATE_INITIALIZED) { r.release(); error("o microfone nao abriu") }
        // O microfone e sempre o do tablet, mesmo com uma caixa Bluetooth conectada.
        som.getDevices(AudioManager.GET_DEVICES_INPUTS).firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_MIC }?.let { r.preferredDevice = it }
        r.startRecording()
        return r
    }

    private fun escutar(s: Sessao, v: Vozes) {
        val mic = abrirMicrofone()
        val analise = Analise(s, v)
        val quadro = ShortArray(QUADRO)
        try {
            while (s.viva) {
                var n = 0
                while (n < QUADRO && s.viva) {
                    val k = mic.read(quadro, n, QUADRO - n)
                    check(k >= 0) { "leitura do microfone falhou ($k)" }
                    n += k
                }
                if (!s.viva) break
                if (pausado) analise.esquecer() else analise.receber(quadro)
            }
        } finally {
            mic.stop(); mic.release()
            analise.esquecer()
        }
    }

    private inner class Analise(private val s: Sessao, private val v: Vozes) {
        private var ruido = 120f
        private val ganho = Ganho()
        private var sobra = 0           // quadros que ainda contam como som depois que ele para
        private var duracao = 0         // quadros desde que o som comecou
        private val crus = ArrayDeque<ShortArray>()     // os ultimos quadros, como vieram do microfone
        private val antes = ArrayDeque<ShortArray>()    // e ja com o ganho
        private var visto = 0
        private var quadros = 0
        private var comMusica = false

        private var gravando = false
        private val fala = ArrayList<ShortArray>()
        private val texto = StringBuilder()
        private var pedido = ""                 // o que ja se entendeu depois de "Safira"
        private var comando: Comando? = null    // o pedido, se ja estiver completo
        private var parado = 0                  // quadros desde a ultima palavra nova
        private var mudos = 0
        private var comVoz = 0                  // quadros com voz depois do nome
        private var espera = 0
        private var semNome = false
        private var maisAlto = 0f

        fun esquecer() {
            if (gravando || sobra > 0) limpar(v.chamado)
            gravando = false; sobra = 0; visto = 0
            crus.clear(); antes.clear(); fala.clear()
        }

        fun receber(cru: ShortArray) {
            val volume = forca(cru)
            // O piso de ruido desce rapido e sobe devagar, para acompanhar ventilador, chuva...
            ruido = if (volume < ruido) ruido * 0.7f + volume * 0.3f else ruido * 0.985f + volume * 0.015f
            ruido = ruido.coerceIn(4f, 2500f)
            // Quem fala de longe chega so um pouco acima do ruido.
            val temSom = volume > ruido * 1.6f + 4f
            // Para ouvir o nome basta passar um pouquinho do ruido: na duvida, o reconhecedor decide.
            val talvezVoz = volume > ruido * 1.25f + 2f
            // Voz forte de repente: refaz o comeco dela com o ganho novo, senao o "S" de Safira sai estourado.
            val forte = ganho.acertar(cru, ruido)
            if (forte) { antes.clear(); crus.forEach { antes.addLast(ganho.aplicar(it)) } }
            val q = ganho.aplicar(cru)

            crus.addLast(cru.clone())
            if (crus.size > 15) crus.removeFirst()
            antes.addLast(q)
            if (antes.size > 16) antes.removeFirst()

            if (gravando) return gravar(q, temSom, volume)
            if (direto) {
                direto = false
                comecar(true)
                return
            }

            // Com musica tocando no tablet a voz fica misturada a ela: escuta sem parar.
            if (quadros++ % 10 == 0) comMusica = som.isMusicActive
            if (talvezVoz || comMusica) {
                // Comecou um som: entrega tambem o que veio um pouco antes dele.
                if (sobra == 0) { duracao = 0; analisarAntes(3) }
                sobra = 8
            }
            if (sobra > 0) {
                sobra--
                duracao++
                if (forte && duracao > 1) { limpar(v.chamado); visto = 0; analisarAntes(min(15, duracao + 2)) }
                analisar(q)
                val parcial = JSONObject(v.chamado.partialResult).optString("partial")
                if (visto < 2) visto = if (parcial.split(' ').contains(NOME)) visto + 1 else 0
                if (visto >= 2) return comecar(false)
                if (sobra == 0) { limpar(v.chamado); visto = 0 }
            }
        }

        /** Os n quadros que vieram antes do atual. */
        private fun analisarAntes(n: Int) = antes.dropLast(1).takeLast(n).forEach { analisar(it) }

        private fun analisar(q: ShortArray) {
            // Fim de frase: esvazia o reconhecedor para ele nao crescer numa conversa longa.
            if (!v.chamado.acceptWaveForm(q, q.size)) return
            if (limpar(v.chamado).split(' ').contains(NOME)) visto = 2
        }

        /**
         * Termina a frase e faz o reconhecedor comecar do zero. So o reset() nao basta: ele guarda o costume
         * com o que ouviu antes, e depois de musica, TV ou outra voz passava a estranhar quem chama.
         */
        private fun limpar(r: Recognizer) = JSONObject(r.finalResult).optString("text")

        private fun comecar(direto: Boolean) {
            gravando = true
            semNome = direto
            mudos = 0; comVoz = 0; espera = 0; parado = 0; visto = 0; sobra = 0; maisAlto = 0f
            limpar(v.chamado); limpar(v.comandos)
            texto.clear(); pedido = ""; comando = null
            fala.clear()
            avisar(s) { acordou() }
            if (!direto) antes.forEach { guardar(it) }
        }

        /** Os comandos ja vao sendo reconhecidos durante a fala, para responder logo que ela acaba. */
        private fun guardar(q: ShortArray) {
            fala.add(q)
            if (v.comandos.acceptWaveForm(q, q.size)) texto.append(JSONObject(v.comandos.result).optString("text")).append(' ')
        }

        private fun gravar(q: ShortArray, temSom: Boolean, volume: Float) {
            guardar(q)
            avisar(s) { nivel((forca(q) / 6000f).coerceIn(0.04f, 1f)) }
            espera++
            // Perto do que a pessoa falou, um som muito mais baixo ja e silencio. (Uma silaba fraca chega a um decimo da mais forte.)
            maisAlto = max(maisAlto, volume)
            if (temSom && volume > maisAlto * 0.08f) { mudos = 0; comVoz++ } else mudos++
            val tudo = texto.toString() + JSONObject(v.comandos.partialResult).optString("partial")
            val agora = depoisDoNome(tudo)
            if (agora == pedido) parado++
            else {
                pedido = agora
                parado = 0
                comando = entendido(agora)
                agora.replace("[unk]", "").trim().let { if (it.isNotEmpty()) avisar(s) { parcial(it) } }
            }
            val c = comando
            // Depois de "cântico número" vem o numero, e depois de "trinta" ainda pode vir "e cinco".
            val meioNumero = MEIO_NUMERO.containsMatchIn(agora)
            val acabou = when {
                espera > 95 -> true
                // So o nome: espera a pessoa tomar folego e pedir, ou ve se o pedido veio antes ("que horas são, Safira?").
                // Se depois do nome houve voz e nenhuma palavra conhecida, e uma pergunta livre.
                agora.isEmpty() -> espera > 50 || comVoz >= FALOU && mudos >= 9 || mudos == 7 && entendido(antesDoNome(tudo)) != null
                // Pedido completo: responde logo, mesmo com barulho ou musica em volta.
                c != null && meioNumero -> parado >= 7 && (mudos >= 5 || parado >= 13)
                c != null -> parado >= (if (c.podeContinuar) 7 else 4) && (mudos >= 2 || parado >= 10)
                else -> mudos >= 9 || parado >= 16
            }
            if (!acabou) return
            gravando = false
            concluir(tudo)
            esquecer()
        }

        private fun concluir(tudo: String) {
            if (pedido.isEmpty()) {
                val veioAntes = antesDoNome(tudo)
                val c = entendido(veioAntes)
                if (c != null) return avisar(s) { ouviu(veioAntes, c) }
                if (comVoz < FALOU) return avisar(s) { ninguemFalou() }
            }
            // O resultado final costuma ser melhor que o parcial; na duvida, vale o parcial que ja estava completo.
            val a = (texto.toString() + JSONObject(v.comandos.finalResult).optString("text")).trim()
            val inteiro = depoisDoNome(a)
            // ...e se o final perdeu a ultima palavra ("trinta e cinco" virou "trinta"), tambem.
            val certo = if (comando != null && pedido.startsWith("$inteiro ")) null else entendido(inteiro)
            val c = certo ?: comando
            if (c != null) {
                val dito = if (certo != null) inteiro else pedido
                return avisar(s) { ouviu(dito, c) }
            }
            // O outro reconhecedor nao ouviu "Safira": acordou por engano.
            if (!semNome && NOME !in tudo && NOME !in a) return avisar(s) { ninguemFalou() }
            // Frase fora da lista de comandos. Sem o silencio das pontas, que so gastaria tempo.
            val quadros = fala.subList(if (semNome) 0 else 3, max(4, fala.size - max(0, mudos - 3))).toList()
            if (ao.temAjuda) {
                ultimo = quadros
                avisar(s) { pedirAjuda(wav(quadros)) }
            } else adivinhar(s, v, quadros)
        }

        /** Comando certo, ou null se faltou entender alguma palavra. */
        private fun entendido(t: String): Comando? {
            if (t.isEmpty() || t.contains("[unk]")) return null
            return Interprete.entender(t, false).takeIf { it !is Comando.Nada && it !is Comando.Pergunta }
        }

        private fun depoisDoNome(t: String): String {
            val i = t.lastIndexOf(NOME)
            return (if (i >= 0) t.substring(i + NOME.length) else if (semNome) t else t.trim().removePrefix("[unk]")).trim()
        }

        private fun antesDoNome(t: String) = t.substringBefore(NOME, "").trim()
    }

    /** O ultimo pedido mandado para a IA. */
    @Volatile private var ultimo: List<ShortArray> = emptyList()

    /** A IA nao respondeu: tenta o mesmo pedido com o vocabulario completo do tablet. */
    fun semAjuda() {
        val s = sessao
        val v = vozes
        if (s == null || v == null) return ao.naoEntendeu()
        Thread({ adivinhar(s, v, ultimo) }, "adivinhar").start()
    }

    private fun adivinhar(s: Sessao, v: Vozes, quadros: List<ShortArray>) {
        val (tudo, certeza) = ouvirTudo(v, quadros)
        // O nome pode ter saido como outra palavra: "feira, volte para o relógio".
        val inicio = if (NOME in tudo) tudo.substringAfterLast(NOME).trim() else tudo.split(' ').dropWhile { it in PARECIDAS }.joinToString(" ")
        fun certo(t: String) = Interprete.entender(t, false).takeIf { it !is Comando.Nada && it !is Comando.Pergunta }
        val semAPrimeira = inicio.substringAfter(' ', "")
        val livre = if (certo(inicio) == null && certo(semAPrimeira) != null) semAPrimeira else inicio
        val c = Interprete.entender(livre, false)
        if (c is Comando.Nada || certeza < CERTEZA) avisar(s) { naoEntendeu() } else avisar(s) { ouviu(livre, c, certeza < SEM_DUVIDA) }
    }

    /** O texto com o vocabulario completo, e a certeza media das palavras do pedido (0 a 1). */
    private fun ouvirTudo(v: Vozes, quadros: List<ShortArray>): Pair<String, Double> = synchronized(v.livre) {
        val r = v.livre
        r.reset()
        val palavras = ArrayList<Pair<String, Double>>()
        fun juntar(json: String) {
            val l = JSONObject(json).optJSONArray("result") ?: return
            for (i in 0 until l.length()) l.getJSONObject(i).let { palavras.add(it.getString("word") to it.getDouble("conf")) }
        }
        for (q in quadros) if (r.acceptWaveForm(q, q.size)) juntar(r.result)
        juntar(r.finalResult)
        val doPedido = palavras.drop(palavras.indexOfLast { it.first == NOME } + 1)
        return palavras.joinToString(" ") { it.first } to (if (doPedido.isEmpty()) 0.0 else doPedido.sumOf { it.second } / doPedido.size)
    }

    /**
     * Aumenta a voz que chega baixa, de quem fala de longe, ate o volume que o reconhecedor espera.
     * Quanto mais silencioso o lugar, maior o aumento; com musica ou barulho, pelo menos 3 vezes. Quando alguem fala perto, ele cai na hora e fica firme
     * ate a fala acabar: subindo e descendo no meio dela, as silabas saem tortas e o reconhecedor erra.
     */
    private class Ganho {
        private var atual = 1f
        private var antigo = 1f
        private var firme = 0

        /** Escolhe o ganho deste quadro. Devolve true se a voz veio muito mais forte do que ele esperava. */
        fun acertar(q: ShortArray, ruido: Float): Boolean {
            val pico = q.maxOf { abs(it.toInt()) }.coerceAtLeast(1)
            val alvo = min((800f / ruido).coerceIn(3f, 80f), 20000f / pico)
            antigo = atual
            when {
                alvo < atual -> { atual = alvo; firme = 12 }
                firme > 0 -> if (pico * atual > 6000f) firme = 12 else firme--
                else -> atual += (alvo - atual) * 0.3f
            }
            if (atual >= antigo * 0.5f) return false
            antigo = atual
            return true
        }

        /** Dez milissegundos de passagem entre um ganho e o outro, para nao estalar. */
        fun aplicar(q: ShortArray) = ShortArray(q.size) { i ->
            (q[i] * (antigo + (atual - antigo) * min(1f, i / 160f))).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    /** Junta os quadros num arquivo WAV, so na memoria. */
    private fun wav(quadros: List<ShortArray>): ByteArray {
        val bytes = quadros.sumOf { it.size } * 2
        val b = ByteBuffer.allocate(44 + bytes).order(ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray()).putInt(36 + bytes).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(1)
        b.putInt(TAXA).putInt(TAXA * 2).putShort(2).putShort(16).put("data".toByteArray()).putInt(bytes)
        quadros.forEach { q -> q.forEach { b.putShort(it) } }
        return b.array()
    }

    private fun forca(q: ShortArray): Float {
        var s = 0.0
        for (v in q) s += v.toDouble() * v
        return sqrt(s / q.size).toFloat()
    }

    /** Montar os reconhecedores demora: ficam prontos enquanto o app estiver na memoria. */
    private class Vozes(ctx: Context) {
        private val modelo = abrirModelo(ctx)
        val chamado = Recognizer(modelo, TAXA.toFloat(), GRAMATICA_CHAMADO)
        val comandos = Recognizer(modelo, TAXA.toFloat(), GRAMATICA_COMANDOS)
        val livre by lazy { Recognizer(modelo, TAXA.toFloat()).apply { setWords(true) } }
        private var frio = true

        /** O primeiro uso do vocabulario completo e lento: gasta esse tempo agora, ao lado da escuta. */
        fun aquecer() {
            if (!frio) return
            frio = false
            Thread({ synchronized(livre) { livre.acceptWaveForm(ShortArray(TAXA), TAXA); livre.finalResult } }, "aquecer").start()
        }
    }

    private companion object {
        const val TAXA = 16000
        const val QUADRO = 1600   // 100 ms
        const val NOME = "safira"

        /** Meio segundo de voz depois do nome: a pessoa pediu alguma coisa. */
        const val FALOU = 5
        /** Abaixo disto o vocabulario completo provavelmente errou: melhor pedir para repetir. */
        const val CERTEZA = 0.6
        /** Daqui para cima ele quase sempre acertou todas as palavras. */
        const val SEM_DUVIDA = 0.8

        /** So uma escuta usa o microfone e os reconhecedores de cada vez. */
        val UM_POR_VEZ = Any()
        var vozes: Vozes? = null

        val MEIO_NUMERO = Regex("(vinte|trinta|quarenta|cinquenta|sessenta|setenta|oitenta|noventa|cento|cântico|número| e)$")

        // Palavras parecidas disputam com "safira" e evitam que ela acorde a toa.
        val PARECIDAS = listOf(
            "safra", "sabrina", "farinha", "saíra", "saída", "feira", "fibra", "sofia", "safado",
            "gira", "vira", "tira", "fira", "mentira", "a feira", "sai", "será", "sapa"
        )
        val GRAMATICA_CHAMADO = JSONArray(listOf(NOME) + PARECIDAS + "[unk]").toString()

        val GRAMATICA_COMANDOS = JSONArray(
            (Interprete.FRASES + Interprete.PERGUNTAS).map { "$NOME $it" } + Interprete.FRASES + listOf(NOME, "[unk]")
        ).toString()

        /**
         * O modelo vem no formato antigo, que o Vosk abre com uma busca pesada, de computador.
         * Arrumado no formato novo ele aceita a configuracao de aparelhos pequenos:
         * nos testes, o mesmo acerto em um quinto do tempo.
         */
        val LUGARES = mapOf(
            "final.mdl" to "am/final.mdl", "mfcc.conf" to "conf/mfcc.conf", "HCLr.fst" to "graph/HCLr.fst",
            "Gr.fst" to "graph/Gr.fst", "disambig_tid.int" to "graph/disambig_tid.int",
            "word_boundary.int" to "graph/phones/word_boundary.int"
        )
        const val CONFIGURACAO = "--min-active=200\n--max-active=3000\n--beam=10.0\n--lattice-beam=2.0\n" +
            "--acoustic-scale=1.0\n--frame-subsampling-factor=3\n--endpoint.silence-phones=1:2:3:4:5:6:7:8:9:10\n" +
            "--endpoint.rule2.min-trailing-silence=0.5\n--endpoint.rule3.min-trailing-silence=0.75\n" +
            "--endpoint.rule4.min-trailing-silence=1.0\n"

        /** Na primeira vez, descompacta o modelo de voz que vem dentro do app. */
        fun abrirModelo(ctx: Context): Model {
            LibVosk.setLogLevel(LogLevel.WARNINGS)
            val pasta = File(ctx.filesDir, "voz-2")
            if (!File(pasta, "ok").exists()) {
                pasta.deleteRecursively()
                pasta.mkdirs()
                ZipInputStream(ctx.assets.open("modelo-voz-pt.zip").buffered()).use { z ->
                    while (true) {
                        val e = z.nextEntry ?: break
                        val nome = e.name.substringAfter('/')
                        if (e.isDirectory || nome.isEmpty()) continue
                        val destino = File(pasta, LUGARES[nome] ?: nome)
                        check(destino.canonicalPath.startsWith(pasta.canonicalPath + File.separator)) { "zip invalido" }
                        destino.parentFile!!.mkdirs()
                        destino.outputStream().use { z.copyTo(it) }
                    }
                }
                File(pasta, "conf/model.conf").writeText(CONFIGURACAO)
                File(pasta, "ok").createNewFile()
            }
            return Model(pasta.path)
        }
    }
}
