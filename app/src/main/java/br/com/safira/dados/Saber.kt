package br.com.safira.dados

import android.text.Html
import br.com.safira.cerebro.Interprete
import org.json.JSONObject

/** Respostas que nao precisam de nenhuma conta: Wikipedia, noticias e piadas. */
object Saber {
    private val COMECO = Regex(
        "^(me (diga|fale|conte|explique)|voce sabe|sabe|pesquise?|procure?|o que (e|sao|foi|significa)|que e|" +
            "quem (e|foi|era|sao|foram)|qual( (e|foi|era))?|quais( (sao|foram))?|quem|quando|onde( (fica|e))?|quant[oa]s?|fale|sobre|a respeito de|o|a|os|as|um|uma)\\s+"
    )
    private val VAZIAS = ("quem que qual quais quando onde como quanto quantos quantas e foi era sao foram tem ha fica se o a os as um uma de do da dos das " +
        "no na nos nas em ao por para com sobre me mais significa existe").split(' ').toSet()

    /** Tira o comeco da pergunta: "quem foi santos dumont" vira "santos dumont". */
    fun assunto(pergunta: String): String {
        var s = Interprete.simples(pergunta)
        while (true) {
            val n = COMECO.replaceFirst(s, "")
            if (n == s || n.isBlank()) return s
            s = n
        }
    }

    /** O fim da pergunta com os acentos dela: sem eles, "capital da franca" acha a cidade de Franca, em Sao Paulo. */
    fun comAcentos(fim: String, pergunta: String): String {
        val palavras = pergunta.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim().split(' ')
        return palavras.takeLast(fim.split(' ').size).joinToString(" ").takeIf { Interprete.simples(it) == fim } ?: fim
    }

    class Artigo(val titulo: String, val texto: String)

    /** Introducao dos artigos com o titulo parecido com [assunto] (rapido, e aceita erros de escrita), ou dos que falam dele. */
    private fun artigos(assunto: String, peloTitulo: Boolean = true, quantos: Int = 3): List<Artigo> {
        val j = JSONObject(
            Rede.texto(
                "https://pt.wikipedia.org/w/api.php?format=json&action=query&redirects=1&prop=extracts%7Cpageprops&ppprop=disambiguation" +
                    "&exintro=1&explaintext=1&exlimit=$quantos" +
                    (if (peloTitulo) "&generator=prefixsearch&gpslimit=$quantos&gpssearch=" else "&generator=search&gsrlimit=$quantos&gsrsearch=") + Rede.cod(assunto)
            )
        )
        val p = j.optJSONObject("query")?.optJSONObject("pages") ?: return emptyList()
        // "pageprops" marca as paginas que so listam os significados de uma palavra: "Maior pode referir-se a...".
        return p.keys().asSequence().map { p.getJSONObject(it) }.filter { !it.has("pageprops") }.sortedBy { it.optInt("index") }
            .map { Artigo(it.optString("title"), it.optString("extract").replace(Regex("\\s+"), " ").trim()) }.filter { it.texto.length > 40 }.toList()
    }

    /** O que a Wikipedia diz sobre [assunto], para a IA montar a resposta. */
    fun trechos(assunto: String): String =
        artigos(assunto).ifEmpty { artigos(assunto, false) }.joinToString("\n\n") { "${it.titulo}: ${it.texto.take(1500)}" }

    /** Resposta tirada da Wikipedia sem IA nenhuma, ou null se nenhum artigo combina com a pergunta. */
    fun wikipedia(pergunta: String): String? {
        val a = assunto(pergunta)
        if (incompleta(a)) return null
        // "maior cidade do brasil": pelo titulo viria uma novela, "Cidadao Brasileiro".
        if (RECORDE.matches(a)) return recorde(a)
        responder(a, artigos(comAcentos(a, pergunta)))?.let { return it }
        // "populacao de fortaleza", "descobriu o brasil": procura o artigo do que vem depois.
        val resto = Regex("^\\S+ (?:(?:d[eoa]s?|n[oa]s?|o|a|os|as|em|ao) )?(.+)$").find(a)?.groupValues?.get(1) ?: return null
        return responder(a, artigos(comAcentos(resto, pergunta)))
    }

    /** "qual e o maior", "qual e o maior do mundo": o nome da coisa nao foi ouvido. */
    fun incompleta(pergunta: String) = Regex("(maior|menor|melhor|pior)( (d[oa]s?|n[oa]s?)( .*)?)?").matches(assunto(pergunta))

    /** "maior rio do mundo", "montanha mais alta do brasil". */
    private val RECORDE = Regex("(?:(maior|menor|melhor|pior) (?!de )(\\S+)|(\\S+) (mais \\S+))( .*)?")
    private const val MUNDO = "mundo|terra|planeta"

