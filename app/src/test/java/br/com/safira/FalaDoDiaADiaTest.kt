package br.com.safira

import br.com.safira.cerebro.Avisos
import br.com.safira.cerebro.Comando
import br.com.safira.cerebro.Comando.*
import br.com.safira.cerebro.Dia
import br.com.safira.cerebro.Interprete
import br.com.safira.dados.ListaJw
import br.com.safira.dados.ClipesJw as ClipesJwDados
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

/** Jeitos comuns de pedir a mesma coisa. */
class FalaDoDiaADiaTest {
    private fun conferir(vararg casos: Pair<String, Comando>) {
        val erros = casos.mapNotNull { (fala, esperado) ->
            val veio = Interprete.entender("Safira, $fala")
            if (veio == esperado) null else "\"$fala\": esperava ${mostrar(esperado)}, veio ${mostrar(veio)}"
        }
        assertTrue("\n" + erros.joinToString("\n"), erros.isEmpty())
    }

    private fun mostrar(c: Comando) = if (c.toString().contains('@')) c.javaClass.simpleName else c.toString()
    private val todo = Dia(repete = "1234567")

    @Test fun horaEData() = conferir(
        "qual é a hora" to Hora, "me diz a hora" to Hora, "que horas são agora" to Hora, "que horas é" to Hora,
        "que dia é hoje?" to Data(), "que dia é amanhã?" to Data(1), "que dia foi ontem" to Data(-1), "hoje é que dia" to Data(),
        "que mês é esse" to Data(), "em que ano estamos" to Data(), "que dia é depois de amanhã" to Data(2)
    )

    @Test fun volume() = conferir(
        "mais baixo" to VolumePasso(-10), "fala mais baixo" to VolumePasso(-10), "mais alto" to VolumePasso(10), "aumenta" to VolumePasso(10),
        "abaixa um pouco" to VolumePasso(-10), "abaixa o som um pouco mais" to VolumePasso(-10), "aumenta o volume que está baixo" to VolumePasso(10),
        "abaixa a música" to VolumePasso(-10), "aumenta o som" to VolumePasso(10), "coloca mais alto" to VolumePasso(10),
        "volume no máximo" to Volume(100), "tira o som" to Volume(0), "volume na metade" to Volume(50), "qual é o volume?" to VolumeAtual
    )

    /** O numero vai de 0 a 100 e vale o que a pessoa disse, tanto para subir como para descer. */
    @Test fun volumeNoNumeroCerto() = conferir(
        "abaixe o volume pra 20%" to Volume(20), "abaixe pra 20" to Volume(20), "abaixe o volume para vinte por cento" to Volume(20), "abaixe pra vinte" to Volume(20),
        "aumente o volume pra 35" to Volume(35), "aumenta pra setenta e cinco por cento" to Volume(75), "aumenta o volume para 8" to Volume(8),
        "abaixa o volume pra 10" to Volume(10), "coloca o volume em 30%" to Volume(30), "volume 10" to Volume(10), "volume cinquenta" to Volume(50),
        "coloca o volume da música em 5" to Volume(5), "deixa em 25 por cento" to Volume(25), "abaixa o volume de 50 para 20" to Volume(20),
        "abaixa a música pra 20 por cento" to Volume(20), "abaixa o Spotify pra 40%" to Volume(40), "abaixa o esporte vai para quarenta" to Volume(40),
        "aumente o volume do Spotify pra 60 %" to Volume(60), "aumente o volume 20" to Volume(20, 1), "abaixa 15" to Volume(15, -1),
        "aumenta mais 10" to VolumePasso(10), "abaixe o volume em 5%" to VolumePasso(-5), "aumente o volume em 10 pontos" to VolumePasso(10)
    )

    @Test fun cemSoaComoSem() = conferir(
        "volume sem" to Volume(100, 0), "volume em sem" to Volume(100, 0), "aumente o volume para sem" to Volume(100, 0), "aumente parar sem som" to Volume(100, 0),
        "aumenta pra sem por cento" to Volume(100, 0), "volume cem" to Volume(100, 0), "volume em cem" to Volume(100, 0), "volume parar vinte" to Volume(20, 0),
        "sem som" to Volume(0, 0), "ficar sem som" to Volume(0, 0), "volume sem som" to Volume(0, 0)
    )

    @Test fun degrauMaisPertoDoVolumePedido() =
        assertEquals(listOf(0, 1, 2, 3, 5, 8, 11, 15), listOf(0, 1, 10, 20, 35, 50, 75, 100).map { br.com.safira.musica.Volume.degrau(it, 15) })

