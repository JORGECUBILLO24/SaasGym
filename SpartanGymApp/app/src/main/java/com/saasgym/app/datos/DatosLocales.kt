package com.saasgym.app.datos

import android.content.Context
import com.saasgym.app.network.MarcarEjercicioRequest
import com.saasgym.app.network.RetrofitClient
import com.saasgym.app.network.SessionStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Una sola base local para toda la app, y lo que trabaja sobre ella. */
class DatosLocales internal constructor(context: Context, base: BaseLocal) {
    /** Lo que se guarda en el celular termina de guardarse aunque la pantalla se cierre. */
    val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val repositorio = RepositorioRutinas(
        base = base,
        cuentaActiva = { SessionStore.ultimaCuenta(context) },
        pedirRutinas = { RetrofitClient.apiService.obtenerRutinasSocio(it) },
        programarSubida = { SubidaPendientes.programar(context) }
    )

    val subidor = SubidorChecks(
        base = base,
        sesionActual = { SessionStore.cargar(context) },
        cuentaActiva = { SessionStore.ultimaCuenta(context) }
    ) { token, check ->
        RetrofitClient.apiService.marcarEjercicioCompletado(
            check.rutinaId, check.ejercicioId, MarcarEjercicioRequest(check.completado, check.fecha), "Bearer $token"
        )
    }

    companion object {
        @Volatile private var instancia: DatosLocales? = null

        fun de(context: Context): DatosLocales = instancia ?: synchronized(this) {
            instancia ?: context.applicationContext.let { DatosLocales(it, BaseLocal.abrir(it)) }.also { instancia = it }
        }

        internal fun usar(datos: DatosLocales?) { instancia = datos }
    }
}
