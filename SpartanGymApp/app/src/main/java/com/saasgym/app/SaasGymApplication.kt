package com.saasgym.app

import android.app.Application
import com.saasgym.app.datos.DatosLocales
import com.saasgym.app.network.RetrofitClient
import com.saasgym.app.network.SessionStore

/**
 * Prepara la conexión antes que cualquier pantalla: Android puede abrir la app solo para subir lo
 * pendiente, sin [MainActivity], y esa subida necesita la sesión.
 */
class SaasGymApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        RetrofitClient.init(this)
        SessionStore.cargar(this)?.let { RetrofitClient.setAuthToken(it.token) }
        DatosLocales.de(this).alAbrir()
    }
}
