package br.com.safira.dados

import android.text.Html
import br.com.safira.cerebro.Interprete
import org.json.JSONObject

/** Respostas que nao precisam de nenhuma conta: Wikipedia, noticias e piadas. */
object Saber {
    private val COMECO = Regex(
        "^(me (diga|fale|conte|explique)|voce sabe|sabe|pesquise?|procure?|o que (e|sao|foi|significa)|que e|" +
            "quem (e|foi|era|sao|foram)|qual (e|foi|era)?|quais (sao|foram)|quem|quando|onde (fica|e)?|quant[oa]s?|fale|sobre|a respeito de|o|a|os|as|um|uma)\\s+"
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

    class Artigo(val titulo: String, val texto: String)

    /** Introducao dos artigos com o titulo parecido com [assunto] (rapido, e aceita erros de escrita), ou dos que falam dele. */
    private fun artigos(assunto: String, peloTitulo: Boolean = true): List<Artigo> {
        val j = JSONObject(
            Rede.texto(
                "https://pt.wikipedia.org/w/api.php?format=json&action=query&redirects=1&prop=extracts&exintro=1&explaintext=1&exlimit=3" +
                    (if (peloTitulo) "&generator=prefixsearch&gpslimit=3&gpssearch=" else "&generator=search&gsrlimit=3&gsrsearch=") + Rede.cod(assunto)
            )
        )
        val p = j.optJSONObject("query")?.optJSONObject("pages") ?: return emptyList()
        return p.keys().asSequence().map { p.getJSONObject(it) }.sortedBy { it.optInt("index") }
            .map { Artigo(it.optString("title"), it.optString("extract").replace(Regex("\\s+"), " ").trim()) }.filter { it.texto.length > 40 }.toList()
    }

    /** O que a Wikipedia diz sobre [assunto], para a IA montar a resposta. */
    fun trechos(assunto: String): String =
        artigos(assunto).ifEmpty { artigos(assunto, false) }.joinToString("\n\n") { "${it.titulo}: ${it.texto.take(1500)}" }

    /** Resposta tirada da Wikipedia sem IA nenhuma, ou null se nenhum artigo combina com a pergunta. */
    fun wikipedia(pergunta: String): String? {
        val a = assunto(pergunta)
        responder(a, artigos(a))?.let { return it }
        // "populacao de fortaleza", "descobriu o brasil": procura o artigo do que vem depois.
        val resto = Regex("^\\S+ (?:(?:d[eoa]s?|n[oa]s?|o|a|os|as|em|ao) )?(.+)$").find(a)?.groupValues?.get(1) ?: return null
        return responder(a, artigos(resto))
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
        // Parenteses com datas e pronuncias atrapalham na hora de falar.
        val frases = artigo.texto.replace(Regex("\\s*\\([^()]*\\)"), "").replace(Regex("\\[[^\\]]*]"), "").split(Regex("(?<=[.!?])\\s+(?=\\p{Lu})"))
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
