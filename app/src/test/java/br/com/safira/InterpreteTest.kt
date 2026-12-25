package br.com.safira

import br.com.safira.cerebro.Comando
import br.com.safira.cerebro.Comando.*
import br.com.safira.cerebro.Dia
import br.com.safira.cerebro.Interprete
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InterpreteTest {
    private fun ok(fala: String, esperado: Comando) = assertEquals("\"$fala\"", esperado, Interprete.entender(fala))

    @Test fun exemplosDoPedido() {
        ok("Safira, que horas são?", Hora)
        ok("Safira, toque os clipes musicais do site JW", ClipesJw())
        ok("Safira, tocar Spotify", Spotify)
    }

    @Test fun comoOReconhecedorOfflineEscreve() {
        ok("safira toque os clipes musicais do site jota dá brilho", ClipesJw())
        ok("safira tocar pati vai", Spotify)
        ok("safira coloque um time de cinco minutos", Timer(300))
        ok("safira me acorde às sete horas", Alarme(7, 0))
        ok("safira quanto é vinte cinco vezes quatro", Conta("25 vezes 4 é igual a 100."))
    }

    @Test fun musica() {
        ok("Safira tocar Roberto Carlos no Spotify", SpotifyBusca("Roberto Carlos"))
        ok("toca Ivete Sangalo", SpotifyBusca("Ivete Sangalo"))
        ok("Safira, toca minha playlist", Spotify)
        ok("Safira tocar a última música do Spotify", Spotify)
        ok("abrir Spotify", Spotify)
        ok("Safira, próxima música", Proxima)
        ok("pular música", Proxima)
        ok("música anterior", Anterior)
        ok("pausar", Pausar)
        ok("Safira, pare a música", Parar)
        ok("continuar", Continuar)
        ok("que música é essa?", QualMusica)
        ok("Safira, pare", Parar)
        ok("tocar músicas do JW", ClipesJw())
    }

    @Test fun tempo() {
        ok("Qual é a previsão do tempo para hoje?", Clima(0, false, null))
        ok("vai chover amanhã?", Clima(1, true, null))
        ok("previsão do tempo em São Paulo amanhã", Clima(1, false, "São Paulo"))
        ok("como está o tempo no Rio de Janeiro", Clima(0, false, "Rio de Janeiro"))
        ok("previsão do tempo para a semana", Clima(-1, false, null))
        ok("vai chover no sábado", Clima(0, true, null, 7))
    }

    @Test fun relogioEAvisos() {
        ok("que dia é hoje", Data())
        ok("coloque um timer de 10 minutos", Timer(600))
        ok("coloque um cinco minutos", Timer(300))
        ok("coloca um vinte e cinco minutos", Timer(1500))
        assertTrue(Interprete.entender("coloque uma música de cinco minutos") !is Timer)
        assertTrue(Interprete.entender("coloque o volume em cinquenta") !is Timer)
        assertTrue(Interprete.entender("coloque um alarme para cinco horas") !is Timer)
        ok("timer de uma hora e meia", Timer(5400))
        ok("me acorde em vinte minutos", Timer(1200))
        ok("me acorda às 6:30", Alarme(6, 30))
        ok("colocar alarme para as sete e meia da noite", Alarme(19, 30))
        ok("alarme às 7h todos os dias", Alarme(7, 0, Dia(repete = "1234567")))
        ok("cancelar o timer", CancelarTimer)
        ok("cancelar o alarme", Cancelar("alarme", false))
        ok("quanto tempo falta", QuantoFalta)
        ok("me lembre de tomar o remédio às 8 da noite", Lembrete("tomar o remédio", 20, 0, null))
        ok("me lembra de desligar o fogão daqui a dez minutos", Lembrete("desligar o fogão", null, 0, 600))
        ok("me lembre de ligar para a mãe às nove e meia", Lembrete("ligar para a mãe", 9, 30, null))
        ok("me lembre de comprar pão", Lembrete("comprar pão", null, 0, null))
    }

    @Test fun listaEAjustes() {
        ok("Safira, adicione leite na lista de compras", ListaPor(listOf("leite")))
        ok("coloca pão e café na lista", ListaPor(listOf("pão", "café")))
        ok("tira o leite da lista de compras", ListaTirar("leite"))
        ok("o que tem na lista de compras", ListaLer)
        ok("limpar a lista de compras", ListaLimpar)
        ok("aumente o volume", VolumePasso(10))
        ok("volume cinco", Volume(5))
        ok("volume 70%", Volume(70))
        ok("modo claro", Tema("claro"))
        ok("Safira, coloque no tema escuro", Tema("escuro"))
        ok("mostrar as fotos", Tela(2))
        ok("abrir ajustes", Comando.Ajustes)
        ok("abrir o YouTube", Abrir("YouTube"))
    }

    @Test fun contasEConversa() {
        ok("quanto é 10 mais 5 vezes 2", Conta("10 mais 5 vezes 2 é igual a 20."))
        ok("quanto é 15% de 200", Conta("15 por cento de 200 é 30."))
        ok("quanto é 7 dividido por 2", Conta("7 dividido por 2 é igual a 3,5."))
        // De longe o "é" costuma sumir.
        ok("quanto oitenta dividido por cinco", Conta("80 dividido por 5 é igual a 16."))
        ok("conte uma piada", Piada)
        ok("quais são as notícias de hoje", Noticias)
        ok("bom dia", Conversa("cumprimento"))
        ok("obrigado", Conversa("obrigado"))
        ok("Safira, quem foi Santos Dumont?", Pergunta("quem foi Santos Dumont?"))
        ok("qual a capital da Austrália", Pergunta("qual a capital da Austrália"))
        ok("safira", Nada)
    }

    @Test fun numerosPorExtenso() {
        assertEquals("25", Interprete.numeros("vinte e cinco"))
        assertEquals("7 e 30", Interprete.numeros("sete e trinta"))
        assertEquals("10 e 15", Interprete.numeros("dez e quinze"))
        assertEquals("120", Interprete.numeros("cento e vinte"))
        assertEquals("2026", Interprete.numeros("dois mil e vinte e seis"))
        assertEquals("8 e meia", Interprete.numeros("oito e meia"))
    }

    @Test fun todaFraseOfflineTemSentido() {
        val pedacos = setOf("e meia", "minutos", "horas", "segundos", "da manhã", "da tarde", "da noite", "vinte trinta quarenta cinquenta sessenta")
        val sem = Interprete.FRASES.filter { it !in pedacos && !it.startsWith("um dois") }
            .filter { f -> Interprete.entender("safira $f", confiavel = false).let { it is Nada || it is Pergunta } }
        assertTrue("sem comando: $sem", sem.isEmpty())
    }

    @Test fun comecoDePerguntaNaoEComando() {
        val virou = Interprete.PERGUNTAS.filter { f -> Interprete.entender("safira $f", confiavel = false).let { it !is Nada && it !is Pergunta } }
        assertTrue("virou comando: $virou", virou.isEmpty())
    }
}
