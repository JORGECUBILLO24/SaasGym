package com.saasgym.app.util

import android.content.Context
import com.google.gson.Gson
import retrofit2.Response
import java.util.UUID

private const val PREFERENCIAS = "envios_sin_respuesta"

/** Pasado esto, el mismo contenido es una compra nueva y no el reintento de la anterior. */
private const val VIGENCIA_MS = 3_600_000L

/**
 * Manda un envío que la API no debe guardar dos veces, con su Idempotency-Key. Mientras no haya
 * una respuesta correcta, el mismo contenido lleva la misma clave, aunque se cierre la app.
 */
internal suspend fun <T> enviarSinRepetir(
    context: Context,
    envio: Any,
    ahora: Long = System.currentTimeMillis(),
    llamada: suspend (clave: String) -> Response<T>
): Response<T> {
    val guardados = context.getSharedPreferences(PREFERENCIAS, Context.MODE_PRIVATE)
    val contenido = envio.javaClass.simpleName + Gson().toJson(envio)
    val anterior = guardados.getString(contenido, null)?.split("|")
        ?.takeIf { ahora - it[1].toLong() < VIGENCIA_MS }
    val clave = anterior?.get(0) ?: UUID.randomUUID().toString()
    guardados.edit().putString(contenido, "$clave|$ahora").commit()
    val respuesta = llamada(clave)
    if (respuesta.isSuccessful) guardados.edit().remove(contenido).apply()
    return respuesta
}
