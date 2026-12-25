package br.com.safira.cerebro

import br.com.safira.dados.ListaJw
import java.text.Normalizer

/** Dia pedido num alarme ou lembrete: daqui a [mais] dias, ou no proximo dia da [semana] (1 domingo ... 7 sabado), ou [repete] nesses dias. */
data class Dia(val mais: Int = 0, val semana: Int = 0, val repete: String = "")

sealed class Comando {
    object Hora : Comando()
    /** mais: 0 hoje, 1 amanha, -1 ontem. */
    data class Data(val mais: Int = 0) : Comando()
    /** dia: 0 hoje, 1 amanha...; -1 = a semana toda. diaSemana: 1 domingo ... 7 sabado, ou 0. */
    data class Clima(val dia: Int, val chuva: Boolean, val cidade: String?, val diaSemana: Int = 0) : Comando()
    data class Timer(val segundos: Int) : Comando()
    /** Sem hora, a Safira pergunta. */
    data class Alarme(val hora: Int?, val minuto: Int = 0, val dia: Dia = Dia()) : Comando()
    data class Lembrete(val texto: String, val hora: Int?, val minuto: Int = 0, val emSegundos: Int? = null, val dia: Dia = Dia()) : Comando()
    data class Soneca(val minutos: Int) : Comando()
    object QuantoFalta : Comando()
    object CancelarTimer : Comando()
    /** tipo: "alarme" ou "lembrete". Com hora, so o daquela hora; sem hora e sem [todos], so se houver um. */
    data class Cancelar(val tipo: String, val todos: Boolean, val hora: Int? = null, val minuto: Int = 0) : Comando()
    object LerAlarmes : Comando()
    object Spotify : Comando()
    data class SpotifyBusca(val oQue: String) : Comando()
    /** Uma lista de musicas do jw.org; [qual]: o numero ou o nome de uma delas, se a pessoa disse. */
    data class ClipesJw(val lista: ListaJw = ListaJw.CLIPES, val qual: String = "") : Comando()
    object Pausar : Comando()
    object Continuar : Comando()
    object Proxima : Comando()
    object Anterior : Comando()
    object QualMusica : Comando()
    object Parar : Comando()
    /** [sentido]: 1 se disse "aumente 20", sem "para"; -1 se disse "abaixe 20"; 0 se o numero e mesmo o volume final. */
    data class Volume(val porCento: Int, val sentido: Int = 0) : Comando()
    /** Tantos pontos, de 0 a 100, para cima ou para baixo. */
    data class VolumePasso(val pontos: Int) : Comando()
    object VolumeAtual : Comando()
    data class ListaPor(val itens: List<String>) : Comando()
    data class ListaTirar(val item: String) : Comando()
    object ListaLer : Comando()
    object ListaLimpar : Comando()
    data class Tema(val qual: String) : Comando()
    /** [nome]: a voz pedida, ou vazio para a proxima da lista. */
    data class Voz(val nome: String = "") : Comando()
    data class Tela(val qual: Int) : Comando()
    data class Abrir(val app: String) : Comando()
    object Ajustes : Comando()
    data class Conta(val fala: String) : Comando()
    object Piada : Comando()
    object Noticias : Comando()
    object Ajuda : Comando()
    data class Conversa(val tipo: String) : Comando()
    data class Pergunta(val texto: String) : Comando()
    object Nada : Comando()

    /** Pedidos que podem continuar ("me acorde às sete... e meia"): vale esperar um pouco mais antes de responder. */
    val podeContinuar get() = this is Clima || this is Alarme || this is Lembrete || this is Timer || this is Cancelar || this is SpotifyBusca ||
        this is VolumePasso || this is Volume || this is Conta || this is ListaPor || this is Abrir || this is ClipesJw
}

/** Entende o pedido sem internet. O que nao for comando conhecido vira Pergunta. */
object Interprete {

