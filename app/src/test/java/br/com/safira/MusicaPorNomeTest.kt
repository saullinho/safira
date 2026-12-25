package br.com.safira

import br.com.safira.dados.MusicaPorNome
import org.junit.Assert.assertEquals
import org.junit.Test

/** Titulos e artistas como a busca do iTunes devolveu, na ordem dela. */
class MusicaPorNomeTest {
    private fun escolhe(pedido: String, vararg faixas: Pair<String, String>) = faixas[MusicaPorNome.ordem(pedido, faixas.toList())[0]]

    @Test fun prefereOArtistaCitado() = assertEquals(
        "Aquarela (Acquarello)" to "Toquinho",
        escolhe(
            "aquarela do toquinho",
            "Aquarela Do Toquinho (Instrumental)" to "Miguel Ramirez, Adriano Martins, Federico Mosca & Orlando Martínez",
            "Aquarela (Acquarello)" to "Toquinho", "Aquarela" to "Toquinho", "Aquarela (Ao Vivo)" to "Toquinho"
        )
    )

    @Test fun semArtistaValeAOrdemDaBusca() = assertEquals(
        "Tempo Perdido" to "Legião Urbana",
        escolhe("tempo perdido", "Tempo Perdido" to "Legião Urbana", "Tempo Perdido (Ao Vivo) [Ao Vivo]" to "Zezé Di Camargo & Luciano", "Tempo Perdido" to "TIAGO IORC")
    )

    @Test fun naoCaiNaHomenagem() = assertEquals(
        "Evidências (Ao Vivo)" to "Chitãozinho & Xororó",
        escolhe("evidências do chitãozinho e xororó", "Evidências (Chitãozinho & Xororó)" to "Wagner Thomazoni", "Evidências (Ao Vivo)" to "Chitãozinho & Xororó")
    )

    @Test fun instrumentalSoSePedir() {
        val duas = arrayOf("Garota de Ipanema" to "Lisa Ono", "Garota de Ipanema (Instrumental)" to "Orquestra Azul")
        assertEquals(duas[0], escolhe("garota de ipanema", *duas.reversedArray()))
        assertEquals(duas[1], escolhe("garota de ipanema instrumental", *duas))
    }

    @Test fun aoVivoSoSePedir() {
        val duas = arrayOf("Trem Bala (Ao Vivo)" to "Ana Vilela", "Trem-Bala" to "Ana Vilela")
        assertEquals(duas[1], escolhe("trem bala da ana vilela", *duas))
        assertEquals(duas[0], escolhe("trem bala ao vivo", *duas))
    }
}
