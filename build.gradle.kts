buildscript {
    dependencies { classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.4.21") }
}
plugins { id("com.android.application") version "9.1.1" apply false }

// O projeto fica numa pasta do OneDrive. Os arquivos temporarios da compilacao
// vao para fora dela, para nao sincronizar milhares de arquivos a toa.
val saida = file("${System.getenv("LOCALAPPDATA") ?: System.getProperty("java.io.tmpdir")}/SafiraBuild")
layout.buildDirectory.set(saida.resolve("raiz"))
subprojects { layout.buildDirectory.set(saida.resolve(name)) }
