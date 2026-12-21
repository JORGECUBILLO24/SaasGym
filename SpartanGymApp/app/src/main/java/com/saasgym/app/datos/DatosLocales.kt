package com.saasgym.app.datos

import android.annotation.SuppressLint
import android.content.Context
import com.saasgym.app.network.RetrofitClient
import com.saasgym.app.network.SessionStore

/** Una sola base local y un solo repositorio para toda la app. */
@SuppressLint("StaticFieldLeak") // Guarda el contexto de la aplicación, que vive lo mismo que el proceso.
class DatosLocales private constructor(context: Context) {
    private val base = BaseLocal.abrir(context)

    val repositorio = RepositorioRutinas(
        base = base,
        cuentaActiva = { SessionStore.ultimaCuenta(context) },
        pedirRutinas = { RetrofitClient.apiService.obtenerRutinasSocio(it) }
    )

    companion object {
        @Volatile private var instancia: DatosLocales? = null

        fun de(context: Context): DatosLocales = instancia ?: synchronized(this) {
            instancia ?: DatosLocales(context.applicationContext).also { instancia = it }
        }

        fun repositorio(context: Context): RepositorioRutinas = de(context).repositorio
    }
}
