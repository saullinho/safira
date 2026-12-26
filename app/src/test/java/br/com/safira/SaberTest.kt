package br.com.safira

import br.com.safira.dados.Saber
import br.com.safira.dados.Saber.Artigo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SaberTest {
    private val amazonas = "Rio Amazonas é o maior rio em vazão de água da Terra e o segundo mais extenso do mundo, após o Rio Nilo."
    private fun rio(vararg textos: String) = Saber.recorde("maior rio", listOf("mundo"), textos.map { Artigo("Rio Tal", it) })

    @Test fun parentesesDentroDeParenteses() = assertEquals(
        "Paris é a capital e a mais populosa cidade da França, com uma população estimada de 2,04 milhões de habitantes. Desde o século XVII, é um dos principais centros da Europa.",
        Saber.responder("paris", listOf(Artigo("Paris", "Paris (pronúncia em francês: \u200b[paʁi] ()) é a capital e a mais populosa cidade da França, com uma população estimada (em janeiro de 2020) de 2,04 milhões de habitantes. Desde o século XVII, é um dos principais centros da Europa. Outra frase.")))
    )

    @Test fun assuntoDaPergunta() {
        assertEquals("capital da franca", Saber.assunto("Qual a capital da França?"))
        assertEquals("capital da franca", Saber.assunto("qual é a capital da França"))
        assertEquals("nasceu pele", Saber.assunto("onde nasceu Pelé"))
        assertEquals("paris", Saber.assunto("onde fica Paris"))
        assertEquals("cores do arco iris", Saber.assunto("quais as cores do arco-íris"))
        assertEquals("santos dumont", Saber.assunto("quem foi Santos Dumont"))
    }

    @Test fun acentosDaPergunta() {
        assertEquals("frança", Saber.comAcentos("franca", "Qual é a capital da França?"))
        assertEquals("capital da frança", Saber.comAcentos("capital da franca", "qual a capital da frança"))
        assertEquals("pelé", Saber.comAcentos("pele", "onde nasceu Pelé?"))
        assertEquals("arco íris", Saber.comAcentos("arco iris", "o que é arco-íris"))
        assertEquals("copa de 2014", Saber.comAcentos("copa de 2014", "quem ganhou a copa de 2014"))
    }

    @Test fun recordes() {
        assertEquals(amazonas, rio("Outra frase qualquer.", amazonas))
        assertEquals("Júpiter é o maior planeta do Sistema Solar, tanto em diâmetro quanto em massa.",
            Saber.recorde("maior planeta", listOf("sistema", "solar"), listOf(Artigo("Júpiter (planeta)", "Júpiter é o maior planeta do Sistema Solar, tanto em diâmetro quanto em massa. Fim."))))
        assertEquals("Everest: É a montanha mais alta da Terra.", Saber.recorde("montanha mais alta", listOf("mundo"), listOf(Artigo("Everest", "É a montanha mais alta da Terra."))))
    }

    @Test fun oQueNaoEhRecorde() {
        assertNull(rio("O Nilo é o segundo maior rio do mundo."))
        assertNull(rio("O Paraná é um dos maiores rios do mundo."))
        assertNull(rio("O Tietê não é o maior rio do mundo."))
        assertNull(rio("O Nilo já foi considerado o maior rio do mundo."))
        assertNull(rio("O Nilo foi tido como o maior rio do mundo."))
        assertNull(rio("O Danúbio é o maior rio da Europa e o nono do mundo."))
        assertNull(Saber.recorde("montanha mais alta", listOf("mundo"), listOf(Artigo("Lista das montanhas mais altas", "O Chimborazo é a montanha mais alta da Terra."))))
    }

    /** "Qual e o maior rio do mundo" ouvido sem o "rio": sem o nome da coisa nao ha o que procurar. */
    @Test fun semONomeDaCoisa() {
        assertNull(Saber.wikipedia("qual é o maior do mundo"))
        for (p in listOf("qual é o maior", "qual é o maior do mundo", "qual a melhor", "quais são os menor da cidade")) assertTrue(p, Saber.incompleta(p))
        for (p in listOf("qual é o maior rio do mundo", "o que é maior de idade", "qual a melhor época do ano", "quem foi Santos Dumont", "o que é maioridade")) assertFalse(p, Saber.incompleta(p))
    }
}
