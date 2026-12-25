package br.com.safira.dados

import br.com.safira.cerebro.Interprete
import org.json.JSONArray
import org.json.JSONObject

/**
 * O Spotify so toca sozinho quando recebe o endereco exato de uma faixa. Aqui o nome falado
 * vira esse endereco com dois servicos publicos: a busca do iTunes e a ListenBrainz.
 */
object MusicaPorNome {
    private val IMITACAO = Regex("\\b(instrumental|karaoke|playback|cover|tribute|tributo|homage|originally|made famous|ringtone|toque de celular)\\b")
    private val OUTRA_VERSAO = Regex("\\b(ao vivo|live|remix|acustic[oa]|acoustic)\\b")
    private val SEM_VALOR = setOf("musica", "musicas", "cancao", "com", "das", "dos", "uma", "the", "banda", "cantor", "cantora", "dupla")

    /** "spotify:track:..." ou null se nenhuma faixa certa foi achada. */
    fun noSpotify(pedido: String): String? {
        val achadas = JSONObject(
            Rede.texto("https://itunes.apple.com/search?country=BR&media=music&entity=song&limit=25&term=" + Rede.cod(pedido))
        ).getJSONArray("results")
        if (achadas.length() == 0) return null
        val faixas = (0 until achadas.length()).map { achadas.getJSONObject(it) }
        val lote = JSONArray()
        for (i in ordem(pedido, faixas.map { it.optString("trackName") to it.optString("artistName") })) faixas[i].let {
            lote.put(JSONObject().put("artist_name", it.optString("artistName")).put("release_name", it.optString("collectionName")).put("track_name", it.optString("trackName")))
        }
        val r = JSONArray(Rede.texto("https://labs.api.listenbrainz.org/spotify-id-from-metadata/json", lote.toString()))
        val comEndereco = (0 until r.length()).map { r.getJSONObject(it) }.filter { (it.optJSONArray("spotify_track_ids")?.length() ?: 0) > 0 }
        // A primeira e a mais provavel: se ela nao tem endereco, aceita outra faixa do mesmo artista ou a mesma musica com outro.
        val primeira = lote.getJSONObject(0)
        fun igual(vararg campos: String) = comEndereco.firstOrNull { f -> campos.all { Interprete.simples(f.optString(it)) == Interprete.simples(primeira.getString(it)) } }
        val certa = igual("artist_name", "track_name") ?: igual("artist_name") ?: igual("track_name") ?: return null
        return "spotify:track:" + certa.getJSONArray("spotify_track_ids").getString(0)
    }

    /** A ordem das faixas (titulo e artista) da mais provavel para a menos; no empate vale a ordem do iTunes. */
    fun ordem(pedido: String, faixas: List<Pair<String, String>>): List<Int> {
        val p = Interprete.simples(pedido)
        val palavras = p.split(' ').filter { it.length > 2 && it !in SEM_VALOR }
        fun naoPediu(r: Regex, texto: String) = r.containsMatchIn(texto) && !r.containsMatchIn(p)
        val notas = faixas.map { (titulo, artista) ->
            val t = Interprete.simples(titulo)
            val a = Interprete.simples(artista)
            val noTitulo = palavras.filter { it in t.split(' ') }
            val noArtista = palavras.filter { it in a.split(' ') && it !in noTitulo }
            // Falta alguma palavra pedida; nao e do artista citado; e imitacao; e ao vivo ou remix.
            (if (naoPediu(IMITACAO, "$t $a")) 1000 else 0) + 100 * (palavras.size - noTitulo.size - noArtista.size) -
                (if (noArtista.isNotEmpty()) 50 else 0) + (if (naoPediu(OUTRA_VERSAO, t)) 10 else 0)
        }
        return faixas.indices.sortedBy { notas[it] }
    }
}