    @Test fun naoEVolume() {
        for (f in listOf("qual é o volume da Terra", "abaixa a temperatura pra 20", "quanto é 20 por cento de 50", "toca um som mais animado", "toca mais uma música", "coloca um som"))
            Interprete.entender(f).let { assertTrue("\"$f\" virou $it", it !is Volume && it !is VolumePasso && it !is VolumeAtual) }
        // Sem internet, espera a pessoa terminar de dizer o numero.
        assertTrue(Interprete.entender("abaixe o volume pra", false) is Nada)
    }

    @Test fun clipesDoJw() = conferir(
        "toque os clipes do JW" to ClipesJw(), "toca uma música do JW" to ClipesJw(), "abre os clipes musicais" to ClipesJw(), "toque as músicas do site JW" to ClipesJw(),
        "toca os vídeos do JW" to ClipesJw(ListaJw.VIDEOS), "mostra os clipes do JW" to ClipesJw(ListaJw.VIDEOS), "quero ver os clipes do JW" to ClipesJw(ListaJw.VIDEOS),
        "próximo clipe" to Proxima, "pula esse clipe" to Proxima, "clipe anterior" to Anterior, "pausar o clipe" to Pausar,
        "para o clipe" to Parar, "fecha o vídeo" to Parar, "fechar os clipes" to Parar, "continuar o clipe" to Continuar,
        "abre o JW Library" to Abrir("JW Library")
    )

    @Test fun outrasListasDoJw() = conferir(
        "toque os cânticos em coral do JW" to ClipesJw(ListaJw.CORAL), "toca os cânticos em coral" to ClipesJw(ListaJw.CORAL), "cânticos em coral" to ClipesJw(ListaJw.CORAL),
        "toque as músicas internacionais do site JW" to ClipesJw(ListaJw.INTERNACIONAIS), "toca músicas internacionais" to ClipesJw(ListaJw.INTERNACIONAIS),
        "toca músicas internacionais no Spotify" to SpotifyBusca("internacionais"),
        "toque os cânticos do JW" to ClipesJw(ListaJw.CANTADOS), "toca um cântico" to ClipesJw(ListaJw.CANTADOS), "toque os cânticos das reuniões" to ClipesJw(ListaJw.REUNIOES),
        "toca as músicas infantis do JW" to ClipesJw(ListaJw.CRIANCAS), "toque as músicas para crianças do JW" to ClipesJw(ListaJw.CRIANCAS),
        "toca as melodias do reino" to ClipesJw(ListaJw.MELODIAS), "tocar os cânticos instrumentais" to ClipesJw(ListaJw.INSTRUMENTAIS),
        "toque o cântico 151" to ClipesJw(ListaJw.CANTADOS, "151"), "toca o cântico número cento e vinte do JW" to ClipesJw(ListaJw.CANTADOS, "120"),
        "toca o cântico 5 em coral" to ClipesJw(ListaJw.CORAL, "5"), "toca o cântico número um" to ClipesJw(ListaJw.CANTADOS, "1"), "toque Longe Nunca Mais do JW" to ClipesJw(ListaJw.CLIPES, "longe nunca mais"),
        "próximo cântico" to Proxima, "para os cânticos" to Parar
    )

    @Test fun achaAMusicaDoJwPeloNomeOuNumero() {
        val t = listOf("Não Vou Baixar as Minhas Mãos", "Longe, Nunca Mais", "Confio em Ti", "3. Jeová, minha força e esperança", "151. Ele chamará")
        assertEquals(1, ClipesJwDados.achar("longe nunca mais", t))
        assertEquals(0, ClipesJwDados.achar("vou baixar minhas maos", t))
        assertEquals(3, ClipesJwDados.achar("3", t))
        assertEquals(4, ClipesJwDados.achar("151", t))
        assertEquals(null, ClipesJwDados.achar("15", t))
        assertEquals(null, ClipesJwDados.achar("novas", t))
    }

    @Test fun musica() = conferir(
        "coloca uma música" to Spotify, "bota um som" to Spotify, "põe minha playlist" to Spotify, "toca música" to Spotify, "abre o Spotify" to Spotify,
        "toca uma música do Roberto Carlos" to SpotifyBusca("Roberto Carlos"), "coloca Roberto Carlos" to SpotifyBusca("Roberto Carlos"),
        "coloca Roberto Carlos no Spotify" to SpotifyBusca("Roberto Carlos"), "toca o Roberto Carlos aí" to SpotifyBusca("Roberto Carlos"),
        "toque a playlist forró das antigas" to SpotifyBusca("forró das antigas"), "toca a música Evidências" to SpotifyBusca("Evidências"),
        "toca Asa Branca do Luiz Gonzaga no Spotify" to SpotifyBusca("Asa Branca do Luiz Gonzaga"), "quero ouvir Trem Bala" to SpotifyBusca("Trem Bala"),
        "toca a próxima" to Proxima, "passa essa música" to Proxima, "próxima" to Proxima, "volta a música" to Anterior,
        "para a música" to Parar, "desliga a música" to Parar, "para o Spotify" to Parar, "pausa a música" to Pausar,
        "que música é essa" to QualMusica, "qual o nome dessa música" to QualMusica, "quem canta essa música" to QualMusica
    )

