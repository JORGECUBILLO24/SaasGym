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
data class DatosSocio(
    val rutinas: List<RutinaResumenResponse> = emptyList(),
    /** Checks guardados en el celular que todavía no llegan a la API. */
    val porSubir: Int = 0,
    /** Checks que la API no aceptó, y por qué: esperan a que el socio decida. */
    val detenidos: Int = 0,
    val motivo: String? = null
)

/** La rutina del socio: se lee siempre del celular y la API la actualiza por detrás. */
class RepositorioRutinas(
    private val base: BaseLocal,
    private val cuentaActiva: () -> Cuenta?,
    private val pedirRutinas: suspend (socioId: String) -> Response<List<RutinaResumenResponse>>,
    private val programarSubida: suspend () -> Unit = {},
    private val hoy: () -> String = ::hoyIso
) {

    private val gson = Gson()

    /** Emite lo guardado de [cuenta] y vuelve a emitir cada vez que cambia. */
    fun observar(cuenta: Cuenta): Flow<DatosSocio> =
        base.invalidationTracker.createFlow("rutinas_guardadas", "checks_locales")
            .map { leer(cuenta) }
            .distinctUntilChanged()
            .flowOn(Dispatchers.Default)

    private suspend fun leer(cuenta: Cuenta): DatosSocio {
        // Las dos tablas en la misma lectura: si no, un check recién subido parpadearía.
        val (filas, checks) = base.withTransaction {
            base.rutinas().de(cuenta.gimnasio, cuenta.usuarioId) to base.checks().de(cuenta.gimnasio, cuenta.usuarioId)
        }
        val semana = lunesDe(hoy())
        val deEstaSemana = checks.filter { it.fecha >= semana }.groupBy { it.rutinaId }
        val rutinas = filas.mapNotNull { fila ->
            val rutina = runCatching { gson.fromJson(fila.contenido, RutinaResumenResponse::class.java) }.getOrNull()
            val vigente = if (fila.semana == semana) rutina else rutina?.sinAvance()
            vigente?.conChecks(deEstaSemana[fila.rutinaId].orEmpty())
        }
        val detenidos = checks.filter { it.estado == CheckLocal.DETENIDO }
        return DatosSocio(
            rutinas = rutinas,
            porSubir = checks.count { it.estado == CheckLocal.PENDIENTE },
            detenidos = detenidos.size,
            motivo = detenidos.firstOrNull()?.motivo
        )
    }

    /** Pide las rutinas y reemplaza las guardadas. Si la API falla, lo guardado queda como estaba. */
    suspend fun actualizar(cuenta: Cuenta): Response<List<RutinaResumenResponse>> {
        // Solo lo que ya había subido antes de pedir viene incluido en la respuesta.
        val incluidos = base.checks().de(cuenta.gimnasio, cuenta.usuarioId).filter { it.estado == CheckLocal.SUBIDO }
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
                    val ahora = base.checks().de(cuenta.gimnasio, cuenta.usuarioId).toSet()
                    incluidos.filter { it in ahora }.forEach { base.checks().borrar(it) }
                }
            }
        }
        return respuesta
    }

    /**
     * Guarda el check en el celular y programa la subida. Al desmarcar se corrigen también los de
     * otros días de la semana que sigan en el celular: el avance es semanal y volvería a aparecer.
     */
    suspend fun marcar(cuenta: Cuenta, rutinaId: String, ejercicioId: Long, completado: Boolean) {
        val fecha = hoy()
        base.withTransaction {
            val previos = base.checks().delEjercicio(cuenta.gimnasio, cuenta.usuarioId, rutinaId, ejercicioId, lunesDe(fecha))
            val deHoy = previos.firstOrNull { it.fecha == fecha }
                ?: CheckLocal(cuenta.gimnasio, cuenta.usuarioId, rutinaId, ejercicioId, fecha, completado, revision = 0)
            val cambian = if (completado) listOf(deHoy) else previos.filter { it.completado && it.fecha != fecha } + deHoy
            cambian.forEach { base.checks().guardar(it.porSubir(completado)) }
        }
        programarSubida()
    }

    /** El socio pide insistir con lo que la API no aceptó. */
    suspend fun reintentarDetenidos(cuenta: Cuenta) {
        base.withTransaction { detenidos(cuenta).forEach { base.checks().guardar(it.porSubir(it.completado)) } }
        programarSubida()
    }

    /** El socio decide olvidar lo que la API no aceptó. Lo que solo espera red no se toca. */
    suspend fun descartarDetenidos(cuenta: Cuenta) =
        base.withTransaction { detenidos(cuenta).forEach { base.checks().borrar(it) } }

    private suspend fun detenidos(cuenta: Cuenta) =
        base.checks().de(cuenta.gimnasio, cuenta.usuarioId).filter { it.estado == CheckLocal.DETENIDO }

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

private fun CheckLocal.porSubir(completado: Boolean) =
    copy(completado = completado, revision = revision + 1, estado = CheckLocal.PENDIENTE, motivo = null)

/** Lo tocado en el celular manda sobre lo que dijo la API hasta que ella lo incluya. */
private fun RutinaResumenResponse.conChecks(checks: List<CheckLocal>): RutinaResumenResponse {
    if (checks.isEmpty()) return this
    val hechos = checks.groupBy { it.ejercicioId }.mapValues { (_, deEse) -> deEse.any { it.completado } }
    val nuevos = ejercicios.orEmpty().map { it.copy(completadoEstaSemana = hechos[it.ejercicioId] ?: it.completadoEstaSemana) }
    if (nuevos.isEmpty()) return this
    return copy(ejercicios = nuevos, progresoSemana = nuevos.count { it.completadoEstaSemana == true }.toDouble() / nuevos.size)
}
