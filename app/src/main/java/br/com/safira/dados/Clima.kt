package br.com.safira.dados

import br.com.safira.Ajustes
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

class Dia(val data: Calendar, val codigo: Int, val max: Int, val min: Int, val chuva: Int)

class Previsao(
    val lugar: Lugar, val agora: Int, val sensacao: Int, val umidade: Int, val vento: Int,
    val codigo: Int, val deDia: Boolean, private val todos: List<Dia>, val buscada: Long
) {
    /** De hoje em diante, mesmo que a previsao guardada seja de ontem. */
    val dias get() = todos.filter { it.data.timeInMillis > System.currentTimeMillis() - 24 * 3600_000L }
}

/** Previsao do tempo do Open-Meteo (gratuito, sem cadastro). */
object Clima {
    private fun endereco(l: Lugar) =
        "https://api.open-meteo.com/v1/forecast?latitude=${l.lat}&longitude=${l.lon}" +
            "&current=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,is_day,wind_speed_10m" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max" +
            "&timezone=auto&forecast_days=7"

    fun buscar(l: Lugar): Previsao {
        return ler(l, Rede.texto(endereco(l)), System.currentTimeMillis())
    }

    /** Busca e guarda, para ter o que mostrar se a internet cair. */
    fun buscarEGuardar(l: Lugar): Previsao {
        val t = Rede.texto(endereco(l))
        val agora = System.currentTimeMillis()
        val p = ler(l, t, agora)
        Ajustes.guardar("clima", JSONObject().put("lugar", l.json()).put("dados", t).put("em", agora).toString())
        return p
    }

    fun guardada(): Previsao? = try {
        Ajustes.texto("clima")?.let {
            val j = JSONObject(it)
            ler(Lugar.de(j.getJSONObject("lugar")), j.getString("dados"), j.getLong("em"))
        }
    } catch (e: Exception) { null }

    private fun ler(l: Lugar, texto: String, em: Long): Previsao {
        val j = JSONObject(texto)
        val a = j.getJSONObject("current")
        val d = j.getJSONObject("daily")
        val formato = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val datas = d.getJSONArray("time")
        fun num(v: JSONArray, i: Int) = if (v.isNull(i)) 0 else v.getDouble(i).roundToInt()
        val dias = (0 until datas.length()).map { i ->
            Dia(
                Calendar.getInstance().apply { time = formato.parse(datas.getString(i))!! },
                num(d.getJSONArray("weather_code"), i),
                num(d.getJSONArray("temperature_2m_max"), i),
                num(d.getJSONArray("temperature_2m_min"), i),
                num(d.getJSONArray("precipitation_probability_max"), i)
            )
        }
        return Previsao(
            l, a.getDouble("temperature_2m").roundToInt(), a.getDouble("apparent_temperature").roundToInt(),
            a.getDouble("relative_humidity_2m").roundToInt(), a.getDouble("wind_speed_10m").roundToInt(),
            a.getInt("weather_code"), a.getInt("is_day") == 1, dias, em
        )
    }

    fun descricao(codigo: Int) = when (codigo) {
        0 -> "céu limpo"
        1 -> "poucas nuvens"
        2 -> "parcialmente nublado"
        3 -> "nublado"
        45, 48 -> "neblina"
        in 51..57 -> "garoa"
        61 -> "chuva fraca"
        63 -> "chuva"
        65, 66, 67 -> "chuva forte"
        in 71..77, 85, 86 -> "neve"
        80, 81 -> "pancadas de chuva"
        82 -> "pancadas fortes de chuva"
        95 -> "trovoadas"
        96, 99 -> "trovoadas com granizo"
        else -> "tempo variável"
    }
}