    @Test fun controlesDoSpotify() = conferir(
        "pausar Spotify" to Pausar, "pausar esporte vai" to Pausar, "pausar esporte faz" to Pausar, "pausa o pati vai" to Pausar, "pausar no Spotify" to Pausar,
        "pausa a música do Spotify" to Pausar, "parar Spotify" to Parar, "pare o esporte vai" to Parar, "fechar esporte vai" to Parar, "desliga o Spotify" to Parar,
        "próxima música no Spotify" to Proxima, "próxima música no esporte vai" to Proxima, "continuar esporte vai" to Continuar, "continua no Spotify" to Continuar,
        "aumenta o volume do Spotify" to VolumePasso(10), "que música está tocando no Spotify" to QualMusica, "tocar no Spotify" to Spotify,
        "tocar esporte vai" to Spotify, "toca Roberto Carlos no esporte vai" to SpotifyBusca("Roberto Carlos"), "abrir esporte faz" to Spotify
    )

    @Test fun telas() = conferir(
        "volte para o relógio" to Tela(0), "volta pro relógio" to Tela(0), "volte para a tela inicial" to Tela(0), "vai para a tela inicial" to Tela(0), "tela inicial" to Tela(0),
        "volta pra tela principal" to Tela(0), "tela do relógio" to Tela(0), "mostre as fotos" to Tela(2), "tela das fotos" to Tela(2), "abrir esporte vai vai" to Spotify
    )

    @Test fun alarmes() = conferir(
        "me acorda amanhã às 6" to Alarme(6, 0, Dia(mais = 1)), "me acorde às cinco e meia da manhã" to Alarme(5, 30),
        "coloca o alarme pras 7 da noite" to Alarme(19, 0), "alarme às 6 de segunda a sexta" to Alarme(6, 0, Dia(repete = "23456")),
        "me acorda todo dia às 6 e 15" to Alarme(6, 15, todo), "alarme para sábado às 9 da manhã" to Alarme(9, 0, Dia(semana = 7)),
        "alarme toda quinta e domingo às 18h" to Alarme(18, 0, Dia(repete = "15")), "me acorda amanhã" to Alarme(null, 0, Dia(mais = 1)),
        "coloca um alarme" to Alarme(null), "me acorda às 6 para tirar o lixo" to Alarme(6, 0), "me acorda daqui a meia hora" to Timer(1800),
        "cancela o alarme das 7" to Cancelar("alarme", false, 7), "cancela o alarme das seis e meia da manhã" to Cancelar("alarme", false, 6, 30),
        "desliga o alarme" to Cancelar("alarme", false), "cancelar todos os alarmes" to Cancelar("alarme", true), "apaga os lembretes" to Cancelar("lembrete", true),
        "quais alarmes eu tenho" to LerAlarmes, "quais são os meus lembretes" to LerAlarmes, "soneca" to Soneca(10), "mais 5 minutos" to Soneca(5),
        "quero cancelar o timer" to CancelarTimer, "marca 10 minutos" to Timer(600), "me avisa daqui a 1 hora" to Timer(3600)
    )

    @Test fun lembretes() = conferir(
        "me lembre amanhã às 8 da noite de pagar a luz" to Lembrete("pagar a luz", 20, dia = Dia(mais = 1)),
        "me lembre de pagar a conta amanhã às 10" to Lembrete("pagar a conta", 10, dia = Dia(mais = 1)),
        "me lembre de tomar o remédio todo dia às 8 da manhã" to Lembrete("tomar o remédio", 8, dia = todo),
        "me lembra da reunião toda quinta às 7 da noite" to Lembrete("reunião", 19, dia = Dia(repete = "5")),
        "me lembra na segunda às 9 de ligar para o banco" to Lembrete("ligar para o banco", 9, dia = Dia(semana = 2)),
        "me lembra de comprar carne para o almoço de domingo às 10" to Lembrete("comprar carne para o almoço de domingo", 10),
        "me lembre de cancelar o alarme às 9" to Lembrete("cancelar o alarme", 9),
        "me lembra amanhã de pagar a luz" to Lembrete("pagar a luz", null, dia = Dia(mais = 1)),
        "criar um lembrete" to Lembrete("", null)
    )

