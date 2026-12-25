package br.com.safira.dados

import br.com.safira.cerebro.Interprete
import org.json.JSONObject

/** As listas de musica do jw.org: o nome delas no endereco do site, e como a Safira as chama. */
enum class ListaJw(val chave: String, val nome: String) {
    CLIPES("AudioOriginalSongs", "os clipes musicais"),
    INTERNACIONAIS("AudioInternationalMusic", "as músicas internacionais"),
    CORAL("Vocal", "os cânticos em coral"),
    CANTADOS("SJJChorus", "os cânticos cantados"),
    REUNIOES("SJJMeetings", "os cânticos das reuniões"),
    INSTRUMENTAIS("SJJInstrumental", "os cânticos instrumentais"),
    CRIANCAS("AudioChildrenSongs", "as músicas para crianças"),
    MELODIAS("KingdomMelodies", "as melodias do Reino"),
    /** Os mesmos clipes, mas com a imagem. */
    VIDEOS("VODOriginalSongs", "os vídeos dos clipes")
}

class Clipe(val titulo: String, val url: String, val duracao: Long, val capa: String?)

/** As musicas do jw.org em portugues, pelas listas publicas do proprio site: so o som (MP3), ou o video dos clipes. */
object ClipesJw {
    private const val LISTAS = "https://b.jw-cdn.org/apis/mediator/v1/categories/T/"
    private val guardadas = HashMap<ListaJw, List<Clipe>>()

    /** A lista pedida e, se a pessoa disse o numero ou o nome, a musica que vem primeiro. */
    fun procurar(l: ListaJw, qual: String): Pair<List<Clipe>, Clipe?> {
        val pedida = lista(l)
        if (qual.isEmpty()) return pedida to null
        // O cantico pode ainda nao ter a versao cantada, e um nome pode ser de qualquer lista.
        val outras = if (eNumero(qual)) listOf(ListaJw.CANTADOS, ListaJw.REUNIOES) else listOf(ListaJw.CLIPES, ListaJw.CANTADOS, ListaJw.INTERNACIONAIS, ListaJw.CRIANCAS)
        for (o in listOf(l) + (if (l == ListaJw.VIDEOS) emptyList() else outras - l)) lista(o).let { m -> achar(qual, m.map { it.titulo })?.let { return m to m[it] } }
        return pedida to null
    }

    fun eNumero(qual: String) = qual.isNotEmpty() && qual.all { it.isDigit() }

    /** Qual dos [titulos] tem o numero ("151. A vitória...") ou as palavras de [qual]; null se nenhum. */
    fun achar(qual: String, titulos: List<String>): Int? {
        if (eNumero(qual)) return titulos.indexOfFirst { t -> Regex("^\\d+").find(t)?.value?.toIntOrNull() == qual.toIntOrNull() }.takeIf { it >= 0 }
        fun palavras(t: String) = Interprete.simples(t).split(' ').filter { it.length > 2 }.toSet()
        val q = palavras(qual)
        if (q.isEmpty()) return null
        val notas = titulos.map { t -> palavras(t).let { p -> val iguais = (p intersect q).size; if (iguais * 10 < q.size * 6) 0f else iguais - (p.size - iguais) * 0.1f } }
        return notas.indices.maxByOrNull { notas[it] }?.takeIf { notas[it] > 0 }
    }

    private fun lista(l: ListaJw): List<Clipe> {
        guardadas[l]?.let { return it }
        val m = JSONObject(Rede.texto("$LISTAS${l.chave}?detailed=1&clientType=www")).getJSONObject("category").getJSONArray("media")
        val r = (0 until m.length()).mapNotNull { i ->
            val v = m.getJSONObject(i)
            val a = v.optJSONArray("files") ?: return@mapNotNull null
            val arquivos = (0 until a.length()).map { a.getJSONObject(it) }
            fun qualidade(q: String) = arquivos.firstOrNull { it.optString("label") == q }
            val arq = (if (l == ListaJw.VIDEOS) qualidade("720p") ?: qualidade("480p") ?: qualidade("360p") else arquivos.firstOrNull { it.optString("mimetype") == "audio/mpeg" })
                ?: return@mapNotNull null
            val capa = v.optJSONObject("images")?.optJSONObject("sqr")?.let { it.optString("lg").ifEmpty { it.optString("md") } }
            Clipe(titulo(v.getString("title")), arq.getString("progressiveDownloadURL"), (v.optDouble("duration", 0.0) * 1000).toLong(), capa?.ifEmpty { null })
        }
        if (r.isNotEmpty()) guardadas[l] = r
        return r
    }

    /** "003 Deus é amor" vira "3. Deus é amor"; as melodias so tem os numeros dos canticos. */
    private fun titulo(t: String) =
        if (t.matches(Regex("[\\d, ]+"))) "Melodias $t" else t.replace(Regex("^0*(\\d+)\\.? "), "$1. ")
}
