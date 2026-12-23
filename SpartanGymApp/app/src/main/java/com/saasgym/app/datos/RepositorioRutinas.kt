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

/** Lo que todavía no llega a la API: lo que espera red y lo que ella no aceptó. */
data class SinSubir(val porSubir: Int = 0, val detenidos: Int = 0) {
    val total get() = porSubir + detenidos
}

/** Lo que la pantalla del socio muestra desde el celular. */
data class DatosSocio(
    val rutinas: List<RutinaResumenResponse> = emptyList(),
    val checks: SinSubir = SinSubir(),
    val series: SinSubir = SinSubir(),
    /** Por qué la API no aceptó lo detenido: espera a que el socio decida. */
    val motivo: String? = null
) {
    val porSubir get() = checks.porSubir + series.porSubir
    val detenidos get() = checks.detenidos + series.detenidos
}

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
        base.invalidationTracker.createFlow("rutinas_guardadas", "checks_locales", "series_locales")
            .map { leer(cuenta) }
            .distinctUntilChanged()
            .flowOn(Dispatchers.Default)

    private suspend fun leer(cuenta: Cuenta): DatosSocio {
        // Las tablas en la misma lectura: si no, un check recién subido parpadearía.
        lateinit var sesiones: List<SesionLocal>
        val (filas, checks, series) = base.withTransaction {
            sesiones = base.series().sesionesDe(cuenta.gimnasio, cuenta.usuarioId)
            Triple(
                base.rutinas().de(cuenta.gimnasio, cuenta.usuarioId),
                base.checks().de(cuenta.gimnasio, cuenta.usuarioId),
                base.series().de(cuenta.gimnasio, cuenta.usuarioId)
            )
        }
        val semana = lunesDe(hoy())
        val deEstaSemana = checks.filter { it.fecha >= semana }.groupBy { it.rutinaId }
        val rutinas = filas.mapNotNull {
            it.vigente(semana)?.conAvance(deEstaSemana[it.rutinaId].orEmpty(), seriesPorEjercicio(it.rutinaId, sesiones, series, semana))
        }
        return DatosSocio(
            rutinas = rutinas,
            checks = SinSubir(checks.count { it.estado == CheckLocal.PENDIENTE }, checks.count { it.estado == CheckLocal.DETENIDO }),
            series = SinSubir(series.count { it.estado == SerieLocal.PENDIENTE }, series.count { it.estado == SerieLocal.DETENIDA }),
            motivo = series.firstOrNull { it.estado == SerieLocal.DETENIDA }?.motivo
                ?: checks.firstOrNull { it.estado == CheckLocal.DETENIDO }?.motivo
        )
    }

    /** Pide las rutinas y reemplaza las guardadas. Si la API falla, lo guardado queda como estaba. */
    suspend fun actualizar(cuenta: Cuenta): Response<List<RutinaResumenResponse>> {
        // Solo lo que ya había subido antes de pedir viene incluido en la respuesta.
        base.withTransaction { base.confirmarAutomaticos(cuenta) }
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
        base.withTransaction {
            detenidos(cuenta).forEach { base.checks().guardar(it.porSubir(it.completado)) }
            base.series().revivirDetenidas(cuenta.gimnasio, cuenta.usuarioId)
        }
        programarSubida()
    }

    /** El socio decide olvidar lo que la API no aceptó. Lo que solo espera red no se toca. */
    suspend fun descartarDetenidos(cuenta: Cuenta) =
        base.withTransaction {
            detenidos(cuenta).forEach { base.checks().borrar(it) }
            base.series().de(cuenta.gimnasio, cuenta.usuarioId).filter { it.estado == SerieLocal.DETENIDA }.forEach { base.series().borrar(it.id) }
            base.series().borrarSesionesVacias()
        }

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

/** La rutina guardada, sin el avance si es de otra semana. Null si no se puede leer. */
internal fun RutinaGuardada.vigente(semanaActual: String): RutinaResumenResponse? {
    val rutina = runCatching { Gson().fromJson(contenido, RutinaResumenResponse::class.java) }.getOrNull()
    return if (semana == semanaActual) rutina else rutina?.sinAvance()
}

private fun RutinaResumenResponse.sinAvance() = copy(
    progresoSemana = 0.0,
    ejercicios = ejercicios?.map { it.copy(completadoEstaSemana = false) }
)

private fun CheckLocal.porSubir(completado: Boolean) =
    copy(completado = completado, revision = revision + 1, estado = CheckLocal.PENDIENTE, motivo = null)

/** Cuántas series lleva cada ejercicio esta semana. Si lo hizo varios días, el mejor: la API también cuenta por día. */
private fun seriesPorEjercicio(rutinaId: String, sesiones: List<SesionLocal>, series: List<SerieLocal>, semana: String): Map<Long, Int> {
    val dias = sesiones.filter { it.rutinaId == rutinaId && it.dia >= semana }.associate { it.id to it.dia }
    return series.filter { it.sesionId in dias && !it.eliminada }.groupBy { it.ejercicioId }
        .mapValues { (_, deEse) -> deEse.groupingBy { dias[it.sesionId] }.eachCount().values.max() }
}

/**
 * Lo tocado en el celular manda sobre lo que dijo la API hasta que ella lo incluya. Un ejercicio a medias
 * suma la parte que lleva: 3 de 4 series son tres cuartos. El que el socio desmarcó no suma.
 */
private fun RutinaResumenResponse.conAvance(checks: List<CheckLocal>, series: Map<Long, Int>): RutinaResumenResponse {
    if (checks.isEmpty() && series.isEmpty()) return this
    val hechos = checks.groupBy { it.ejercicioId }.mapValues { (_, deEse) -> deEse.any { it.completado } }
    val nuevos = ejercicios.orEmpty().map { it.copy(completadoEstaSemana = hechos[it.ejercicioId] ?: it.completadoEstaSemana) }
    if (nuevos.isEmpty()) return this
    val avance = nuevos.sumOf {
        when {
            it.completadoEstaSemana == true -> 1.0
            hechos[it.ejercicioId] == false -> 0.0
            else -> ((series[it.ejercicioId] ?: 0).toDouble() / (it.series ?: 1).coerceAtLeast(1)).coerceAtMost(1.0)
        }
    }
    return copy(ejercicios = nuevos, progresoSemana = avance / nuevos.size)
}
