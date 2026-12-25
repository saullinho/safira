package br.com.safira.cerebro

import android.util.Base64
import br.com.safira.dados.Saber
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * A IA do Google no plano gratis, com a chave que o usuario colocou nos ajustes.
 * Responde perguntas e entende, pelo som, os pedidos que o reconhecedor do tablet nao conhece.
 */
class Gemini(private val chave: String) {

    /** [fala]: o que a Safira diz quando nao da certo. [pedido]: o que a pessoa disse, se ja deu para saber. */
    class Falha(val fala: String, val pedido: String = "") : Exception(fala)

    /** [pedido]: o que a pessoa disse. [texto]: o que a Safira fala, ou um comando comecando com "/". */
    class Resposta(val pedido: String, val texto: String, val daWikipedia: Boolean = false)

    companion object {
        private const val ENDERECO = "https://generativelanguage.googleapis.com/v1beta/interactions"

        /** Depois de uma recusa (limite gratis, chave errada) nao adianta insistir logo: ate la a Safira se vira sozinha. */
        @Volatile private var folga = 0L
        val descansando get() = System.currentTimeMillis() < folga
        fun acordar() { folga = 0 }

        private val WIKIPEDIA = Regex("^/ ?wikip[eé]dia:? +(.+)", RegexOption.IGNORE_CASE)

        /** Cada modelo tem seu limite gratis: o segundo entra se o primeiro estiver cheio ou fora do ar. */
        private val MODELOS = listOf("gemini-helium", "gemini-3.5-flash-lite")

        // So texto das ultimas trocas, para entender "e amanha?" ou "e quantos anos ele tem?".
        private val conversa = ArrayDeque<Resposta>()
        private var ultimaVez = 0L

        private val INSTRUCOES = """
            Você é a Safira, assistente de voz de um tablet na casa do usuário, no Brasil. O pedido chega em áudio, ou em texto de reconhecimento de voz com possíveis palavras trocadas: use o sentido mais provável. O áudio costuma começar com o nome "Safira" e pode ter música ou barulho ao fundo.

            Responda sempre em duas linhas, assim:
            PEDIDO: <o que a pessoa disse, sem o nome Safira>
            RESPOSTA: <o que a Safira fala, ou um comando>

            A resposta é falada em voz alta: português do Brasil, simpática e direta, de uma a três frases curtas, em texto corrido, sem listas, markdown, emojis nem endereços de internet.

            Da internet você só tem a Wikipédia. Quando a pergunta pedir um dado que você não sabe com certeza ou que pode ter mudado (cargos, população, recordes, datas, pessoas pouco conhecidas), responda só com:
            /wikipédia <título provável do artigo>
            Os trechos chegam em seguida, e você responde com base neles. Se nem assim souber, diga que não sabe.

            Quando o pedido for uma ação que o tablet faz, a resposta é somente um destes comandos, sem mais nada:
            /que horas são
            /que dia é hoje
            /previsão do tempo para <hoje, amanhã ou a semana> em <cidade, se a pessoa disse>
            /tocar spotify
            /tocar <música, artista ou playlist> no spotify
            /tocar <clipes, músicas internacionais, cânticos em coral, cânticos, cânticos das reuniões, cânticos instrumentais, músicas para crianças ou melodias do reino> do jw
            /tocar o cântico <número> do jw
            /tocar <nome da música, se a pessoa falou do JW> do jw
            /mostrar os vídeos do jw
            /pausar
            /continuar
            /próxima música
            /música anterior
            /que música é essa
            /parar
            /timer de <número> minutos
            /cancelar o timer
            /alarme <hoje, amanhã, dia da semana ou todos os dias> às <hora> e <minuto>
            /cancelar o alarme das <hora>
            /me lembre de <texto> <hoje, amanhã, dia da semana ou todos os dias> às <hora> e <minuto>
            /adicionar <item> na lista de compras
            /tirar <item> da lista de compras
            /ler a lista de compras
            /volume <0 a 100> por cento
            /aumente o volume em <quanto, ou 10> pontos
            /abaixe o volume em <quanto, ou 10> pontos
            /tema claro
            /tema escuro
            /mostrar as fotos
            /mostrar o relógio
            /notícias
            /abrir <aplicativo>
            Se não houver nenhum pedido no áudio, responda /nada
        """.trimIndent()
    }

    fun perguntar(pergunta: String) = pedir(parte(pergunta), pergunta)

    /** [wav]: a gravacao do pedido, que so existe na memoria. */
    fun ouvir(wav: ByteArray) = pedir(
        JSONObject().put("type", "audio").put("mime_type", "audio/wav").put("data", Base64.encodeToString(wav, Base64.NO_WRAP)), ""
    )

    private fun parte(t: String) = JSONObject().put("type", "text").put("text", t)

