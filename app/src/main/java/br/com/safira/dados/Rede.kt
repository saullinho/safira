package br.com.safira.dados

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Executors

/** Internet e trabalho fora da tela. */
object Rede {
    private const val AGENTE = "SafiraApp/1.0 (uso pessoal)"
    private val trabalho = Executors.newFixedThreadPool(3)
    private val tela = Handler(Looper.getMainLooper())

    /** Faz a tarefa em segundo plano e entrega o resultado na tela (null = falhou). */
    fun <T> fora(tarefa: () -> T, pronto: (T?) -> Unit) {
        trabalho.execute {
            val r = try { tarefa() } catch (e: Exception) { Log.w("Safira", "falhou: $e"); null }
            tela.post { pronto(r) }
        }
    }

    fun online(ctx: Context): Boolean {
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        val c = cm.getNetworkCapabilities(cm.activeNetwork ?: return false) ?: return false
        return c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun cod(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    private fun abrir(url: String, corpo: String? = null): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 20_000
        c.setRequestProperty("User-Agent", AGENTE)
        if (corpo != null) {
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.outputStream.use { it.write(corpo.toByteArray()) }
        }
        if (c.responseCode !in 200..299) {
            val codigo = c.responseCode
            c.disconnect()
            throw IOException("resposta $codigo de ${URL(url).host}")
        }
        return c
    }

    /** Com [corpo] (JSON) faz um POST. */
    fun texto(url: String, corpo: String? = null): String {
        val c = abrir(url, corpo)
        try { return c.inputStream.bufferedReader().readText() } finally { c.disconnect() }
    }

    /** Baixa para um arquivo provisorio e so troca o nome no fim, para nunca deixar foto pela metade. */
    fun baixar(url: String, destino: File) {
        val c = abrir(url)
        val parte = File(destino.path + ".parte")
        try {
            c.inputStream.use { e -> parte.outputStream().use { s -> e.copyTo(s) } }
            if (!parte.renameTo(destino)) throw IOException("nao gravou ${destino.name}")
        } finally {
            c.disconnect()
            parte.delete()
        }
    }
}
