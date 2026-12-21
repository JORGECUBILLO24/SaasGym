package com.saasgym.app.datos

import android.content.Context
import android.util.Log
import androidx.room.withTransaction
import com.saasgym.app.network.MarcarEjercicioRequest
import com.saasgym.app.network.RetrofitClient
import com.saasgym.app.network.SesionGuardada
import com.saasgym.app.network.SessionStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Una sola base local para toda la app, y lo que trabaja sobre ella. */
class DatosLocales internal constructor(private val context: Context, private val base: BaseLocal) {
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

    /**
     * Guarda la sesión nueva y borra lo que dejó otra cuenta, antes de mostrar nada. La sesión se
     * guarda primero: así, una respuesta atrasada de la cuenta anterior ya no puede escribir.
     */
    suspend fun entrar(sesion: SesionGuardada) {
        RetrofitClient.setAuthToken(sesion.token)
        SessionStore.guardar(context, sesion)
        // En su propio alcance: si la pantalla de inicio se cierra, el borrado termina igual.
        alcance.launch { ponerAlDia(revivirDetenidos = true) }.join()
    }

    /** Cerrar sesión de verdad. Una sesión vencida no pasa por aquí: no borra nada. */
    fun cerrarSesion(): Job {
        SessionStore.limpiar(context)
        RetrofitClient.setAuthToken(null)
        runCatching { SubidaPendientes.cancelar(context) }
        return alcance.launch { ponerAlDia() }
    }

    /**
     * Al arrancar el proceso: termina un borrado que se cortó. Puede haberlo arrancado Android solo
     * para subir lo pendiente, así que no toca una subida ya programada ni su espera.
     */
    fun alAbrir(): Job = alcance.launch { ponerAlDia(enseguida = false) }

    /** El socio volvió a la app: lo pendiente se intenta subir ya. */
    fun alMostrar(): Job = alcance.launch { ponerAlDia() }

    /**
     * Deja solo los datos de la cuenta activa, más lo pendiente de cualquiera, y programa la subida
     * de lo suyo. Si la base falla no impide entrar ni salir: todo lo local va separado por cuenta y
     * se vuelve a intentar al abrir la app.
     */
    private suspend fun ponerAlDia(enseguida: Boolean = true, revivirDetenidos: Boolean = false) {
        try {
            val hayPendientes = base.withTransaction {
                // Se mira dentro de la transacción: es la cuenta del momento, no la de cuando se pidió.
                val activa = SessionStore.ultimaCuenta(context)
                base.rutinas().borrarAjenas(activa?.gimnasio.orEmpty(), activa?.usuarioId.orEmpty())
                base.checks().borrarSubidosAjenos(activa?.gimnasio.orEmpty(), activa?.usuarioId.orEmpty())
                if (activa != null && revivirDetenidos) base.checks().revivirDetenidos(activa.gimnasio, activa.usuarioId)
                activa != null && base.checks().de(activa.gimnasio, activa.usuarioId).any { it.estado == CheckLocal.PENDIENTE }
            }
            if (hayPendientes && SessionStore.cargar(context) != null) SubidaPendientes.programar(context, enseguida)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("DatosLocales", "No se pudo ordenar lo guardado en el celular", e)
        }
    }

    companion object {
        @Volatile private var instancia: DatosLocales? = null

        fun de(context: Context): DatosLocales = instancia ?: synchronized(this) {
            instancia ?: context.applicationContext.let { DatosLocales(it, BaseLocal.abrir(it)) }.also { instancia = it }
        }

        internal fun usar(datos: DatosLocales?) { instancia = datos }
    }
}
