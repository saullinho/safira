package br.com.safira

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Preferencias do usuario, guardadas so dentro do app. */
object Ajustes {
    private lateinit var p: SharedPreferences

    fun iniciar(c: Context) {
        p = c.getSharedPreferences("safira", Context.MODE_PRIVATE)
    }

    /** "escuro", "claro" ou "auto" (claro das 6h as 18h). */
    var tema: String
        get() = p.getString("tema", "escuro")!!
        set(v) = p.edit().putString("tema", v).apply()

    /** Segundos em cada tela do looping. */
    var segundos: Int
        get() = p.getInt("segundos", 20)
        set(v) = p.edit().putInt("segundos", v).apply()

    var escuta: Boolean
        get() = p.getBoolean("escuta", true)
        set(v) = p.edit().putBoolean("escuta", v).apply()

    /** Cidade escolhida a mao; vazia = usar a localizacao do tablet. */
    var cidade: String
        get() = p.getString("cidade", "")!!
        set(v) = p.edit().putString("cidade", v).apply()

    /** O Google so tem duas vozes femininas brasileiras (pte e afs): as outras sao elas com outro tom e outro ritmo. */
    class Timbre(val nome: String, val base: String, val tom: Float, val ritmo: Float)
    val VOZES = listOf(
        Timbre("clara", "pte", 1f, 1f), Timbre("suave", "afs", 1f, 1f), Timbre("jovem", "pte", 1.07f, 1.04f),
        Timbre("doce", "afs", 1.07f, 1f), Timbre("calma", "pte", 0.87f, 0.94f), Timbre("madura", "afs", 0.83f, 0.96f)
    )
    var voz: Int
        get() = p.getInt("timbre", 0).coerceIn(VOZES.indices)
        set(v) = p.edit().putInt("timbre", v).apply()

    fun texto(chave: String): String? = p.getString(chave, null)
    fun guardar(chave: String, valor: String?) = p.edit().putString(chave, valor).apply()

    /** Chave do Gemini, cifrada com uma chave que nao sai do tablet. */
    var chaveIA: String?
        get() = try { texto("chave")?.let { decifrar(it) } } catch (e: Exception) { null }
        set(v) = guardar("chave", if (v.isNullOrBlank()) null else cifrar(v.trim()))

    val temChave get() = texto("chave") != null

    private fun segredo(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey("safira", null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(
                KeyGenParameterSpec.Builder("safira", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build()
            )
        }.generateKey()
    }

    private fun cifrar(s: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, segredo()) }
        return Base64.encodeToString(c.iv + c.doFinal(s.toByteArray()), Base64.NO_WRAP)
    }

    private fun decifrar(s: String): String {
        val b = Base64.decode(s, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, segredo(), GCMParameterSpec(128, b, 0, 12))
        return String(c.doFinal(b, 12, b.size - 12))
    }
}
