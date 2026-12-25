package com.saasgym.app.datos

import android.content.Context
import android.util.Log
import androidx.room.withTransaction
import com.saasgym.app.network.MarcarEjercicioRequest
import com.saasgym.app.network.RetrofitClient
import com.saasgym.app.network.SaasGymApi
import com.saasgym.app.network.SesionGuardada
import com.saasgym.app.network.SessionStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Una sola base local para toda la app, y lo que trabaja sobre ella. */
class DatosLocales internal constructor(
    private val context: Context,
    private val base: BaseLocal,
    private val api: () -> SaasGymApi = { RetrofitClient.apiService }
) {
    /** Lo que se guarda en el celular termina de guardarse aunque la pantalla se cierre. */
    val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val repositorio = RepositorioRutinas(
        base = base,
        cuentaActiva = { SessionStore.ultimaCuenta(context) },
        pedirRutinas = { api().obtenerRutinasSocio(it) },
        programarSubida = { SubidaPendientes.programar(context) }
    )

    val registro = RegistroSeries(
        base = base,
        cuentaActiva = { SessionStore.ultimaCuenta(context) },
        sesionActual = { SessionStore.cargar(context) },
        pedirResumen = { token -> api().resumenEntrenamientos("Bearer $token") },
        pedirAnterior = { token, ejercicioId, antesDe -> api().sesionesDeEjercicio(ejercicioId, antesDe, 1, "Bearer $token") },
        programarSubida = { SubidaPendientes.programar(context) }
    )

    val subidor = SubidorPendientes(
        SubidorSeries(
            base = base,
            sesionActual = { SessionStore.cargar(context) },
            cuentaActiva = { SessionStore.ultimaCuenta(context) }
        ) { token, envio -> api().sincronizarSeries(envio, "Bearer $token") },
        SubidorChecks(
            base = base,
            sesionActual = { SessionStore.cargar(context) },
            cuentaActiva = { SessionStore.ultimaCuenta(context) }
        ) { token, check ->
            api().marcarEjercicioCompletado(
                check.rutinaId, check.ejercicioId, MarcarEjercicioRequest(check.completado, check.fecha), "Bearer $token"
            )
        }
    )

    /** El socio eligió «Subir y cerrar» y todavía está subiendo. */
    @Volatile var cerrando = false
        private set

    /**
     * Guarda la sesión nueva y borra lo que dejó otra cuenta, antes de mostrar nada. La sesión se
     * guarda primero: así, una respuesta atrasada de la cuenta anterior ya no puede escribir.
     */
    suspend fun entrar(sesion: SesionGuardada) {
        RetrofitClient.setAuthToken(sesion.token)
        SessionStore.guardar(context, sesion)
        // En su propio alcance: si la pantalla de inicio se cierra, el borrado termina igual.
        alcance.launch { ponerAlDia(revivirDetenidos = true) }.join()
        runCatching { AvisosCelular.programar(context) }
    }

    /**
     * Para «Subir y cerrar»: intenta subir todo ahora, también lo que la API había rechazado, y dice
     * cuántas series y checks quedan. No cierra la sesión: eso lo decide quien llama.
     */
    suspend fun subirTodo(): Int {
        val cuenta = SessionStore.ultimaCuenta(context) ?: return 0
        cerrando = true
        try {
            repositorio.reintentarDetenidos(cuenta)
            subidor.subir()
            return base.withTransaction {
                base.series().de(cuenta.gimnasio, cuenta.usuarioId).count { it.estado != SerieLocal.SUBIDA } +
                    base.checks().de(cuenta.gimnasio, cuenta.usuarioId).count { it.estado == CheckLocal.PENDIENTE || it.estado == CheckLocal.DETENIDO }
            }
        } finally {
            cerrando = false
        }
    }

    /** Cerrar sesión de verdad. Una sesión vencida no pasa por aquí: no borra nada. */
    fun cerrarSesion(): Job {
        SessionStore.limpiar(context)
        RetrofitClient.setAuthToken(null)
        runCatching { SubidaPendientes.cancelar(context) }
        runCatching { AvisosCelular.cancelar(context) }
        return alcance.launch { ponerAlDia() }
    }

    /**
     * Al arrancar el proceso: termina un borrado que se cortó. Puede haberlo arrancado Android solo
     * para subir lo pendiente, así que no toca una subida ya programada ni su espera.
     */
    fun alAbrir(): Job = alcance.launch { ponerAlDia(enseguida = false) }

    /** El socio volvió a la app: lo pendiente se intenta subir ya. */
    fun alMostrar(): Job = alcance.launch {
        // También para quien ya había entrado cuando actualizó la app.
        if (SessionStore.cargar(context) != null) runCatching { AvisosCelular.programar(context) }
        ponerAlDia()
    }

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
                val gimnasio = activa?.gimnasio.orEmpty()
                val usuario = activa?.usuarioId.orEmpty()
                base.rutinas().borrarAjenas(gimnasio, usuario)
                base.checks().borrarSubidosAjenos(gimnasio, usuario)
                base.series().borrarSubidasAjenas(gimnasio, usuario)
                base.series().olvidarPlanesAjenos(gimnasio, usuario)
                base.series().borrarSubidasViejas(antesDe = System.currentTimeMillis() - TREINTA_DIAS)
                base.series().borrarSesionesVacias()
                base.resumen().borrarAjenas(gimnasio, usuario)
                base.resumen().borrarUnidadesAjenas(gimnasio, usuario)
                if (revivirDetenidos) {
                    base.checks().revivirDetenidos(gimnasio, usuario)
                    base.series().revivirDetenidas(gimnasio, usuario)
                }
                activa != null && (
                    base.checks().de(gimnasio, usuario).any { it.estado == CheckLocal.PENDIENTE } ||
                        base.series().de(gimnasio, usuario).any { it.estado == SerieLocal.PENDIENTE }
                    )
            }
            if (hayPendientes && SessionStore.cargar(context) != null) SubidaPendientes.programar(context, enseguida)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("DatosLocales", "No se pudo ordenar lo guardado en el celular", e)
        }
    }

    companion object {
        /** Lo ya subido se borra del celular pasado este tiempo; la API lo sigue teniendo. */
        private const val TREINTA_DIAS = 30 * 24 * 3_600_000L

        @Volatile private var instancia: DatosLocales? = null

        fun de(context: Context): DatosLocales = instancia ?: synchronized(this) {
            instancia ?: context.applicationContext.let { DatosLocales(it, BaseLocal.abrir(it)) }.also { instancia = it }
        }

        internal fun usar(datos: DatosLocales?) { instancia = datos }
    }
}
