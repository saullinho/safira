package br.com.safira

import android.app.Application

class SafiraApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Ajustes.iniciar(this)
        Tema.iniciar(this)
    }
}
