package br.com.safira.cerebro

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import br.com.safira.Ajustes
import br.com.safira.MainActivity
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

/** tipo: "timer", "alarme" ou "lembrete". repete: dias da semana em que toca de novo (1 domingo ... 7 sabado), ou vazio. */
class Aviso(val id: Int, val tipo: String, val quando: Long, val texto: String, val repete: String)

/** Timers, alarmes e lembretes. Ficam no despertador do Android, entao tocam mesmo com o app fechado. */
object Avisos {
    /** O tablet perde a hora quando reinicia, e volta para 2020 ate se acertar pela internet. */
    val semHora get() = System.currentTimeMillis() < 1_767_225_600_000L // 1/1/2026

    fun todos(): List<Aviso> {
        val a = JSONArray(Ajustes.texto("avisos") ?: return emptyList())
        return (0 until a.length()).map { i ->
            a.getJSONObject(i).let { Aviso(it.getInt("id"), it.getString("tipo"), it.getLong("quando"), it.getString("texto"), it.optString("repete")) }
        }.sortedBy { it.quando }
    }

    private fun gravar(l: List<Aviso>) {
        val a = JSONArray()
        l.forEach {
            a.put(JSONObject().put("id", it.id).put("tipo", it.tipo).put("quando", it.quando).put("texto", it.texto).put("repete", it.repete))
        }
        Ajustes.guardar("avisos", a.toString())
    }

    fun criar(ctx: Context, tipo: String, quando: Long, texto: String = "", repete: String = ""): Aviso {
        val l = todos()
        val a = Aviso((l.maxOfOrNull { it.id } ?: 0) + 1, tipo, quando, texto, repete)
        gravar(l + a)
        programar(ctx, a)
        return a
    }

    /** Proxima vez que o relogio marca essa hora, no dia pedido. */
    fun proximaVez(hora: Int, minuto: Int, dia: Dia = Dia(), agora: Long = System.currentTimeMillis()): Long = Calendar.getInstance().run {
        timeInMillis = agora
        set(Calendar.HOUR_OF_DAY, hora); set(Calendar.MINUTE, minuto); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        fun serve() = get(Calendar.DAY_OF_WEEK).let { if (dia.repete.isNotEmpty()) '0' + it in dia.repete else dia.semana == 0 || dia.semana == it }
        if (dia.mais > 0) add(Calendar.DAY_OF_MONTH, dia.mais)
        else while (timeInMillis <= agora || !serve()) add(Calendar.DAY_OF_MONTH, 1)
        timeInMillis
    }

    private fun Aviso.outraVez(): Aviso = Calendar.getInstance().let { c ->
        c.timeInMillis = quando
        Aviso(id, tipo, proximaVez(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), Dia(repete = repete), maxOf(quando, System.currentTimeMillis())), texto, repete)
    }

    private fun Aviso.marca(hora: Int, minuto: Int) = Calendar.getInstance().let { c ->
        c.timeInMillis = quando
        c.get(Calendar.HOUR_OF_DAY) == hora && c.get(Calendar.MINUTE) == minuto
    }

    /** Cancela todos desse tipo, ou so os dessa hora. Devolve quantos eram. */
    fun cancelar(ctx: Context, tipo: String, hora: Int? = null, minuto: Int = 0): Int {
        val (sai, fica) = todos().partition { it.tipo == tipo && (hora == null || it.marca(hora, minuto)) }
        sai.forEach { ctx.getSystemService(AlarmManager::class.java).cancel(intencao(ctx, it.id)) }
        gravar(fica)
        return sai.size
    }

    /** Tira da lista o que tocou; o que repete vai para o proximo dia. Devolve o que deve ser tocado. */
    fun tocou(ctx: Context, id: Int): Aviso? {
        val agora = System.currentTimeMillis()
        val l = todos()
        // Longe da hora: e um pedido repetido de um alarme que ja tocou.
        val a = l.firstOrNull { it.id == id && it.quando < agora + 60_000 } ?: return null
        val resto = l - a
        if (a.repete.isNotEmpty()) {
            val n = a.outraVez()
            gravar(resto + n)
            programar(ctx, n)
        } else gravar(resto)
        // Depois de reiniciar, o tablet fica com a hora errada ate se acertar pela internet, e ai dispara de uma vez
        // o que venceu enquanto estava desligado.
        return a.takeIf { it.quando > agora - ATRASO }
    }

    /** Mais atrasado do que isto, um alarme ja nao serve para nada. */
    private const val ATRASO = 10 * 60_000L

    /** Depois de reiniciar o tablet o Android esquece os alarmes. */
    fun reprogramar(ctx: Context) {
        val agora = System.currentTimeMillis()
        val l = todos().mapNotNull {
            when {
                it.quando > agora - ATRASO -> it
                it.repete.isNotEmpty() -> it.outraVez()
                else -> null
            }
        }
        gravar(l)
        l.forEach { programar(ctx, it) }
    }

    private fun programar(ctx: Context, a: Aviso) {
        val abrir = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        ctx.getSystemService(AlarmManager::class.java)
            .setAlarmClock(AlarmManager.AlarmClockInfo(a.quando, abrir), intencao(ctx, a.id))
    }

    private fun intencao(ctx: Context, id: Int) = PendingIntent.getBroadcast(
        ctx, id, Intent(ctx, AvisoReceiver::class.java).putExtra("aviso", id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
}

class AvisoReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        ctx.startActivity(
            Intent(ctx, MainActivity::class.java).putExtra("aviso", i.getIntExtra("aviso", 0))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        )
    }
}

class LigouReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        if (i.action == Intent.ACTION_BOOT_COMPLETED) Avisos.reprogramar(ctx)
    }
}