    private fun recorde(assunto: String): String? {
        val (grau, coisa, nome, mais, resto) = RECORDE.matchEntire(assunto)!!.destructured
        val alvo = if (grau.isEmpty()) "$nome $mais" else "$grau $coisa"
        val onde = palavras(resto)
        return recorde(alvo, onde, artigos("\"$alvo\" ${onde.joinToString(" ")}", false, 10))
    }

    /** A frase que diz "e o maior rio do mundo". Nao servem "o segundo maior", "um dos maiores", "nao e o maior" nem "foi considerado o maior". */
    fun recorde(alvo: String, onde: List<String>, artigos: List<Artigo>): String? {
        val lugar = onde.lastOrNull()?.let { if (it in MUNDO.split('|')) MUNDO else Regex.escape(it) }
        val fim = if (lugar == null) "" else " (?=(?:d[eoa]s?|n[oa]s?|em|por|tanto) )(?:(?!e )\\S+ ){0,6}?(?:$lugar)"
        val certa = Regex("(?<!nao |foi |era |sido )\\b(?:e|sendo|considerad[oa]) (?:considerad[oa] )?[oa] ${Regex.escape(alvo)}$fim\\b")
        for (x in artigos) {
            if (x.titulo.startsWith("Lista")) continue
            for (f in frases(x.texto)) {
                val s = Interprete.simples(f)
                if (f.length > 220 || !certa.containsMatchIn(s) || !s.split(' ').containsAll(onde.dropLast(1))) continue
                return if (palavras(x.titulo).any { it in s }) f else "${x.titulo}: $f"
            }
        }
        return null
    }

    /** As frases do texto, sem parenteses, mesmo um dentro do outro: datas e pronuncias atrapalham na hora de falar. */
    private fun frases(texto: String): List<String> {
        var s = texto.replace(Regex("\\[[^\\]]*]"), "")
        while (true) {
            val n = s.replace(Regex("\\s*\\([^()]*\\)"), "")
            if (n == s) return s.split(Regex("(?<=[.!?])\\s+(?=\\p{Lu})"))
            s = n
        }
    }

    private fun palavras(s: String) = Interprete.simples(s).split(' ').filter { it.isNotEmpty() && it !in VAZIAS }

    /** "everest" e "evereste", "inventou" e "inventado". */
    private fun parecidas(a: String, b: String) = a == b || maxOf(4, minOf(a.length, b.length) - 3).let { a.length >= it && b.length >= it && a.take(it) == b.take(it) }

    /** Escolhe o artigo cujo titulo inteiro esta na pergunta, e nele a frase que fala do resto dela. */
    fun responder(assunto: String, artigos: List<Artigo>): String? {
        val pedidas = palavras(assunto)
        val artigo = artigos.firstOrNull { x ->
            palavras(x.titulo.replace(Regex("\\(.*"), "")).let { t -> t.isNotEmpty() && t.all { p -> pedidas.any { parecidas(it, p) } } }
        } ?: return null
        val titulo = palavras(artigo.titulo)
        val resto = pedidas.filter { p -> titulo.none { parecidas(it, p) } }
        val frases = frases(artigo.texto)
        val certa = if (resto.isEmpty()) null
        else frases.firstOrNull { f -> palavras(f).let { l -> resto.all { it in l } } } ?: frases.firstOrNull { f -> palavras(f).let { l -> resto.all { r -> l.any { parecidas(it, r) } } } }
        return (certa ?: frases.take(2).joinToString(" ")).trim().ifBlank { null }
    }

    fun noticias(): List<String> {
        val x = Rede.texto("https://agenciabrasil.ebc.com.br/rss/ultimasnoticias/feed.xml")
        return Regex("<item>.*?<title>(.*?)</title>", RegexOption.DOT_MATCHES_ALL).findAll(x)
            .map { Html.fromHtml(it.groupValues[1].removePrefix("<![CDATA[").removeSuffix("]]>"), 0).toString().trim() }
            .take(4).toList()
    }

    private val PIADAS = listOf(
        "Por que o livro de matemática ficou triste? Porque tinha muitos problemas.",
        "O que o zero disse para o oito? Que cinto bonito!",
        "Por que o computador foi ao médico? Porque estava com um vírus.",
        "Qual é o cúmulo da paciência? Esperar a tartaruga atravessar a rua para perguntar as horas.",
        "O que é um pontinho amarelo no céu? Um yellowcóptero.",
        "Por que a planta não fala? Porque ela ainda é uma mudinha.",
        "O que a areia da praia falou para o mar? Deixa de onda!",
        "Qual é a fruta que anda de trem? O kiwiiii.",
        "Por que o pinheiro não se perde na floresta? Porque ele tem uma pinha.",
        "O que o tomate foi fazer no banco? Tirar extrato.",
        "Qual é o animal mais antigo do mundo? A zebra, porque ela ainda é em preto e branco.",
        "Por que o relógio foi preso? Porque ele não parava de bater."
    )
    private var ultima = -1
    fun piada(): String {
        ultima = (PIADAS.indices - ultima).random()
        return PIADAS[ultima]
    }
}