    /** Frases que o reconhecedor offline conhece de antemao; so palavras do vocabulario dele. */
    val FRASES = listOf(
        "que horas são", "me diga as horas", "qual é a hora", "que dia é hoje", "que dia é amanhã", "qual é a data de hoje",
        "qual é a previsão do tempo", "qual é a previsão do tempo para hoje", "qual é a previsão do tempo para amanhã",
        "previsão do tempo para a semana", "como está o tempo", "como está o tempo hoje", "vai chover hoje", "vai chover amanhã",
        "qual é a temperatura", "quantos graus está fazendo",
        "tocar pati vai", "tocar esporte vai", "tocar pote vai", "tocar esporte faz", "toca o pati vai", "toque o pati vai",
        "abrir pati vai", "abrir esporte vai", "pausar pati vai", "pausar esporte vai", "pausar o esporte vai", "parar esporte vai",
        "parar o esporte vai", "continuar esporte vai", "fechar esporte vai", "tocar música", "toca uma música", "toque uma música", "coloca uma música",
        "tocar a última música", "tocar minha lista", "toque os clipes musicais do site jota dá brilho",
        "toque os clipes musicais do site jota", "tocar os clipes musicais do site jota dá brilho",
        "toca os clipes musicais", "tocar clipes musicais", "tocar os clipes do jota dá brilho",
        "tocar as músicas do jota dá brilho", "toque as músicas do site jota dá brilho", "mostrar os vídeos do jota dá brilho",
        "toque os cânticos em coral do jota dá brilho", "tocar os cânticos em coral", "toque as músicas internacionais do jota dá brilho",
        "tocar músicas internacionais", "toque os cânticos do jota dá brilho", "tocar os cânticos", "tocar o cântico número cinco", "toque o cântico vinte",
        "tocar os cânticos das reuniões", "tocar os cânticos instrumentais", "toque as músicas para crianças do jota dá brilho", "tocar as melodias do reino",
        "próximo cântico",
        "pausar", "pausa", "pausar a música", "pare", "parar", "pare a música", "para", "continuar", "continua", "continuar a música",
        "próxima", "próxima música", "pular música", "música anterior", "voltar música", "que música é essa",
        "próximo clipe", "clipe anterior", "parar o clipe", "fechar o vídeo", "fechar os clipes",
        "aumente o volume", "aumentar o volume", "aumenta o volume", "abaixe o volume", "abaixar o volume", "abaixa o volume",
        "diminua o volume", "diminuir o volume", "volume máximo", "volume mínimo", "sem som", "mais alto", "mais baixo",
        "abaixe o volume para vinte por cento", "abaixe o volume pra trinta por cento", "abaixa o volume pra vinte", "abaixa o volume para quarenta por cento",
        "diminua o volume para dez por cento", "aumente o volume para sessenta por cento", "aumente o volume pra setenta por cento",
        "aumenta o volume pra oitenta", "aumenta o volume para noventa por cento", "aumente o volume para cem por cento",
        "abaixe para vinte", "abaixe pra trinta por cento", "abaixa pra vinte", "aumente para cinquenta", "aumente pra sessenta por cento", "aumenta pra setenta",
        "volume cem", "volume em cem", "volume cem por cento", "volume em cem por cento", "aumente para cem", "aumenta para cem", "aumente pra cem por cento",
        "aumente o volume para cem", "aumenta o volume para cem", "coloque o volume em cem por cento", "volume no máximo", "volume em cinquenta",
        "volume dez", "volume trinta", "volume quarenta", "volume sessenta", "volume setenta", "volume oitenta", "volume noventa",
        "coloque o volume em quarenta por cento", "volume em trinta por cento", "volume cinquenta por cento", "volume vinte", "qual é o volume",
        "vinte e um por cento", "trinta e dois por cento", "quarenta e três por cento", "cinquenta e quatro por cento", "sessenta e cinco por cento",
        "setenta e seis por cento", "oitenta e sete por cento", "noventa e oito por cento", "vinte e nove por cento", "vinte e cinco por cento",
        "volume trinta e cinco", "volume quarenta e cinco", "volume cinquenta e cinco", "volume setenta e cinco", "volume oitenta e cinco", "volume noventa e cinco", "cinco por cento", "quinze por cento",
        "modo claro", "modo escuro", "tema claro", "tema escuro", "modo automático",
        "coloque um time de cinco minutos", "coloca um time de dez minutos", "criar um time de uma hora",
        "quanto tempo falta", "cancelar o time", "cancelar o alarme", "cancelar os alarmes", "quais são os meus alarmes",
        "desligar o alarme", "cancelar o lembrete", "cancelar os lembretes", "quais são os meus lembretes", "soneca",
        "me acorde às sete horas", "me acorda às seis e meia", "colocar alarme para as oito horas da manhã",
        "um dois três quatro cinco seis sete oito nove dez onze doze treze quatorze quinze dezesseis dezessete dezoito dezenove",
        "vinte trinta quarenta cinquenta sessenta", "e meia", "minutos", "horas", "segundos", "da manhã", "da tarde", "da noite",
        "mostrar as fotos", "mostrar o relógio", "mostrar a previsão do tempo", "voltar para o relógio", "abrir ajustes",
        "volte para o relógio", "volta para o relógio", "volte para a tela inicial", "volta para a tela inicial", "voltar para a tela inicial", "tela inicial",
        "mostre as fotos", "mostra as fotos", "mostre o relógio", "mostra o relógio", "mostre a previsão do tempo", "abra os ajustes",
        "pause", "pause a música", "pausa a música", "pause o esporte vai", "desligue a música", "desliga a música", "continue", "continue a música", "continua a música",
        "pule essa música", "pula essa música", "passe essa música", "troque de música", "muda de música", "volte a música", "volta a música",
        "abra o esporte vai", "abre o esporte vai", "abra o pati vai", "toque pati vai", "toca pati vai", "toque música", "toque esporte vai", "toca esporte vai",
        "abaixe a música", "abaixa a música", "aumente a música", "aumente o som", "abaixe o som", "abaixe o volume da música", "aumente o volume da música",
        "desligue o alarme", "desliga o alarme", "pare o alarme", "cancele o alarme", "cancele o time",
        "conte uma piada", "conta uma piada", "quais são as notícias de hoje", "notícias", "o que você sabe fazer", "ajuda",
        "o que tem na lista de compras", "limpar a lista de compras", "bom dia", "boa tarde", "boa noite",
        "trocar de voz", "mudar a voz", "troque de voz", "voz clara", "voz suave", "voz jovem", "voz doce", "voz calma", "voz madura", "obrigado", "obrigada", "quem é você", "tudo bem com você",
        "você está me ouvindo", "tchau", "cancelar",
        "quanto é dois mais dois", "quanto é dez mais quinze", "quanto é vinte menos cinco", "quanto é cinco vezes quatro", "quanto é três vezes seis",
        "quanto é cem dividido por dois", "quanto é trinta dividido por três", "quanto dá cinco vezes dez",
        "abaixe o volume para quinze", "abaixe o volume para dez", "aumente o volume para vinte e cinco", "volume quinze",
        "coloque um time para dez minutos", "coloque um time de vinte minutos", "coloque um time de trinta minutos", "coloque um time para quinze minutos",
        "toque o cântico cento e dez", "tocar o cântico cento e trinta e cinco", "toque o cântico número oitenta"
    )

    /**
     * Comecos de pergunta. Nao sao comandos: com eles o reconhecedor pequeno percebe que e uma pergunta livre,
     * que vai para o vocabulario completo, em vez de forcar um comando parecido ("onde fica" virava "bom dia").
     */
    val PERGUNTAS = listOf(
        "quem foi", "quem é", "quem era", "quem inventou o", "quem descobriu o", "quem criou", "quem ganhou",
        "o que é", "o que é um", "o que significa", "o que são", "o que aconteceu", "onde fica", "onde nasceu", "quando foi", "quando nasceu",
        "por que", "por que o céu é", "como se faz", "como fazer", "como é que", "quantos anos tem", "quantos dias", "quantas pessoas",
        "quanto custa", "quanto pesa", "qual é o maior", "qual é a maior", "qual é a capital", "qual é o nome", "qual foi",
        "me fale sobre", "me fala sobre", "me explique", "fale sobre"
    )

    /** Montar uma expressao custa mais que usa-la: guarda as que ja foram usadas. */
    private val PRONTAS = java.util.concurrent.ConcurrentHashMap<String, Regex>()
    private fun pronta(r: String) = PRONTAS.getOrPut(r) { Regex(r) }

    private val ACENTOS = Regex("\\p{Mn}+")

