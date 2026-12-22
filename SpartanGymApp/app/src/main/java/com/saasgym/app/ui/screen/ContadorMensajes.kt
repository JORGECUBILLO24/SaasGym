package com.saasgym.app.ui.screen

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.saasgym.app.network.RetrofitClient
import com.saasgym.app.network.SaasGymApi
import kotlinx.coroutines.delay

/**
 * Los mensajes sin leer de la cuenta que está dentro. Solo se consulta con sesión de socio o de
 * entrenador, los únicos que tienen chat, y al salir o cambiar de cuenta empieza de cero.
 */
@Composable
internal fun contadorDeMensajes(usuarioId: String, rol: String, api: SaasGymApi = RetrofitClient.apiService): MutableIntState {
    val total = remember(usuarioId, rol) { mutableIntStateOf(0) }
    val ciclo = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(ciclo, usuarioId, rol) {
        if (usuarioId.isBlank() || !tieneChat(rol)) return@LaunchedEffect
        ciclo.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                try {
                    // La sesión puede vencer sin salir de la pantalla, por ejemplo al entrenar.
                    if (RetrofitClient.haySesion()) {
                        val respuesta = api.contarMensajesNoLeidos()
                        if (respuesta.isSuccessful) total.intValue = respuesta.body()?.total?.toInt() ?: 0
                    }
                } catch (_: Exception) {
                    // Mantiene el último contador mientras la API despierta.
                }
                delay(30_000)
            }
        }
    }
    return total
}

private fun tieneChat(rol: String) = rol.contains("SOCIO", ignoreCase = true) || rol.contains("ENTRENADOR", ignoreCase = true)
