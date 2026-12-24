package com.saasgym.app.datos

import androidx.room.withTransaction
import com.google.gson.Gson
import com.saasgym.app.entrenamiento.completadosConChecks
import com.saasgym.app.entrenamiento.dia
import com.saasgym.app.entrenamiento.diaSemanaDe
import com.saasgym.app.entrenamiento.repartir
import com.saasgym.app.network.RutinaResumenResponse
import com.saasgym.app.ui.screen.hoyIso
import com.saasgym.app.ui.screen.lunesDe
import com.saasgym.app.ui.screen.sumarDias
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
     *
     * [dia] es el del renglón que se tocó. Solo importa si el ejercicio va en dos días: entonces el
     * check lleva la fecha de ese día de la semana, para que la API lo ponga en ese renglón.
     */
    suspend fun marcar(cuenta: Cuenta, rutinaId: String, ejercicioId: Long, completado: Boolean, dia: Int? = null) {
        val hoy = hoy()
        base.withTransaction {
            val semana = lunesDe(hoy)
            val renglones = base.rutinas().de(cuenta.gimnasio, cuenta.usuarioId).firstOrNull { it.rutinaId == rutinaId }
                ?.vigente(semana)?.ejercicios.orEmpty().filter { it.ejercicioId == ejercicioId }
            val repetido = renglones.size > 1
            val fecha = if (repetido && dia != null) sumarDias(semana, dia - 1) else hoy
            val previos = base.checks().delEjercicio(cuenta.gimnasio, cuenta.usuarioId, rutinaId, ejercicioId, semana)
            fun check(deFecha: String) = previos.firstOrNull { it.fecha == deFecha }
                ?: CheckLocal(cuenta.gimnasio, cuenta.usuarioId, rutinaId, ejercicioId, deFecha, completado, revision = 0)

            val fechas = when {
                completado -> listOf(fecha)
                !repetido -> previos.filter { it.completado }.map { it.fecha } + fecha
                else -> {
                    val marcadas = previos.filter { it.completado }.map { it.fecha }
                    val suyas = repartir(renglones, { it.dia }, marcadas).filterValues { it.dia == dia }.keys
                    // Pudo hacerse hoy sin tocarle a ninguno: solo se quita si no hay otro renglón que cubra.
                    val estado = completadosConChecks(renglones, previos.associate { it.fecha to it.completado })
                    val otroHecho = renglones.indices.any { renglones[it].dia != dia && estado[it] }
                    val deHoy = hoy.takeIf { !otroHecho && renglones.none { it.dia == diaSemanaDe(hoy) } }
                    suyas + fecha + listOfNotNull(deHoy)
                }
            }
            fechas.distinct().forEach { base.checks().guardar(check(it).porSubir(completado)) }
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

/** Cuántas series lleva cada ejercicio en cada día de esta semana: la API también cuenta por día. */
private fun seriesPorEjercicio(
    rutinaId: String, sesiones: List<SesionLocal>, series: List<SerieLocal>, semana: String
): Map<Long, Map<String, Int>> {
    val dias = sesiones.filter { it.rutinaId == rutinaId && it.dia >= semana }.associate { it.id to it.dia }
    return series.filter { it.sesionId in dias && !it.eliminada }.groupBy { it.ejercicioId }
        .mapValues { (_, deEse) -> deEse.groupingBy { dias.getValue(it.sesionId) }.eachCount() }
}

/**
 * Lo tocado en el celular manda sobre lo que dijo la API hasta que ella lo incluya. Un ejercicio a medias
 * suma la parte que lleva: 3 de 4 series son tres cuartos. El que el socio desmarcó no suma. El que va
 * en dos días cuenta dos veces, cada día por su lado.
 */
private fun RutinaResumenResponse.conAvance(checks: List<CheckLocal>, series: Map<Long, Map<String, Int>>): RutinaResumenResponse {
    val renglones = ejercicios.orEmpty()
    if (renglones.isEmpty() || (checks.isEmpty() && series.isEmpty())) return this
    val marcas = checks.groupBy { it.ejercicioId }.mapValues { (_, deEse) -> deEse.associate { it.fecha to it.completado } }
    val hechos = renglones.map { it.completadoEstaSemana == true }.toMutableList()
    var avance = 0.0
    renglones.indices.groupBy { renglones[it].ejercicioId }.forEach { (ejercicio, indices) ->
        val suyos = indices.map { renglones[it] }
        val susMarcas = marcas[ejercicio].orEmpty()
        val estado = completadosConChecks(suyos, susMarcas)
        val porDia = series[ejercicio].orEmpty()
        val reparto = repartir(suyos.indices.toList(), { suyos[it].dia }, porDia.keys)
        indices.forEachIndexed { i, indice ->
            hechos[indice] = estado[i]
            val renglon = suyos[i]
            val desmarcado = if (suyos.size == 1) susMarcas.isNotEmpty()
            else susMarcas.any { (fecha, marcado) -> !marcado && diaSemanaDe(fecha) == renglon.dia }
            val llevadas = if (suyos.size == 1) porDia.values.maxOrNull() ?: 0
            else reparto.entries.firstOrNull { it.value == i }?.let { porDia[it.key] } ?: 0
            avance += when {
                estado[i] -> 1.0
                desmarcado -> 0.0
                else -> (llevadas.toDouble() / (renglon.series ?: 1).coerceAtLeast(1)).coerceAtMost(1.0)
            }
        }
    }
    return copy(
        ejercicios = renglones.mapIndexed { i, renglon -> renglon.copy(completadoEstaSemana = hechos[i]) },
        progresoSemana = avance / renglones.size
    )
}