    private fun pedir(conteudo: JSONObject, pedido: String): Resposta {
        var r = conversar(conteudo, pedido)
        WIKIPEDIA.find(r.texto)?.groupValues?.get(1)?.let { assunto ->
            val dito = r.pedido
            val trechos = try { Saber.trechos(assunto) } catch (e: Exception) { "" }
            r = try {
                conversar(parte("$dito\n\nTrechos da Wikipédia sobre \"$assunto\":\n${trechos.ifEmpty { "nada encontrado" }}\n\nResponda agora com base neles, sem pedir outra consulta."), dito)
            } catch (e: Falha) { throw Falha(e.fala, dito) }
            if (WIKIPEDIA.containsMatchIn(r.texto)) throw Falha("Não achei uma resposta para isso.", dito)
            r = Resposta(dito, r.texto, trechos.isNotEmpty())
        }
        synchronized(conversa) {
            ultimaVez = System.currentTimeMillis()
            conversa.addLast(r)
            if (conversa.size > 5) conversa.removeFirst()
        }
        return r
    }

    private fun conversar(conteudo: JSONObject, pedido: String): Resposta {
        val agora = System.currentTimeMillis()
        val data = SimpleDateFormat("EEEE, d 'de' MMMM 'de' yyyy, HH:mm", Locale("pt", "BR")).format(Date(agora))
        val antes = synchronized(conversa) {
            if (agora - ultimaVez > 5 * 60_000) conversa.clear()
            conversa.joinToString("") { "Pessoa: ${it.pedido}\nSafira: ${it.texto}\n" }
        }
        val contexto = "[Agora: $data]\n" + (if (antes.isEmpty()) "" else "Conversa até aqui:\n$antes") + "Pedido atual:"
        return ler(enviar(
            JSONObject()
                .put("system_instruction", INSTRUCOES)
                .put("input", JSONArray().put(parte(contexto)).put(conteudo))
                // Pensar pouco: aqui a pressa vale mais. Nada fica guardado no servidor para continuar a conversa.
                .put("generation_config", JSONObject().put("thinking_level", "minimal").put("max_output_tokens", 1200))
                .put("store", false)
        ), pedido)
    }

    private fun ler(json: JSONObject, pedido: String): Resposta {
        val texto = StringBuilder()
        val passos = json.optJSONArray("steps") ?: JSONArray()
        for (i in 0 until passos.length()) {
            val p = passos.getJSONObject(i)
            if (p.optString("type") != "model_output") continue
            val partes = p.optJSONArray("content") ?: continue
            for (k in 0 until partes.length()) partes.getJSONObject(k).let { if (it.optString("type") == "text") texto.append(it.optString("text")) }
        }
        val tudo = texto.toString().trim()
        val resposta = tudo.substringAfter("RESPOSTA:", tudo).replace(Regex("[*#`]"), "").replace(Regex("\\s+"), " ").trim()
        if (resposta.isEmpty()) throw Falha("Não consegui montar uma resposta. Pergunte de outro jeito.")
        val dito = if ("PEDIDO:" in tudo) tudo.substringAfter("PEDIDO:").substringBefore("RESPOSTA:").trim() else ""
        return Resposta(pedido.ifEmpty { dito }, resposta)
    }

    private fun enviar(corpo: JSONObject): JSONObject {
        var falha = Falha("O Gemini não respondeu. Tente de novo daqui a pouco.")
        for (modelo in MODELOS) {
            val (codigo, texto) = postar(corpo.put("model", modelo).toString())
            if (codigo == 200) return JSONObject(texto).also { folga = 0 }
            android.util.Log.w("Safira", "$modelo respondeu $codigo: ${texto.replace(Regex("\\s+"), " ").take(300)}")
            if ("API_KEY" in texto || codigo == 401 || codigo == 403) {
                folga = System.currentTimeMillis() + 10 * 60_000
                throw Falha("A chave do Gemini não foi aceita. Confira nos ajustes.")
            }
            folga = System.currentTimeMillis() + if (codigo == 429 && "PerDay" in texto) 60 * 60_000 else 60_000
            falha = Falha(
                if (codigo == 429) "O limite grátis do Gemini acabou por agora. Os comandos comuns continuam funcionando."
                else "O Gemini está com problema agora. Tente de novo daqui a pouco."
            )
        }
        throw falha
    }

    private fun postar(corpo: String): Pair<Int, String> {
        val c = URL(ENDERECO).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.doOutput = true
            c.connectTimeout = 8_000
            c.readTimeout = 25_000
            c.setRequestProperty("Content-Type", "application/json")
            c.setRequestProperty("x-goog-api-key", chave)
            c.setRequestProperty("Api-Revision", "2026-05-20")
            c.outputStream.use { it.write(corpo.toByteArray()) }
            val codigo = c.responseCode
            return codigo to (if (codigo == 200) c.inputStream else c.errorStream)?.bufferedReader()?.readText().orEmpty()
        } finally {
            c.disconnect()
        }
    }
}
