package com.saasgym.app.datos

import androidx.room.withTransaction
import com.saasgym.app.network.SesionGuardada
import com.saasgym.app.network.codigoDeError
import com.saasgym.app.network.detalleDeError
import com.saasgym.app.ui.screen.hoyIso
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.Response

enum class ResultadoSubida {
    /** No queda nada que valga la pena intentar ahora. */
    LISTO,

    /** Falló algo pasajero: hay que volver a intentarlo más tarde. */
    REINTENTAR
}

/** Qué hacer con un check según lo que respondió la API. Ninguna opción lo borra sin haber subido. */
internal enum class Decision {
    SUBIDO,

    /** Se conserva y no se insiste: el dato no vale para la API y el socio decide. */
    DETENER,

    /** Se conserva, se sigue con los demás y se reintenta más tarde. */
    MAS_TARDE,

    /** Igual que [MAS_TARDE], pero los demás fallarían también: se corta. */
    CORTAR,

    /** Se conserva todo hasta el próximo inicio de sesión. */
    ESPERAR_SESION
}

internal fun decidir(http: Int, codigo: String?): Decision = when (http) {
    in 200..299 -> Decision.SUBIDO
    401 -> Decision.ESPERAR_SESION
    403 -> if (codigo == "CAMBIO_PASSWORD_REQUERIDO" || codigo == "SESION_DE_OTRO_SOCIO") Decision.ESPERAR_SESION else Decision.DETENER
    429 -> Decision.CORTAR
    404, 408, 409 -> Decision.MAS_TARDE
    in 400..499 -> Decision.DETENER
    else -> Decision.MAS_TARDE
}

/**
 * Sube los checks pendientes de la cuenta con la sesión abierta. Repetir un envío no duplica: la API
 * guarda uno por rutina, ejercicio y día.
 *
 * Cada envío lleva el token con el que empezó la subida, no «el vigente»: si alguien más entra a
 * mitad de camino, un check nunca sale con la sesión de otra persona.
 */
class SubidorChecks(
    private val base: BaseLocal,
    private val sesionActual: () -> SesionGuardada?,
    private val cuentaActiva: () -> Cuenta?,
    private val hoy: () -> String = ::hoyIso,
    private val enviar: suspend (token: String, check: CheckLocal) -> Response<*>
) {
    private val turno = Mutex()

    suspend fun subir(): ResultadoSubida = turno.withLock {
        val token = sesionActual()?.token ?: return ResultadoSubida.LISTO
        val cuenta = cuentaActiva() ?: return ResultadoSubida.LISTO
        val intentados = mutableSetOf<CheckLocal>()
        var resultado = ResultadoSubida.LISTO

        while (sesionActual()?.token == token) {
            // Se vuelve a leer en cada vuelta: puede haber checks nuevos o corregidos. Desmarcar un
            // ejercicio con series sin subir espera a que suban: al recibirlas, la API lo volvería a
            // marcar. Espera solo hasta que cambie el día, para no quedar retenido si no suben nunca.
            val esperan = base.conSeriesPendientes(cuenta)
            val check = base.checks().de(cuenta.gimnasio, cuenta.usuarioId).firstOrNull {
                it.estado == CheckLocal.PENDIENTE && it !in intentados &&
                    (it.completado || it.fecha < hoy() || (it.rutinaId to it.ejercicioId) !in esperan)
            } ?: break
            intentados += check

            val respuesta = try {
                enviar(token, check)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return ResultadoSubida.REINTENTAR // sin red o respuesta ilegible: los demás esperan igual
            }
            val cuerpo = if (respuesta.isSuccessful) null else runCatching { respuesta.errorBody()?.string() }.getOrNull()
            when (decidir(respuesta.code(), codigoDeError(cuerpo))) {
                Decision.SUBIDO -> cerrar(cuenta, check, CheckLocal.SUBIDO)
                Decision.DETENER -> cerrar(
                    cuenta, check, CheckLocal.DETENIDO,
                    detalleDeError(cuerpo) ?: "El servidor no lo aceptó (código ${respuesta.code()})."
                )
                Decision.MAS_TARDE -> resultado = ResultadoSubida.REINTENTAR
                Decision.CORTAR -> return ResultadoSubida.REINTENTAR
                Decision.ESPERAR_SESION -> return ResultadoSubida.LISTO
            }
        }
        resultado
    }

    /** Solo si el check no cambió mientras se enviaba; si cambió, sigue pendiente con su valor nuevo. */
    private suspend fun cerrar(cuenta: Cuenta, enviado: CheckLocal, estado: String, motivo: String? = null) = base.withTransaction {
        if (enviado !in base.checks().de(cuenta.gimnasio, cuenta.usuarioId)) return@withTransaction
        // Ya cerró sesión: lo subido es un dato del socio que no debe quedar en el celular.
        if (estado == CheckLocal.SUBIDO && cuentaActiva() != cuenta) base.checks().borrar(enviado)
        else base.checks().guardar(enviado.copy(estado = estado, motivo = motivo))
    }
}
