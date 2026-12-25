package br.com.safira.dados

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import org.json.JSONObject
import java.io.IOException
import java.util.Locale

class Lugar(val nome: String, val estado: String, val lat: Double, val lon: Double) {
    fun json() = JSONObject().put("nome", nome).put("estado", estado).put("lat", lat).put("lon", lon)
    companion object {
        fun de(j: JSONObject) = Lugar(j.getString("nome"), j.optString("estado"), j.getDouble("lat"), j.getDouble("lon"))
    }
}

object Localizacao {
    private val BR = Locale("pt", "BR")

    fun permitida(ctx: Context) =
        ctx.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** Pergunta ao Android onde o tablet esta. A posicao so serve para achar a cidade. */
    fun descobrir(ctx: Context, pronto: (Lugar?) -> Unit) {
        if (!permitida(ctx)) return pronto(null)
        val lm = ctx.getSystemService(LocationManager::class.java)
        val nomear = { l: Location? ->
            if (l == null) pronto(null) else Rede.fora({ nomeDaCidade(ctx, l.latitude, l.longitude) }, pronto)
        }
        try {
            // So a posicao aproximada (Wi-Fi); a do GPS pediria uma permissao maior.
            if (!lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) return pronto(null)
            val recente = lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            if (recente != null && System.currentTimeMillis() - recente.time < 6 * 3600_000L) return nomear(recente)

            val h = Handler(Looper.getMainLooper())
            var respondeu = false
            val ouvinte = object : LocationListener {
                override fun onLocationChanged(l: Location) { if (!respondeu) { respondeu = true; nomear(l) } }
                @Deprecated("exigido no Android 9") override fun onStatusChanged(p: String?, s: Int, e: Bundle?) {}
                override fun onProviderEnabled(p: String) {}
                override fun onProviderDisabled(p: String) {}
            }
            lm.requestSingleUpdate(LocationManager.NETWORK_PROVIDER, ouvinte, Looper.getMainLooper())
            h.postDelayed({
                if (!respondeu) { respondeu = true; lm.removeUpdates(ouvinte); nomear(recente) }
            }, 25_000)
        } catch (e: SecurityException) {
            Log.w("Safira", "localizacao recusada: $e")
            pronto(null)
        }
    }

    private fun nomeDaCidade(ctx: Context, lat: Double, lon: Double): Lugar {
        val e = Geocoder(ctx, BR).getFromLocation(lat, lon, 1)?.firstOrNull()
            ?: throw IOException("cidade nao encontrada")
        val nome = e.locality ?: e.subAdminArea ?: throw IOException("cidade nao encontrada")
        // Duas casas decimais (cerca de 1 km) bastam para a previsao.
        return Lugar(nome, e.adminArea ?: "", Math.round(lat * 100) / 100.0, Math.round(lon * 100) / 100.0)
    }

    /** Procura uma cidade pelo nome. */
    fun procurar(nome: String): Lugar {
        val r = JSONObject(Rede.texto("https://geocoding-api.open-meteo.com/v1/search?name=${Rede.cod(nome)}&count=10&language=pt&format=json"))
            .optJSONArray("results") ?: throw IOException("cidade nao encontrada")
        val lista = (0 until r.length()).map { r.getJSONObject(it) }
        val c = lista.firstOrNull { it.optString("country_code") == "BR" } ?: lista.first()
        val regiao = if (c.optString("country_code") == "BR") c.optString("admin1") else c.optString("country")
        return Lugar(c.getString("name"), regiao, c.getDouble("latitude"), c.getDouble("longitude"))
    }
}
