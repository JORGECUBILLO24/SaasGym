package com.saasgym.app.datos

import androidx.room.withTransaction
import com.google.gson.Gson
import com.saasgym.app.network.RutinaResumenResponse
import com.saasgym.app.ui.screen.hoyIso
import com.saasgym.app.ui.screen.lunesDe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import retrofit2.Response

/** Lo que la pantalla del socio muestra desde el celular. */
data class DatosSocio(val rutinas: List<RutinaResumenResponse> = emptyList())

/** La rutina del socio: se lee siempre del celular y la API la actualiza por detrás. */
class RepositorioRutinas(
    private val base: BaseLocal,
    private val cuentaActiva: () -> Cuenta?,
    private val pedirRutinas: suspend (socioId: String) -> Response<List<RutinaResumenResponse>>,
    private val hoy: () -> String = ::hoyIso
) {
    private val gson = Gson()

    /** Emite lo guardado de [cuenta] y vuelve a emitir cada vez que cambia. */
    fun observar(cuenta: Cuenta): Flow<DatosSocio> =
        base.invalidationTracker.createFlow("rutinas_guardadas")
            .map { leer(cuenta) }
            .distinctUntilChanged()
            .flowOn(Dispatchers.Default)

    private suspend fun leer(cuenta: Cuenta): DatosSocio {
        val semana = lunesDe(hoy())
        val rutinas = base.rutinas().de(cuenta.gimnasio, cuenta.usuarioId).mapNotNull { fila ->
            val rutina = runCatching { gson.fromJson(fila.contenido, RutinaResumenResponse::class.java) }.getOrNull()
            if (fila.semana == semana) rutina else rutina?.sinAvance()
        }
        return DatosSocio(rutinas)
    }

    /** Pide las rutinas y reemplaza las guardadas. Si la API falla, lo guardado queda como estaba. */
    suspend fun actualizar(cuenta: Cuenta): Response<List<RutinaResumenResponse>> {
        val respuesta = pedirRutinas(cuenta.usuarioId)
        val rutinas = respuesta.body()
        if (respuesta.isSuccessful && rutinas != null) withContext(Dispatchers.Default) {
            val semana = lunesDe(hoy())
            val filas = rutinas.mapIndexedNotNull { i, rutina ->
                RutinaGuardada(cuenta.gimnasio, cuenta.usuarioId, rutina.id ?: return@mapIndexedNotNull null, i, semana, aJson(rutina))
            }
            base.withTransaction {
                // Dentro de la transacción: si cerró sesión mientras la API respondía, no se guarda nada.
                if (cuentaActiva() == cuenta) {
                    base.rutinas().borrar(cuenta.gimnasio, cuenta.usuarioId)
                    base.rutinas().guardar(filas)
                }
            }
        }
        return respuesta
    }

    /** La portada puede venir dentro del JSON; Android no lee filas de más de 2 MB. */
    private fun aJson(rutina: RutinaResumenResponse): String {
        val json = gson.toJson(rutina)
        return if (json.length > MAXIMO_FILA) gson.toJson(rutina.copy(imagenUrl = null)) else json
    }

    private companion object {
        const val MAXIMO_FILA = 1_000_000
    }
}

private fun RutinaResumenResponse.sinAvance() = copy(
    progresoSemana = 0.0,
    ejercicios = ejercicios?.map { it.copy(completadoEstaSemana = false) }
)
