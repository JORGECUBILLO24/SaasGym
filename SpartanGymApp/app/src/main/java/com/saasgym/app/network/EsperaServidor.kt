package com.saasgym.app.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.SystemClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import retrofit2.Response

/**
 * Cuánto se espera a que la API despierte. En el plan gratis de Render la API se duerme y el
 * primer pedido espera a que arranque (hoy unos 3,5 minutos): el cliente aguanta 5.
 */
object EsperaServidor {
    /** Tiempo máximo de lectura de cualquier petición (la primera puede caer en el arranque en frío). */
    const val LECTURA_SEGUNDOS = 300L

    /** Segundos de espera en el login antes de explicar por qué tarda. */
    const val AVISO_DESPUES_DE_SEGUNDOS = 6L

    const val MENSAJE_ACTIVANDO = "El servidor se está activando, puede tardar hasta 4 minutos"
    const val SIN_INTERNET = "No hay conexión a internet. Revisa tu conexión."
    const val SIN_RESPUESTA = "El servidor no respondió. Inténtalo de nuevo en un momento."

    private const val ESPERA_MAXIMA_MS = 5 * 60_000L
    private const val INTENTO_MS = 10_000L
    private const val PAUSA_MS = 3_000L
    private const val CORTE_MS = 1_500L

    /**
     * Intentos cortos a /api/salud hasta que responda: un pedido largo se cortaba antes de que
     * despertara. Devuelve null si respondió, o por qué se rindió.
     */
    suspend fun esperar(salud: suspend () -> Response<*>, hayInternet: () -> Boolean): String? {
        val limite = SystemClock.elapsedRealtime() + ESPERA_MAXIMA_MS
        while (true) {
            val respondio = try {
                withTimeoutOrNull(INTENTO_MS) { salud() }?.let { it.code() < 500 } ?: false
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
            if (respondio) return null
            // Con mala señal la red desaparece un instante: solo cuenta si sigue sin estar.
            if (!hayInternet()) {
                delay(CORTE_MS)
                if (!hayInternet()) return SIN_INTERNET
            }
            if (SystemClock.elapsedRealtime() >= limite) return SIN_RESPUESTA
            delay(PAUSA_MS)
        }
    }
}

/** Si el teléfono tiene una red con salida a internet. Ante la duda, que sí. */
fun tieneInternet(contexto: Context): Boolean {
    val sistema = contexto.getSystemService(ConnectivityManager::class.java) ?: return true
    val red = sistema.activeNetwork ?: return false
    return sistema.getNetworkCapabilities(red)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
}
