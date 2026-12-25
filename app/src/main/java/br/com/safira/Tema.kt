package br.com.safira

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import java.util.Calendar

class Cores(
    val escuro: Boolean,
    val fundo: Int,
    val cartaoCima: Int, val cartaoBaixo: Int, val corte: Int, val digito: Int,
    val texto: Int, val fraco: Int,
    val azul: Int, val painel: Int, val contorno: Int
)

/** Cores e letras. O visual e de terminal: letra monoespacada, fundo liso e azul-safira. */
object Tema {
    private fun c(s: String) = Color.parseColor(s)

    private val ESCURO = Cores(
        true, c("#000000"),
        c("#222224"), c("#1B1B1D"), c("#000000"), c("#D6D6D3"),
        c("#ECECEA"), c("#868A90"),
        c("#1EB4FF"), c("#0A0D11"), c("#292D33")
    )
    private val CLARO = Cores(
        false, c("#E9EAE5"),
        c("#FFFFFF"), c("#F5F6F2"), c("#D3D5CE"), c("#1D1F1D"),
        c("#1D1F1D"), c("#5C6268"),
        c("#0A68B0"), c("#FAFBFC"), c("#CDD1D6")
    )

    lateinit var mono: Typeface private set
    lateinit var negrito: Typeface private set
    lateinit var fina: Typeface private set
    val digitos: Typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)

    var cores = ESCURO
        private set

    fun iniciar(ctx: Context) {
        mono = ctx.resources.getFont(R.font.mono)
        negrito = ctx.resources.getFont(R.font.mono_bold)
        fina = ctx.resources.getFont(R.font.mono_fina)
        recalcular()
    }

    /** Devolve true se as cores mudaram. */
    fun recalcular(): Boolean {
        val claro = when (Ajustes.tema) {
            "claro" -> true
            "auto" -> Calendar.getInstance().get(Calendar.HOUR_OF_DAY) in 6..17
            else -> false
        }
        val nova = if (claro) CLARO else ESCURO
        val mudou = nova !== cores
        cores = nova
        return mudou
    }
}