    @Test fun respostaDeParaQueHoras() {
        fun ok(p: Comando, resposta: String, c: Comando) = assertEquals("\"$resposta\"", c, Interprete.completar(p, resposta))
        val luz = Lembrete("pagar a luz", null, dia = Dia(mais = 1))
        ok(luz, "às oito da noite", luz.copy(hora = 20))
        ok(luz, "8 horas", luz.copy(hora = 8))
        ok(luz, "daqui a duas horas", luz.copy(emSegundos = 7200))
        ok(luz, "sexta às 10", luz.copy(hora = 10, dia = Dia(semana = 6)))
        ok(luz, "cancelar", Parar)
        ok(Alarme(null, 0, Dia(mais = 1)), "seis e meia", Alarme(6, 30, Dia(mais = 1)))
        ok(Lembrete("", null, dia = todo), "beber água às 3 da tarde", Lembrete("beber água", 15, dia = todo))
    }

    @Test fun clima() = conferir(
        "quantos graus está fazendo" to Clima(0, false, null), "qual a temperatura agora" to Clima(0, false, null), "vai fazer sol amanhã" to Clima(1, false, null),
        "previsão do tempo de Natal" to Clima(0, false, "Natal"), "como está o tempo em Fortaleza agora" to Clima(0, false, "Fortaleza"),
        "previsão do tempo de amanhã" to Clima(1, false, null), "como está o tempo lá fora" to Clima(0, false, null), "vai chover de noite" to Clima(0, true, null),
        "previsão do tempo para o fim de semana" to Clima(-1, false, null), "como vai estar o tempo em Fortaleza amanhã" to Clima(1, false, "Fortaleza"),
        "o que é chuva ácida" to Pergunta("o que é chuva ácida")
    )

    @Test fun oResto() = conferir(
        "o que tem na minha lista" to ListaLer, "coloca ovos na minha lista de compras" to ListaPor(listOf("ovos")), "coloca arroz, feijão e carne na lista" to ListaPor(listOf("arroz feijão", "carne")),
        "volta" to Tela(0), "coloca as fotos" to Tela(2), "coloca o relógio" to Tela(0), "próxima foto" to Tela(2), "coloca no modo claro" to Tema("claro"),
        "tá me ouvindo?" to Conversa("ouvindo"), "você está me ouvindo" to Conversa("ouvindo"), "tchau" to Conversa("tchau"), "tudo bem?" to Conversa("tudo bem"),
        "troque de voz" to Voz(), "muda essa voz" to Voz(), "quero outra voz" to Voz(), "voz jovem" to Voz("jovem"), "coloca a voz suave" to Voz("suave"), "fala com a voz calma" to Voz("calma"), "abre o WhatsApp" to Abrir("WhatsApp"),
        "o que é a fotossíntese" to Pergunta("o que é a fotossíntese"), "quanto é 25 vezes 4" to Conta("25 vezes 4 é igual a 100.")
    )

    @Test fun proximaVezDoAlarme() {
        // sexta-feira, 25 de dezembro de 2026, 14:30
        val agora = Calendar.getInstance().run { clear(); set(2026, Calendar.DECEMBER, 25, 14, 30, 10); timeInMillis }
        fun ok(esperado: String, hora: Int, minuto: Int, dia: Dia = Dia()) {
            val c = Calendar.getInstance().apply { timeInMillis = Avisos.proximaVez(hora, minuto, dia, agora) }
            assertEquals("$hora:$minuto $dia", esperado, "%d/%d %d:%02d".format(c.get(Calendar.DAY_OF_MONTH), c.get(Calendar.MONTH) + 1, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE)))
        }
        ok("25/12 20:00", 20, 0)
        ok("26/12 7:00", 7, 0)
        ok("26/12 14:30", 14, 30)
        ok("26/12 20:00", 20, 0, Dia(mais = 1))
        ok("27/12 8:00", 8, 0, Dia(mais = 2))
        ok("28/12 9:00", 9, 0, Dia(semana = 2))
        ok("25/12 18:00", 18, 0, Dia(semana = 6))
        ok("1/1 9:00", 9, 0, Dia(semana = 6))
        ok("28/12 6:00", 6, 0, Dia(repete = "23456"))
        ok("25/12 15:00", 15, 0, Dia(repete = "23456"))
        ok("27/12 6:00", 6, 0, Dia(repete = "15"))
        ok("26/12 6:00", 6, 0, todo)
    }
}