    fun simples(s: String): String =
        ACENTOS.replace(Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD), "")
            .replace(Regex("(\\d)[.](\\d{3})(?!\\d)"), "$1$2")
            .replace(Regex("(\\d),(\\d)"), "$1.$2")
            .replace(Regex("(\\d{1,2})[:h](\\d{2})(?!\\d)"), "$1 e $2")
            .replace(Regex("(\\d{1,2})h\\b"), "$1 horas")
            .replace(Regex("(\\d) ?%"), "$1 por cento").replace("porcento", "por cento")
            .replace(Regex("(\\d)\\s*[x×*]\\s*(?=\\d)"), "$1 vezes ")
            .replace(Regex("(\\d)\\s*\\+\\s*(?=\\d)"), "$1 mais ")
            .replace(Regex("(\\d)\\s*[-−]\\s*(?=\\d)"), "$1 menos ")
            .replace(Regex("(\\d)\\s*[÷/]\\s*(?=\\d)"), "$1 dividido por ")
            .replace(Regex("[^a-z0-9. ]"), " ")
            .replace(Regex("\\.(?!\\d)"), " ")
            .replace(Regex("\\s+"), " ").trim()

    private val VALOR = mapOf(
        "zero" to 0, "um" to 1, "uma" to 1, "dois" to 2, "duas" to 2, "tres" to 3, "quatro" to 4, "cinco" to 5, "seis" to 6,
        "sete" to 7, "oito" to 8, "nove" to 9, "dez" to 10, "onze" to 11, "doze" to 12, "treze" to 13, "quatorze" to 14,
        "catorze" to 14, "quinze" to 15, "dezesseis" to 16, "dezessete" to 17, "dezoito" to 18, "dezenove" to 19, "vinte" to 20,
        "trinta" to 30, "quarenta" to 40, "cinquenta" to 50, "sessenta" to 60, "setenta" to 70, "oitenta" to 80,
        "noventa" to 90, "cem" to 100, "cento" to 100, "duzentos" to 200, "trezentos" to 300, "quatrocentos" to 400,
        "quinhentos" to 500, "seiscentos" to 600, "setecentos" to 700, "oitocentos" to 800, "novecentos" to 900
    )

    /** "vinte e cinco" vira "25"; "sete e trinta" continua sendo dois numeros. */
    fun numeros(s: String): String {
        val p = s.split(' ')
        val r = ArrayList<String>()
        var i = 0
        while (i < p.size) {
            // "15 por cento" continua escrito: aqui "cento" nao e cem.
            val porCento = p[i] == "cento" && i > 0 && p[i - 1] == "por"
            if (porCento || VALOR[p[i]] == null && p[i] != "mil") { r.add(p[i++]); continue }
            var total = 0
            var parte = 0
            var ultimo = Int.MAX_VALUE
            while (i < p.size) {
                val j = if (p[i] == "e" && i + 1 < p.size) i + 1 else i
                val v = VALOR[p[j]]
                if (p[j] == "mil" && j == i) {
                    total = (if (parte == 0) 1 else parte) * 1000; parte = 0; ultimo = 1000; i++
                    continue
                }
                if (v == null) break
                val cabe = ultimo == Int.MAX_VALUE || ultimo == 1000 ||
                    (ultimo in 100..900 && v in 1..99) || (ultimo in 20..90 && v in 1..9)
                if (!cabe || (j != i && ultimo == Int.MAX_VALUE)) break
                parte += v; ultimo = v; i = j + 1
            }
            r.add((total + parte).toString())
        }
        return r.joinToString(" ")
    }

    private val CHAMADO = Regex("^((ei|oi|ola|hey|ok|o) )?safiras?\\b ?")
    private val EDUCACAO = Regex("\\b(por favor|por gentileza|faz favor|voce (pode|poderia)|(eu )?(quero|queria|gostaria) (que voce|de)|ai pra mim|pra mim|para mim)\\b ?")

    private val QUERO = Regex("^(eu )?(quero|queria|preciso|vamos|pode) (?=\\w+[aei]r\\b)")

    // "Spotify" nao existe no vocabulario offline: estes sao os sons que ele devolve.
    private const val SOM_SPOTIFY = "(?:e?spoti?f[iy]|e?spoti?fai|spotfy|spotifay|e?spot fai|(?:pati|pote|poti|esporte|esportes|sport|spot)(?: (?:e )?(?:vai|fai|faz|fay|fi))+)"
    private val SPOTIFY = Regex("\\b$SOM_SPOTIFY\\b")
    private val NO_SPOTIFY = Regex(" (?:no|do|na|da|pelo) $SOM_SPOTIFY$")
    private val JW = Regex("\\b(jw|j w|jota (da brilho|dabliu|dablio|w|da blio|da bliu)|jota|jeova|jw ?org)\\b")
    private val TOCAR = "(tocar|toca|toque|tocando|coloca|coloque|colocar|bota|bote|botar|poe|ponha|por|abre|abra|abrir|escutar|ouvir|continua|continue|continuar|passa|passar|mostra|mostrar|mostre)"

    /** "toque os clipes do JW", "os cânticos em coral", "toque o cântico 151", "toque Longe Nunca Mais do JW". */
    private fun musicaJw(s: String, doJw: Boolean): Comando? {
        fun tem(r: String) = pronta("\\b($r)\\b").containsMatchIn(s)
        val manda = pronta("^$TOCAR\\b").containsMatchIn(s)
        val eDeLa = tem("clipes?|videoclipes?") || doJw && (manda || tem("musicas?|musicais|videos?|canticos?")) ||
            (manda || pronta("^(os |um )?canticos?\\b").containsMatchIn(s)) && tem("canticos?|melodias? do reino") || manda && tem("musicas? internaciona(l|is)")
        if (!eDeLa) return null
        val lista = when {
            tem("videos?|assistir|ver|mostra|mostre|mostrar") -> ListaJw.VIDEOS
            tem("cora(l|is)|coro") -> ListaJw.CORAL
            tem("internaciona(l|is)") -> ListaJw.INTERNACIONAIS
            tem("criancas?|infanti(l|s)") -> ListaJw.CRIANCAS
            tem("melodias?") -> ListaJw.MELODIAS
            tem("instrumenta(l|is)|orquestra") -> ListaJw.INSTRUMENTAIS
            tem("reuniao|reunioes|congregacao") -> ListaJw.REUNIOES
            tem("canticos?") -> ListaJw.CANTADOS
            else -> ListaJw.CLIPES
        }
        // O que sobrar e o numero ou o nome de uma musica. "Um cântico" nao e o de numero 1.
        val n = numeros(s.replace(Regex("\\b(umas?|uns|um(?= (canticos?|clipes?|videos?|hinos?|som|d[oae]|n[oa])\\b))\\b ?"), ""))
        val qual = SOBRA_JW.replace(JW.replace(n, " "), " ").replace(Regex("\\s+"), " ").trim()
        return Comando.ClipesJw(lista, qual)
    }

    private val SOBRA_JW = Regex("\\b($TOCAR|assistir|ver|quero|[oa]s?|uma?s?|uns|d?[eo]s?|d[ao]s?|n[ao]s?|em|pra|para|com|por|favor|site|org|ponto|ai|agora|tod[oa]s|numero|" +
        "musicas?|musicais|clipes?|videoclipes?|videos?|canticos?|hinos?|cora(l|is)|coro|internaciona(l|is)|criancas?|infanti(l|s)|melodias?|reino|" +
        "instrumenta(l|is)|orquestra|cantad[oa]s?|vers(ao|oes)|reuniao|reunioes|congregacao)\\b")

    private const val AUMENTA = "aumenta|aumente|aumentar|sobe|suba|subir|levanta|levante"
    private const val ABAIXA = "abaixa|abaixe|abaixar|baixa|baixe|baixar|diminui|diminua|diminuir|reduz|reduza|reduzir|desce|desca"
    private val SEM_PESO = Regex("\\b(d?[oa]s?|n[oa]|uma|bem|ai|agora|volume|som|musica|audio|video|clipe|caixa|tablet|$SOM_SPOTIFY)\\b")

    /** "abaixe o volume pra 20%", "aumente pra 35", "abaixa a música", "volume 50", "mais alto". O numero vai de 0 a 100. */
    private fun volume(dito: String, confiavel: Boolean): Comando? {
        // "Cem" soa igual a "sem", e "para" as vezes sai "parar": "aumente o volume parar sem".
        val falaDele = pronta("\\b(volume|$AUMENTA|$ABAIXA)\\b").containsMatchIn(dito)
        val sem = if (pronta("\\b($AUMENTA)\\b").containsMatchIn(dito)) "\\bsem( som)?\\b" else "\\bsem\\b(?! (som|barulho|volume|audio))"
        val s = if (falaDele) dito.replace(pronta("\\bparar\\b"), "para").replace(pronta(sem), "cem") else dito
        // "Um pouco" nao e o numero 1.
        val n = numeros(s.replace(Regex("\\b(um )?(pouco|pouquinho|bocado)\\b ?"), "").trim())
        fun tem(r: String) = pronta("\\b($r)\\b").containsMatchIn(s)
        if (pronta("^(qual|quanto|quantos|quantas|em quanto|como|o que|por que|quando|quem|onde)\\b").containsMatchIn(s))
            return if (pronta("^(qual (e )?o volume|(em )?quanto (esta|ta) o (volume|som))( atual| agora| do som| da musica| do tablet| da caixa)*$").matches(s)) Comando.VolumeAtual else null
        if (!tem("volume")) {
            if (pronta("^((fica|ficar|fique|deixa|deixe|deixar) )?((no|em) )?(mudo|sem som)$|^(tira|tire|tirar) (todo )?o som$").matches(s)) return Comando.Volume(0)
            // Sem dizer "volume", so vale se nao sobrar nada de outro assunto: "abaixa a temperatura pra 20" nao e com ele.
            val resto = SEM_PESO.replace(n, " ").replace(Regex("\\s+"), " ").trim()
            val poe = "coloca|coloque|colocar|bota|bote|botar|poe|ponha|deixa|deixe|deixar"
            if (!pronta("^(($AUMENTA|$ABAIXA)( (para|pra|pro|ate|em|mais|menos|por))*( (\\d+|maximo|minimo|talo|metade))?( por cento)?|((fala|fale|falar|toca|toque|$poe) )?mais (alto|baixo)|" +
                    "(($poe) )?((para|pra|pro|ate|em) )*(\\d+ por cento|maximo|minimo|talo|metade))$").matches(resto)) return null
        }
        if (tem("maximo|no talo")) return Comando.Volume(100)
        if (tem("minimo")) return Comando.Volume(10)
        if (tem("metade")) return Comando.Volume(50)
        if (tem("sem som|mudo")) return Comando.Volume(0)
        val sentido = if (tem(AUMENTA)) 1 else if (tem(ABAIXA)) -1 else 0
        // "de 50 para 20": vale o que vem depois de "para".
        pronta("\\b(?:para|pra|pro|ate|no) (?:o |os |uns )?(\\d+)").find(n)?.let { return Comando.Volume(it.groupValues[1].toInt().coerceIn(0, 100)) }
        pronta("(?:\\b(em|mais|menos|por) (?:uns )?)?\\b(\\d+)").find(n)?.let {
            val v = it.groupValues[2].toInt().coerceIn(0, 100)
            return if (sentido != 0 && it.groupValues[1].isNotEmpty()) Comando.VolumePasso(v * sentido) else Comando.Volume(v, sentido)
        }
        // "abaixe o volume pra...": o numero ainda vem.
        if (!confiavel && pronta("\\b(para|pra|pro|ate|em)$").containsMatchIn(s)) return Comando.Nada
        return if (sentido != 0) Comando.VolumePasso(10 * sentido) else if (tem("baixo|menos")) Comando.VolumePasso(-10) else if (tem("alto|mais")) Comando.VolumePasso(10) else null
    }

    fun entender(fala: String, confiavel: Boolean = true): Comando {
        val comando = fala.trim().startsWith("/")
        var s = simples(fala)
        s = CHAMADO.replaceFirst(s, "")
        s = QUERO.replaceFirst(EDUCACAO.replace(s, "").trim(), "")
        if (s.isEmpty()) return Comando.Nada
        val n = numeros(s)
        fun tem(r: String) = pronta("\\b($r)\\b").containsMatchIn(s)
        fun so(r: String) = pronta("^($r)$").matches(s)

        // Parar vale mais que tudo.
        if (so("(pare|para|parar|chega|silencio|quieta|cala a boca|fica quieta|cancela|cancelar|desliga|desligar|deixa pra la|nada nao|sair|fechar|fecha)( tudo| isso| ai)?")) return Comando.Parar

        // Conversa curta
        if (so("(muito )?(obrigad[oa]|valeu|brigad[oa])( safira| viu)?")) return Comando.Conversa("obrigado")
        if (so("(oi|ola|bom dia|boa tarde|boa noite)( safira)?")) return Comando.Conversa("cumprimento")
        if (so("(tchau|ate logo|ate mais|ate amanha|ate depois)( safira)?")) return Comando.Conversa("tchau")
        if (so("(voce )?((ta|esta) (me )?(ouvindo|escutando)( bem)?|(ta|esta) ai|me (ouve|escuta)|(ta|esta) (ligada|funcionando))( voce)?")) return Comando.Conversa("ouvindo")
        if (so("((eu )?(te amo|gosto de voce|adoro voce|te adoro)|voce e (linda|bonita|legal|demais|incrivel|esperta|inteligente|maravilhosa|a melhor))")) return Comando.Conversa("elogio")
        if (so("quem (e|foi) (que )?te (criou|fez)|quantos anos voce tem|voce e (um robo|uma pessoa|humana|real|de verdade)|onde voce mora")) return Comando.Conversa("quem")
        if (so("(oi )?(tudo bem|como vai|como voce esta|como vai voce|tudo bom|ta tudo bem|esta tudo bem)( com voce)?( hoje)?")) return Comando.Conversa("tudo bem")
        if (so("(quem e voce|qual (e )?o? ?seu nome|como voce (se )?chama|quem te (criou|fez)|voce e a alexa)")) return Comando.Conversa("quem")
        if (so("(ajuda|me ajuda|o que (e que )?voce (sabe|pode|consegue)? ?(faz|fazer)|quais (sao )?(os )?(seus )?comandos)")) return Comando.Ajuda

        // Lista de compras
        if (tem("lista( de compras| do mercado)?") && !tem("tocar|toca|toque|playlist")) {
            Regex("^(adiciona|adicione|adicionar|coloca|coloque|colocar|poe|ponha|por|bota|bote|botar|inclui|inclua|anota|anote|acrescenta|acrescente) (.+?) (na|a|em|para a|pra) (minha )?lista\\b.*$")
                .find(s)?.let { m -> return Comando.ListaPor(itens(original(fala, s, m.groups[2]!!.range))) }
            Regex("^(tira|tire|tirar|remove|remova|remover|risca|risque|apaga|apague|apagar) (.+?) (da|na) (minha )?lista\\b.*$")
                .find(s)?.let { m -> return Comando.ListaTirar(original(fala, s, m.groups[2]!!.range).removeArtigo()) }
            if (tem("limpa|limpe|limpar|apaga|apague|apagar|esvazia|esvaziar|zera|zerar")) return Comando.ListaLimpar
            if (confiavel || tem("tem|ler|leia|le|mostra|mostrar|qual|quais|diga")) return Comando.ListaLer
        }

        // Lembrete
        Regex("^(me lembra|me lembre|lembre me|me lembrar|lembrar|cria(r)? (um )?lembrete|lembrete|novo lembrete)\\b ?(de |da |do |das |dos |para |pra |que )?(.*)$").find(s)?.let { m ->
            return lembrete(fala, s, m.groups[5]!!.range)
        }

        // Timer e alarme
        val falaDeTimer = tem("timer|time|taimer|taime|tima|temporizador|cronometro|contagem")
        val falaDeLembrete = tem("lembretes?")
        val falaDeAlarme = tem("alarmes?|despertador(es)?|me (acorda|acorde|acordar|desperta|desperte)|acordar")
        if ((falaDeTimer || falaDeAlarme || falaDeLembrete) && Regex("^(cancela|cancele|cancelar|desliga|desligue|desligar|desativa|desative|desativar|apaga|apague|apagar|remove|remova|remover|exclui|exclua|excluir|tira|tire|tirar|para|pare|parar)\\b").containsMatchIn(s)) {
            if (falaDeTimer) return Comando.CancelarTimer
            val hora = horario(n)
            return Comando.Cancelar(if (falaDeLembrete) "lembrete" else "alarme", tem("todos|todas|tudo|alarmes|lembretes|despertadores"), hora?.first, hora?.second ?: 0)
        }
        if (tem("soneca") || so("(adia|adiar|adie|mais (um )?(pouco|pouquinho)|(so )?mais \\w+ minut(os?|inhos?))")) return Comando.Soneca(duracao(n)?.let { (it / 60).coerceAtLeast(1) } ?: 10)
        if (tem("quanto (tempo )?falta|quanto tempo resta")) return Comando.QuantoFalta
        val d = duracao(n)
        if (falaDeTimer) return if (d != null) Comando.Timer(d) else if (confiavel) Comando.QuantoFalta else Comando.Nada
        if (falaDeLembrete) return Comando.LerAlarmes
        if (falaDeAlarme) {
            if (d != null && tem("em|daqui") && !tem("as")) return Comando.Timer(d)
            val quando = dia(s, true).first
            horario(n)?.let { (h, m, certo) ->
                val acordar = tem("me (acorda|acorde|acordar|desperta|desperte)|acordar|despertador")
                return Comando.Alarme(if (!certo && !acordar && h in 1..5) h + 12 else h, m, quando)
            }
            if (Regex("^(me |acordar|coloca|coloque|colocar|marca|marque|marcar|cria|crie|criar|poe|ponha|bota|bote|botar|novo|liga|ligar|programa|programar|ativa|ativar)").containsMatchIn(s)) return Comando.Alarme(null, 0, quando)
            return Comando.LerAlarmes
        }
        // De longe a palavra "timer" costuma sumir: "coloque um... cinco minutos".
        if (d != null && Regex("^(coloca|coloque|colocar|bota|bote|botar|cria|crie|criar|poe|ponha|por)( 1| um| uma| de| por| para| pra)* \\d+ (minutos?|segundos?|horas?)\\b").containsMatchIn(n)) return Comando.Timer(d)
        if (d != null && Regex("^(conta|conte|marca|marque|cronometra|me avisa|me avise|avisa|avise|me chama|me chame)\\b").containsMatchIn(s)) return Comando.Timer(d)

        volume(s, confiavel)?.let { return it }

        // Musica e clipes
        val coisa = "((a|o|os|as|de|esse|essa|esses|essas|este|esta) )?(musicas?|clipes?|videos?|videoclipes?|faixas?|canticos?|$SOM_SPOTIFY)"
        // "próxima música no Spotify": o nome do app no fim nao muda o pedido.
        val semApp = NO_SPOTIFY.replace(s, "")
        fun controle(r: String) = so(r) || pronta("^($r)$").matches(semApp)
        if (controle("(pausa|pausar|pause|da (uma )?pausa)( (n)?$coisa)?")) return Comando.Pausar
        if (controle("(para|pare|parar|desliga|desligue|desligar|fecha|feche|fechar|tira|tire|tirar|sai|sair|encerra|encerrar) (d)?($coisa|de tocar( $coisa)?)") || controle("(para|pare|parar|desliga|desligue|desligar)( o som)?")) return Comando.Parar
        if (controle("(a |o )?(proxim[ao]|seguinte)( $coisa)?") || controle("(pula|pular|pule|passa|passar|passe|troca|trocar|troque|muda|mudar|mude|avanca|avancar|avance) $coisa") ||
            controle("(toca|toque|tocar|vai|passa|passar|passe|pula|pular|pule|coloca|bota) (para |pra )?(a |o )?(proxim[ao]|outr[ao])( $coisa)?")) return Comando.Proxima
        if (controle("(a |o )?($coisa )?anterior") || controle("(volta|voltar|volte|toca|tocar|toque) (uma |um |pra |para )?((a|o) )?($coisa|anterior)( anterior)?") && tem("volta|voltar|volte|anterior")) return Comando.Anterior
        if (tem("que musica e (essa|esta)|qual (e )?(o nome )?(d?essa|d?esta) musica|quem (ta|esta) cantando|quem canta (essa|esta)( musica)?|que musica (ta|esta) tocando")) return Comando.QualMusica
        if (controle("(continua|continue|continuar|retoma|retomar|despausa|despausar|volta a tocar|play|da play)( (n)?$coisa)?( tocar| tocando)?")) return Comando.Continuar
        val doJw = JW.containsMatchIn(s)
        if (doJw && tem("library|laibrari|livraria|biblioteca|aplicativo|app")) return Comando.Abrir("JW Library")
        if (!SPOTIFY.containsMatchIn(s)) musicaJw(s, doJw)?.let { return it }
        val pedeSpotify = SPOTIFY.containsMatchIn(s) && !tem("volume")
        val toque = Regex("^$TOCAR\\b ?(.*)$").find(s)
        val querOuvir = toque != null && !tem("volume") &&
            (Regex("^(tocar|toca|toque|escutar|ouvir)\\b").containsMatchIn(s) || tem("musicas?|playlist|um som|louvor(es)?|hinos?|cancao|cancoes"))
        if (pedeSpotify || querOuvir) {
            val faixa = toque?.groups?.get(2)
            if (faixa != null) {
                val pedido = SPOTIFY.replace(faixa.value, " ")
                    .replace(Regex("\\b(no|do|na|pelo|o|a|os|as|um|uma|umas|uns|de|em|minha|minhas|meu|ultima|ultimo|playlist|lista|musicas?|som|para tocar|que (eu )?(estava|tava) (ouvindo|escutando|tocando)|que tava|alguma( coisa)?|qualquer)\\b"), " ")
                    .trim()
                if (pedido.isNotEmpty()) {
                    if (!confiavel && !pedeSpotify && pedido.length < 4) return Comando.Nada
                    return Comando.SpotifyBusca(original(fala, s, nomeDaMusica(s, faixa.range.first)))
                }
            }
            return Comando.Spotify
        }

        val timbre = br.com.safira.Ajustes.VOZES.firstOrNull { tem(it.nome) }?.nome
        if (tem("voz") && (timbre != null && !tem("alta|baixa") || tem("troca|trocar|troque|muda|mudar|mude|outra|melhora|melhorar|melhore"))) return Comando.Voz(timbre ?: "")

        // Aparencia e telas
        if (tem("modo|tema|tela|fundo|visual") && tem("claro|clara|light|branco|normal|dia")) return Comando.Tema("claro")
        if (tem("modo|tema|tela|fundo|visual") && tem("escuro|escura|dark|preto|noturno")) return Comando.Tema("escuro")
        if (tem("modo|tema") && tem("automatico|auto")) return Comando.Tema("auto")
        if (tem("ajustes|configuracoes|configuracao|configurar")) return Comando.Ajustes
        if (so("volta|voltar|volte|inicio|(a )?(tela|pagina) ((d[aeo]s?) )?(inicial|inicio|principal|relogio|horas?)")) return Comando.Tela(0)
        if (so("(a )?tela d[aeo]s? (fotos?|paisagens|animais)")) return Comando.Tela(2)
        if (so("(a )?(proxima|outra) foto|(muda|mudar|mude|troca|trocar|troque|passa|passar|pula|pular) (a |de |essa )?foto")) return Comando.Tela(2)
        if (Regex("^(mostra|mostrar|mostre|abre|abra|abrir|ver|quero ver|volta|voltar|volte|vai|ir|coloca|coloque|colocar|bota|bote|botar|poe|ponha)\\b").containsMatchIn(s)) {
            if (tem("fotos?|paisage(m|ns)|animais|bichos|imagens")) return Comando.Tela(2)
            if (tem("relogio|horas?|inicio|(tela|pagina) (inicial|principal)")) return Comando.Tela(0)
        }

        // Hora e data
        if (tem("que horas?( e| sao| tem)?|(diga|diz|dizer|fala|fale|falar) (as horas|a hora)|qual (e )?a hora|hora certa|horas sao") && !tem("abre|fecha|comeca|jogo|em (londres|nova york|paris|toquio|lisboa|portugal)")) return Comando.Hora
        if (so("(as )?horas")) return Comando.Hora
        if (tem("que dia (e|foi|sera|vai ser|cai|da semana|estamos)|que dia$|dia e hoje|dia quanto|(qual )?(e )?a data( de hoje)?|dia da semana|(em )?que (mes|ano) (e|estamos|nos)") && !tem("natal|pascoa|carnaval|feriado|aniversario|maes|pais"))
            return Comando.Data(if (tem("depois de amanha")) 2 else if (tem("amanha")) 1 else if (tem("anteontem")) -2 else if (tem("ontem")) -1 else 0)

        // Clima
        val explicacao = Regex("^(o que (e|sao|significa)|quem|por que|porque|como (se )?(forma|funciona|surge))\\b").containsMatchIn(s)
        if (!explicacao && (tem("previsao|clima|temperatura|graus|chover|chuva|chove|chovendo|guarda chuva|garoa|(fazer|fazendo|vai ter|tem) sol|sol (hoje|amanha)|calor|frio|nublado") || tem("(como|qual|que).* tempo|tempo (hoje|amanha|la fora)|^tempo$"))) {
            val chuva = tem("chover|chuva|chove|chovendo|guarda chuva|garoa")
            val semana = SEMANA.entries.firstOrNull { (k, _) -> tem(k) }?.value ?: 0
            val dia = when {
                tem("depois de amanha") -> 2
                tem("amanha") -> 1
                tem("semana|proximos dias") -> -1
                else -> 0
            }
            val cidade = Regex("\\b(?:em|no|na|de|do|da) (?!casa|hoje|amanha|agora|sabado|domingo|segunda|terca|quarta|quinta|sexta|fim|semana|proxim|tempo|dia|manha|tarde|noite|madrugada|chuva|chover|rua|cidade|minha|nossa|regiao|aqui|la |fazer|hora|momento|graus|clima|temperatura|calor|frio)([a-z][a-z ]{2,}?)(?= (?:hoje|amanha|agora|depois|no|na|essa|esta|esse|nessa|nesse|neste|nesta|para|pra|vai|as|a noite|a tarde|de manha|de tarde|de noite)\\b|$)").find(s)
            return Comando.Clima(dia, chuva, cidade?.let { original(fala, s, it.groups[1]!!.range) }, if (dia == 0) semana else 0)
        }

        // Contas
        conta(n)?.let { return Comando.Conta(it) }

        if (tem("piada|me faz(er)? rir|algo engracado")) return Comando.Piada
        if (tem("noticias?|manchetes?|novidades de hoje")) return Comando.Noticias

        if (confiavel) Regex("^(coloca|coloque|colocar|bota|bote|botar|poe|ponha) (?=.{3})").find(s)
            ?.let { return Comando.SpotifyBusca(original(fala, s, nomeDaMusica(s, it.range.last + 1))) }
        Regex("^(abre|abra|abrir|inicia|iniciar|inicie) (o |a |os |as )?(app |aplicativo )?(do |da )?(.+)$").find(s)
            ?.let { m -> return Comando.Abrir(original(fala, s, m.groups[5]!!.range)) }

        if (comando) return Comando.Nada
        val pergunta = Regex("^(quem|o que|que|qual|quais|quando|onde|aonde|por que|porque|como|quant[oa]s?|me (fala|fale|conta|conte|explica|explique|diga|diz)|explica|explique|pesquisa|pesquise|procura|procure|fale sobre|fala sobre|traduz|traduza|existe|sera que|voce (sabe|acha|conhece))\\b").containsMatchIn(s)
        if (pergunta || confiavel) return Comando.Pergunta(CHAMADO_ORIGINAL.replaceFirst(fala.trim(), "").trim())
        return Comando.Nada
    }

    private val CHAMADO_ORIGINAL = Regex("^((ei|oi|ol[aá]|hey|ok|[oó])[, ]+)?safiras?\\b[,.!? ]*", RegexOption.IGNORE_CASE)
    private val SEMANA = linkedMapOf("domingo" to 1, "segunda" to 2, "terca" to 3, "quarta" to 4, "quinta" to 5, "sexta" to 6, "sabado" to 7)

    private val ANTES_DO_NOME = Regex(
        "^(?:(?:um|uma|umas|uns|alguma|algumas|a|o|as|os|minha|minhas|meu) )?(?:(?:ultima |ultimo )?(?:musicas?|cancao|cancoes|som|playlist|lista|louvor(?:es)?|hinos?|album|disco|banda|cantora?|dupla)(?: (?:do|da|de|dos|das|com|chamada?|que se chama))?(?: (?:cantora?|banda|dupla))? )?(?:(?:o|a|os|as) (?=\\w+ \\w))?"
    )
    private val DEPOIS_DO_NOME = Regex(" ?\\b(no|do|na|pelo|o|ai|para tocar|pra tocar|para mim)\\s*$")

    /** Onde esta o nome da musica ou do artista em "toca uma musica do roberto carlos no spotify". */
    private fun nomeDaMusica(s: String, de: Int): IntRange {
        var a = de
        var b = SPOTIFY.find(s, de)?.let { if (it.range.last >= s.length - 3) it.range.first else null } ?: s.length
        while (true) DEPOIS_DO_NOME.find(s.substring(a, b))?.let { b = a + it.range.first } ?: break
        val curto = a + (ANTES_DO_NOME.find(s.substring(a, b))?.value?.length ?: 0)
        if (b - curto >= 2) a = curto
        while (b > a && s[b - 1] == ' ') b--
        return a until b
    }

    private const val D = "(?:domingo|segunda|terca|quarta|quinta|sexta|sabado)s?(?: feiras?)?"
    private val REPETE = listOf(
        Regex("\\b(todo (santo )?dia|todos os dias|diariamente)\\b") to "1234567",
        Regex("\\b((de |da )?segunda a sexta( feira)?|(nos |em |todos os )?dias? (uteis|util|de semana)|durante a semana)\\b") to "23456",
        Regex("\\b((todo|todos os|nos|no) )?(fim|fins|finais) de semana\\b") to "17"
    )
    private val TODA = Regex("\\b(?:todas as|todos os|toda|todo) $D(?:(?: e)?(?: todas as| todos os| toda| todo| na| no| as| aos| a| o)? $D)*\\b")
    private val EM_DIAS = listOf(Regex("\\bdepois de amanha\\b") to 2, Regex("\\bamanha( cedo)?\\b") to 1)
    private val DIA_SOLTO = Regex("\\b$D(?: que vem)?\\b")
    // Num lembrete o dia pode fazer parte do texto ("almoco de domingo"): so vale com "no", "na", "nesta"...
    private val DIA_PRESO = Regex("(?:^|\\b(?:n[ao] proxim[ao]|proxim[ao]|n[ao]|nest[ae]|ness[ae]|est[ae]|ess[ae]) )$D(?: que vem)?\\b|(?<!de )\\b$D(?: que vem)?(?= (?:as|a uma|ao meio) )")

    /** Dia pedido num alarme ou lembrete, e as palavras que disseram isso. */
    fun dia(s: String, solto: Boolean): Pair<Dia, IntRange?> {
        fun dias(t: String) = SEMANA.filter { (k, _) -> t.contains(k) }.values.joinToString("")
        for ((r, q) in REPETE) r.find(s)?.let { return Dia(repete = q) to it.range }
        TODA.find(s)?.let { return Dia(repete = dias(it.value)) to it.range }
        for ((r, q) in EM_DIAS) r.find(s)?.let { return Dia(mais = q) to it.range }
        (if (solto) DIA_SOLTO else DIA_PRESO).find(s)?.let { return Dia(semana = dias(it.value)[0] - '0') to it.range }
        return Dia() to null
    }

    /** Junta a resposta de "Para que horas?" ao pedido que ficou pela metade. */
    fun completar(p: Comando, resposta: String): Comando {
        if (p is Comando.Lembrete && p.texto.isEmpty())
            return entender("me lembre de $resposta").let { if (it is Comando.Lembrete && it.dia == Dia()) it.copy(dia = p.dia) else it }
        val s = simples(resposta)
        val n = numeros(s)
        val dia = dia(s, true).first.takeIf { it != Dia() }
        val espera = duracao(n)?.takeIf { Regex("\\b(daqui|em|dentro)\\b").containsMatchIn(s) || !n.contains("hora") }
        val hora = horario("as $n") ?: horario(n)
        return when {
            p is Comando.Lembrete && espera != null -> p.copy(emSegundos = espera)
            p is Comando.Alarme && espera != null -> Comando.Timer(espera)
            hora == null -> entender(resposta)
            p is Comando.Lembrete -> p.copy(hora = if (!hora.third && hora.first in 1..6) hora.first + 12 else hora.first, minuto = hora.second, dia = dia ?: p.dia)
            p is Comando.Alarme -> p.copy(hora = hora.first, minuto = hora.second, dia = dia ?: p.dia)
            else -> entender(resposta)
        }
    }

    /** Devolve o trecho como foi falado (com acentos), contando palavras a partir do fim. */
    private fun original(fala: String, s: String, trecho: IntRange): String {
        val antes = s.substring(0, trecho.first).split(' ').count { it.isNotBlank() }
        val tamanho = s.substring(trecho).trim().split(' ').size
        val depois = s.split(' ').size - antes - tamanho
        val palavras = fala.replace(Regex("[,.!?;/\"]"), " ").trim().split(Regex("\\s+"))
        val fim = palavras.size - depois
        val inicio = fim - tamanho
        if (inicio < 0 || fim > palavras.size || inicio >= fim) return s.substring(trecho).trim()
        val achado = palavras.subList(inicio, fim).joinToString(" ")
        // Se o texto teve palavras retiradas no meio, a contagem nao bate: usa a versao simples.
        return if (simples(achado) == s.substring(trecho).trim()) achado else s.substring(trecho).trim()
    }

    private fun String.removeArtigo() = replaceFirst(Regex("^(o|a|os|as|um|uma|uns|umas) ", RegexOption.IGNORE_CASE), "")

    private fun itens(t: String) = t.split(Regex(" e |,| mais ")).map { it.trim().removeArtigo() }.filter { it.isNotEmpty() }

    /** Duracao em segundos: "1 hora e meia", "5 minutos", "meia hora". */
    fun duracao(n: String): Int? {
        var t = 0
        Regex("(\\d+) horas?( e meia)?\\b").find(n)?.let { m ->
            if (!Regex("\\b(as|para as|pras|ate as) ${m.groupValues[1]} horas?").containsMatchIn(n))
                t += m.groupValues[1].toInt() * 3600 + if (m.groupValues[2].isNotEmpty()) 1800 else 0
        }
        if (Regex("\\bmeia hora\\b").containsMatchIn(n)) t += 1800
        Regex("(\\d+) minutos?( e meio)?\\b").find(n)?.let { m ->
            t += m.groupValues[1].toInt() * 60 + if (m.groupValues[2].isNotEmpty()) 30 else 0
        }
        Regex("(\\d+) segundos?\\b").find(n)?.let { t += it.groupValues[1].toInt() }
        return if (t in 1..86_400) t else null
    }

    /** Hora do dia. O terceiro valor diz se a pessoa deixou claro se e manha, tarde ou noite. */
    fun horario(n: String): Triple<Int, Int, Boolean>? {
        val tarde = Regex("\\b(da|de|a) (tarde|noite)\\b").containsMatchIn(n)
        val cedo = Regex("\\b(da|de) (manha|madrugada)\\b").containsMatchIn(n)
        Regex("\\bmeio dia( e (meia|\\d{1,2}))?").find(n)?.let { return Triple(12, minuto(it.groupValues[2]), true) }
        Regex("\\bmeia noite( e (meia|\\d{1,2}))?").find(n)?.let { return Triple(0, minuto(it.groupValues[2]), true) }
        val m = Regex("\\b(?:as|a|das|da|pras|para|pra|umas) (\\d{1,2})(?: horas?)?(?: e (meia|\\d{1,2}))?\\b").find(n)
            ?: Regex("\\b(\\d{1,2})(?: horas?)(?: e (meia|\\d{1,2}))?\\b").find(n)
            ?: Regex("\\b(\\d{1,2}) e (meia|\\d{1,2})\\b").find(n)
            ?: Regex("\\b(\\d{1,2})() da (?:manha|tarde|noite|madrugada)\\b").find(n) ?: return null
        var h = m.groupValues[1].toInt()
        val min = minuto(m.groupValues[2])
        if (h > 24 || min > 59) return null
        if (h == 24) h = 0
        if (tarde && h in 1..11) h += 12
        if (cedo && h == 12) h = 0
        return Triple(h, min, tarde || cedo || h > 12 || h == 0)
    }

    private fun minuto(s: String) = if (s == "meia") 30 else s.toIntOrNull() ?: 0

    private fun lembrete(fala: String, s: String, resto: IntRange): Comando {
        if (resto.isEmpty()) return Comando.Lembrete("", null)
        val tudo = s.substring(resto)
        val (dia, palavras) = dia(tudo, false)
        val r = if (palavras == null) tudo else tudo.removeRange(palavras).replace(Regex(" +"), " ").trim()
        val quando = Regex(
            "\\b(daqui a|daqui|em|dentro de) ((?!\\b(?:as|que|de)\\b)[a-z0-9 ]*?)(horas?|minutos?|segundos?)( e mei[ao])?( e [a-z0-9 ]+? minutos?)?|" +
                "\\b(as|ao|a|para as|pras) (meio dia|meia noite|[a-z0-9]+( e (?!de\\b)[a-z0-9]+)?( e (cinco|um|dois|tres|quatro|seis|sete|oito|nove))?)( horas?)?( e (meia|[a-z0-9]+))?( da (manha|tarde|noite|madrugada))?"
        ).findAll(r).lastOrNull { m -> numeros(m.value).let { v -> if (m.groupValues[1].isNotEmpty()) duracao(v) != null else horario(v) != null } }
        val texto = if (quando == null) r else (r.removeRange(quando.range))
        val limpo = texto.replace(Regex("\\s+"), " ").trim().replaceFirst(Regex("^(de|para|pra|que|eu|tenho que) "), "")
        // Recupera os acentos quando o texto do lembrete e um pedaco inteiro da fala.
        val i = s.indexOf(limpo, resto.first)
        val bonito = if (limpo.isNotEmpty() && i >= 0) original(fala, s, i until i + limpo.length) else limpo
        if (quando == null) return Comando.Lembrete(bonito, null, dia = dia)
        val v = numeros(quando.value)
        if (quando.groupValues[1].isNotEmpty()) return Comando.Lembrete(bonito, null, 0, duracao(v))
        val (h, m, certo) = horario(v)!!
        return Comando.Lembrete(bonito, if (!certo && h in 1..6) h + 12 else h, m, null, dia)
    }

    /** "quanto e 25 vezes 4" -> "25 vezes 4 é igual a 100". */
    fun conta(n: String): String? {
        val e = n.replaceFirst(Regex("^(quanto( e| da| sao| seria)?|calcula|calcule|calcular|qual (e )?o resultado de|me diga quanto e) "), "")
        Regex("^(raiz quadrada de|a raiz quadrada de) (\\d+(?:\\.\\d+)?)$").find(e)?.let {
            return "A raiz quadrada de ${it.groupValues[2]} é ${numero(Math.sqrt(it.groupValues[2].toDouble()))}."
        }
        Regex("^(\\d+(?:\\.\\d+)?) por cento de (\\d+(?:\\.\\d+)?)$").find(e)?.let {
            return "${numero(it.groupValues[1].toDouble())} por cento de ${numero(it.groupValues[2].toDouble())} é " +
                "${numero(it.groupValues[1].toDouble() * it.groupValues[2].toDouble() / 100)}."
        }
        val t = e.replace("multiplicado por", "vezes").replace("dividido por", "dividido").replace("dividido para", "dividido")
            .replace("divididos por", "dividido").replace(Regex("\\bx\\b"), "vezes")
        if (!Regex("^\\d+(\\.\\d+)?( (mais|menos|vezes|dividido) \\d+(\\.\\d+)?)+$").matches(t)) return null
        val p = t.split(' ')
        val somas = ArrayList<Double>()
        var atual = p[0].toDouble()
        var i = 1
        while (i < p.size) {
            val v = p[i + 1].toDouble()
            when (p[i]) {
                "vezes" -> atual *= v
                "dividido" -> { if (v == 0.0) return "Não dá para dividir por zero."; atual /= v }
                "mais" -> { somas.add(atual); atual = v }
                "menos" -> { somas.add(atual); atual = -v }
            }
            i += 2
        }
        return "${e.replace('.', ',')} é igual a ${numero(somas.sum() + atual)}."
    }

    private fun numero(v: Double): String {
        val r = Math.round(v * 100) / 100.0
        return if (r == Math.rint(r) && Math.abs(r) < 1e15) r.toLong().toString() else r.toString().replace('.', ',')
    }
}
