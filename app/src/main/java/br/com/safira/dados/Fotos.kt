package br.com.safira.dados

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File

class Foto(val url: String, val credito: String) {
    val arquivo = Integer.toHexString(url.hashCode()) + ".jpg"
}

/**
 * Fotos premiadas do Wikimedia Commons, todas com licenca livre.
 * A lista vem pronta no app (assets/fotos.tsv); as fotos sao baixadas e guardadas.
 */
class Fotos(private val ctx: Context) {
    private val pasta = File(ctx.cacheDir, "fotos").apply { mkdirs() }
    private val paisagens = ArrayList<Foto>()
    private val animais = ArrayList<Foto>()
    private var vezDoAnimal = false
    private val recentes = ArrayDeque<String>()

    init {
        ctx.assets.open("fotos.tsv").bufferedReader().forEachLine {
            val c = it.split('\t')
            if (c.size == 3) (if (c[0] == "a") animais else paisagens).add(Foto(c[1], c[2]))
        }
    }

    /** Sorteia, alternando paisagem e animal. Sem internet, usa as que ja foram baixadas. */
    fun proxima(largura: Int, pronto: (Bitmap?, Foto?) -> Unit) {
        vezDoAnimal = !vezDoAnimal
        val lista = if (vezDoAnimal) animais else paisagens
        val online = Rede.online(ctx)
        val opcoes = lista.filter { it.arquivo !in recentes && (online || File(pasta, it.arquivo).exists()) }
        val foto = opcoes.randomOrNull()
            ?: (paisagens + animais).filter { File(pasta, it.arquivo).exists() }.randomOrNull()
            ?: return pronto(null, null)
        recentes.addLast(foto.arquivo)
        if (recentes.size > 40) recentes.removeFirst()
        Rede.fora({ carregar(foto, largura) }) { pronto(it, foto) }
    }

    private fun carregar(f: Foto, largura: Int): Bitmap {
        val arq = File(pasta, f.arquivo)
        if (!arq.exists()) {
            Rede.baixar(f.url, arq)
            limpar()
        }
        arq.setLastModified(System.currentTimeMillis())
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(arq.path, o)
        o.inJustDecodeBounds = false
        while (o.outWidth / (o.inSampleSize.coerceAtLeast(1) * 2) >= largura) o.inSampleSize = o.inSampleSize.coerceAtLeast(1) * 2
        return BitmapFactory.decodeFile(arq.path, o) ?: run { arq.delete(); throw IllegalStateException("foto invalida") }
    }

    /** Guarda no maximo 80 fotos (perto de 25 MB). */
    private fun limpar() {
        val todas = pasta.listFiles { a -> a.name.endsWith(".jpg") } ?: return
        if (todas.size > 80) todas.sortedBy { it.lastModified() }.take(todas.size - 80).forEach { it.delete() }
    }
}
