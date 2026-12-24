package com.saasgym.app.datos

import androidx.room.withTransaction
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.saasgym.app.entrenamiento.DiaDelPlan
import com.saasgym.app.entrenamiento.Marca
import com.saasgym.app.entrenamiento.Unidad
import com.saasgym.app.entrenamiento.delDia
import com.saasgym.app.entrenamiento.dia
import com.saasgym.app.entrenamiento.completadosConChecks
import com.saasgym.app.entrenamiento.diaSemanaDe
import com.saasgym.app.entrenamiento.proximoDia
import com.saasgym.app.network.EjercicioRutinaResponse
import com.saasgym.app.network.ResumenEntrenamientosResponse
import com.saasgym.app.network.RutinaResumenResponse
import com.saasgym.app.network.SerieDeLaApi
import com.saasgym.app.network.SesionDeEjercicio
import com.saasgym.app.network.SesionGuardada
import com.saasgym.app.ui.screen.diaDelGimnasio
import com.saasgym.app.ui.screen.lunesDe
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import retrofit2.Response
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.UUID
import kotlin.math.abs

/** Lo que la pantalla de entrenamiento muestra, todo leído del celular. */
data class DatosEntrenamiento(
    /** La rutina con la que empezó la sesión o, si no hay ninguna abierta, la vigente: solo lo que toca ese día. */
    val plan: RutinaResumenResponse? = null,
    /** De qué día es [plan]: el de la sesión abierta o el de hoy. 1 es lunes. */
    val dia: Int = 1,
    /** El próximo día con ejercicios. */
    val sigue: DiaDelPlan<EjercicioRutinaResponse>? = null,
    /** La sesión abierta de esta rutina, o null si la próxima serie empieza otra. */
    val sesionId: String? = null,
    /** Las series de esa sesión, en orden y sin las borradas. */
    val series: List<SerieLocal> = emptyList(),
    /** Las que se borraron desde otro celular: se avisa en vez de que desaparezcan sin más. */
    val borradasEnOtro: List<SerieLocal> = emptyList(),
    val vezPasada: Map<Long, List<Marca>> = emptyMap(),
    /** Los ejercicios completados esta semana. */
    val hechos: Set<Long> = emptySet(),
    val unidad: Unidad? = null,
    val porSubir: Int = 0,
    val detenidas: Int = 0
)

/** Las series del socio. Todo se escribe primero en el celular y se sube después. */
class RegistroSeries(
    private val base: BaseLocal,
    private val cuentaActiva: () -> Cuenta?,
    private val sesionActual: () -> SesionGuardada?,
    private val pedirResumen: suspend (token: String) -> Response<ResumenEntrenamientosResponse>,
    private val pedirAnterior: suspend (token: String, ejercicioId: Long, antesDe: String) -> Response<List<SesionDeEjercicio>>,
    private val programarSubida: suspend () -> Unit = {},
    private val reloj: () -> Long = System::currentTimeMillis
) {
    private val gson = Gson()

    /** Emite lo guardado y vuelve a emitir cada vez que cambia. */
    fun observar(cuenta: Cuenta, rutinaId: String): Flow<DatosEntrenamiento> =
        base.invalidationTracker.createFlow(
            "rutinas_guardadas", "checks_locales", "sesiones_locales", "series_locales", "ultimas_sesiones", "unidades"
        ).map { leer(cuenta, rutinaId) }.distinctUntilChanged().flowOn(Dispatchers.Default)

    private suspend fun leer(cuenta: Cuenta, rutinaId: String): DatosEntrenamiento = base.withTransaction {
        val ahora = reloj()
        val todas = base.series().de(cuenta.gimnasio, cuenta.usuarioId)
        val sesiones = base.series().sesionesDe(cuenta.gimnasio, cuenta.usuarioId)
        val checks = base.checks().de(cuenta.gimnasio, cuenta.usuarioId)
        val abierta = sesiones.firstOrNull { it.rutinaId == rutinaId && it.abierta(todas, ahora) }
        val vigente = vigente(cuenta, rutinaId)
        val completo = abierta?.plan?.let(::leerPlan) ?: vigente
        val dia = diaSemanaDe(abierta?.dia ?: diaDe(ahora))
        // Una sesión que empezó con la semana entera (o antes de que cambiaran la rutina) no pierde de vista lo que ya anotó.
        val anotados = todas.filter { it.sesionId == abierta?.id && !it.eliminada }.map { it.ejercicioId }.toSet()
        val plan = completo?.delDia(dia, anotados)

        val semana = lunesDe(diaDe(ahora))
        val marcados = checks.filter { it.rutinaId == rutinaId && it.fecha >= semana }
            .groupBy { it.ejercicioId }.mapValues { (_, deEse) -> deEse.associate { it.fecha to it.completado } }
        val ejercicios = plan?.ejercicios.orEmpty().mapNotNull { it.ejercicioId }

        val anteriores = sesionesAnteriores(sesiones, todas, base.resumen().de(cuenta.gimnasio, cuenta.usuarioId), abierta?.id)
        val deHoy = todas.filter { it.sesionId == abierta?.id }.sortedBy { it.numero }
        DatosEntrenamiento(
            plan = plan,
            dia = dia,
            sigue = proximoDia(vigente?.ejercicios.orEmpty(), dia) { it.dia },
            sesionId = abierta?.id,
            series = deHoy.filterNot { it.eliminada },
            borradasEnOtro = deHoy.filter { it.eliminada && it.motivo != null },
            vezPasada = ejercicios.associateWith { id -> anteriores.firstNotNullOfOrNull { it[id] }.orEmpty() }.filterValues { it.isNotEmpty() },
            hechos = hechos(plan, vigente, marcados),
            unidad = base.resumen().unidad(cuenta.gimnasio, cuenta.usuarioId)?.let { u -> Unidad.entries.firstOrNull { it.name == u } },
            porSubir = todas.count { it.estado == SerieLocal.PENDIENTE } + checks.count { it.estado == CheckLocal.PENDIENTE },
            detenidas = todas.count { it.estado == SerieLocal.DETENIDA } + checks.count { it.estado == CheckLocal.DETENIDO }
        )
    }

    /** Los ejercicios del plan de hoy ya completados. En uno que va en dos días, solo cuenta el renglón de hoy. */
    private fun hechos(
        plan: RutinaResumenResponse?, vigente: RutinaResumenResponse?, marcados: Map<Long, Map<String, Boolean>>
    ): Set<Long> = plan?.ejercicios.orEmpty().mapNotNull { renglon ->
        val id = renglon.ejercicioId ?: return@mapNotNull null
        val suyos = vigente?.ejercicios.orEmpty().filter { it.ejercicioId == id }
            .ifEmpty { listOf(renglon.copy(completadoEstaSemana = false)) }
        val estado = completadosConChecks(suyos, marcados[id].orEmpty())
        id.takeIf { estado[suyos.indexOfFirst { it.dia == renglon.dia }.coerceAtLeast(0)] }
    }.toSet()

    /** La rutina guardada hoy, con el avance de esta semana. */
    private suspend fun vigente(cuenta: Cuenta, rutinaId: String): RutinaResumenResponse? =
        base.rutinas().de(cuenta.gimnasio, cuenta.usuarioId).firstOrNull { it.rutinaId == rutinaId }?.vigente(lunesDe(diaDe(reloj())))

    /**
     * Las sesiones anteriores, de la más reciente a la más vieja, con lo que se hizo en cada ejercicio.
     * Une las del celular y las que mandó la API; si una está en los dos lados, manda el celular.
     */
    private fun sesionesAnteriores(
        sesiones: List<SesionLocal>, series: List<SerieLocal>, deLaApi: List<UltimaSesion>, abierta: String?
    ): List<Map<Long, List<Marca>>> {
        class Hecha(val dia: String, val desde: Long, val series: MutableMap<String, SerieLocal?> = linkedMapOf())

        val hechas = mutableMapOf<String, Hecha>()
        for (ultima in deLaApi) {
            val hecha = hechas.getOrPut(ultima.sesionId) { Hecha(ultima.fecha, 0) }
            leerSeries(ultima).forEach { hecha.series[it.id] = it }
        }
        for (sesion in sesiones) {
            val propias = series.filter { it.sesionId == sesion.id }
            val nueva = Hecha(sesion.dia, sesion.iniciadaEn, hechas[sesion.id]?.series ?: linkedMapOf())
            propias.forEach { nueva.series[it.id] = it }
            hechas[sesion.id] = nueva
        }
        return hechas.filterKeys { it != abierta }.values
            .sortedWith(compareByDescending<Hecha> { it.dia }.thenByDescending { it.desde })
            .map { hecha ->
                hecha.series.values.filterNotNull().filterNot { it.eliminada }.sortedBy { it.numero }
                    .groupBy({ it.ejercicioId }, { it.marca })
            }
    }

    /**
     * Guarda una serie nueva y programa la subida. Con un [id] que ya existe no hace nada: el socio
     * tocó dos veces. False si esa cuenta ya no es la que está usando la app.
     */
    suspend fun guardar(cuenta: Cuenta, id: String, plan: RutinaResumenResponse, ejercicioId: Long, marca: Marca): Boolean =
        escribir(cuenta) {
            if (base.series().una(cuenta.gimnasio, cuenta.usuarioId, id) != null) return@escribir true
            val rutinaId = plan.id ?: return@escribir false
            val ahora = reloj()
            val todas = base.series().de(cuenta.gimnasio, cuenta.usuarioId)
            val sesiones = base.series().sesionesDe(cuenta.gimnasio, cuenta.usuarioId)
            val sesion = sesiones.firstOrNull { it.rutinaId == rutinaId && it.abierta(todas, ahora) }
                ?: SesionLocal(
                    id = UUID.randomUUID().toString(), gimnasio = cuenta.gimnasio, usuarioId = cuenta.usuarioId, rutinaId = rutinaId,
                    iniciadaEn = ahora, plan = gson.toJson(plan.copy(imagenUrl = null))
                ).also { nueva ->
                    // Las que ya no se pueden seguir no necesitan su copia de la rutina.
                    sesiones.filter { it.plan != null && !it.abierta(todas, ahora) }.forEach { base.series().guardar(it.copy(plan = null)) }
                    base.series().guardar(nueva)
                }
            val ultimo = todas.filter { it.sesionId == sesion.id && it.ejercicioId == ejercicioId && !it.eliminada }.maxOfOrNull { it.numero } ?: 0
            base.series().guardar(
                SerieLocal(
                    id = id, gimnasio = cuenta.gimnasio, usuarioId = cuenta.usuarioId, sesionId = sesion.id, ejercicioId = ejercicioId,
                    numero = (ultimo + 1).coerceAtMost(MAXIMO_SERIES), pesoCentesimas = marca.pesoCentesimas,
                    repeticiones = marca.repeticiones, realizadaEn = ahora
                )
            )
            pintarSiSeCompleto(cuenta, sesion, ejercicioId, plan, esNueva = true)
            true
        }

    /** Cambia una serie ya guardada. False si no existe o es de otra cuenta. */
    suspend fun corregir(cuenta: Cuenta, id: String, marca: Marca): Boolean = escribir(cuenta) {
        val serie = base.series().una(cuenta.gimnasio, cuenta.usuarioId, id)?.takeUnless { it.eliminada } ?: return@escribir false
        if (serie.marca != marca || serie.estado == SerieLocal.DETENIDA) {
            base.series().guardar(serie.porSubir().copy(pesoCentesimas = marca.pesoCentesimas, repeticiones = marca.repeticiones))
        }
        true
    }

    suspend fun borrar(cuenta: Cuenta, id: String): Boolean = escribir(cuenta) {
        val serie = base.series().una(cuenta.gimnasio, cuenta.usuarioId, id)?.takeUnless { it.eliminada } ?: return@escribir false
        base.series().guardar(serie.porSubir().copy(eliminada = true))
        val sesion = sesionDe(cuenta, serie) ?: return@escribir true
        // Lo que ya marcó la API no se desmarca solo. Lo que solo se había pintado, sí: sin esta serie
        // la API no lo va a marcar.
        val pedidas = seriesPedidas(plan(cuenta, sesion), serie.ejercicioId, sesion.dia)
        val check = checkDelDia(cuenta, sesion, serie.ejercicioId)
        if (check?.estado == CheckLocal.AUTOMATICO && (pedidas == null || hechasEseDia(cuenta, sesion, serie.ejercicioId) < pedidas)) {
            base.checks().borrar(check)
        }
        true
    }

    /** «Deshacer» después de borrar. */
    suspend fun restaurar(cuenta: Cuenta, id: String): Boolean = escribir(cuenta) {
        val serie = base.series().una(cuenta.gimnasio, cuenta.usuarioId, id)?.takeIf { it.eliminada } ?: return@escribir false
        base.series().guardar(serie.porSubir().copy(eliminada = false))
        sesionDe(cuenta, serie)?.let { pintarSiSeCompleto(cuenta, it, serie.ejercicioId, plan(cuenta, it), esNueva = false) }
        true
    }

    /** La próxima serie de esta rutina empieza otra sesión. */
    suspend fun terminar(cuenta: Cuenta, rutinaId: String) = base.withTransaction {
        base.series().sesionesDe(cuenta.gimnasio, cuenta.usuarioId).filter { it.rutinaId == rutinaId && !it.terminada }
            .forEach { base.series().guardar(it.copy(terminada = true, plan = null)) }
    }

    /** La unidad en que esta cuenta ve y escribe el peso, en toda la app. */
    fun observarUnidad(cuenta: Cuenta): Flow<Unidad> = base.resumen().observarUnidad(cuenta.gimnasio, cuenta.usuarioId)
        .map { guardada -> Unidad.entries.firstOrNull { it.name == guardada } ?: Unidad.KG }

    suspend fun elegirUnidad(cuenta: Cuenta, unidad: Unidad) = base.withTransaction {
        if (cuentaActiva() == cuenta) base.resumen().guardar(UnidadElegida(cuenta.gimnasio, cuenta.usuarioId, unidad.name))
    }

    /** Pide la última vez de cada ejercicio. Si falla, lo guardado queda como estaba. */
    suspend fun actualizarResumen(cuenta: Cuenta) {
        val sesion = sesionActual()?.takeIf { it.userId == cuenta.usuarioId } ?: return
        val respuesta = pedirResumen(sesion.token)
        val ejercicios = respuesta.body()?.ejercicios
        if (!respuesta.isSuccessful || ejercicios == null) return
        withContext(Dispatchers.Default) {
            val nuevas = ejercicios.mapNotNull { aGuardar(cuenta, it.ejercicioId, it.ultimaSesion) }
            val anteriores = pedirAnteriores(cuenta, sesion.token, nuevas)
            base.withTransaction {
                // Dentro de la transacción: si cerró sesión mientras la API respondía, no se guarda nada.
                if (cuentaActiva() == cuenta) {
                    val previas = base.resumen().de(cuenta.gimnasio, cuenta.usuarioId).groupBy { it.ejercicioId }
                    base.resumen().borrar(cuenta.gimnasio, cuenta.usuarioId)
                    base.resumen().guardar(nuevas)
                    // Se conserva también la anterior: puede que la última ya sea la de hoy.
                    base.resumen().guardar(nuevas.mapNotNull { nueva ->
                        (previas[nueva.ejercicioId].orEmpty() + anteriores.filter { it.ejercicioId == nueva.ejercicioId })
                            .filter { it.sesionId != nueva.sesionId && it.fecha <= nueva.fecha }.maxByOrNull { it.fecha }
                    })
                }
            }
        }
    }

    private fun aGuardar(cuenta: Cuenta, ejercicioId: Long?, sesion: SesionDeEjercicio?): UltimaSesion? {
        val id = sesion?.id ?: return null
        return UltimaSesion(
            cuenta.gimnasio, cuenta.usuarioId, ejercicioId ?: return null, id, sesion.fecha ?: return null, gson.toJson(sesion.series.orEmpty())
        )
    }

    /**
     * Si «la última vez» ya es la sesión abierta en este celular y no hay otra guardada, el resumen llegó
     * después de subir la primera serie de hoy: se pide la anterior, para que no salga vacía todo el día.
     */
    private suspend fun pedirAnteriores(cuenta: Cuenta, token: String, nuevas: List<UltimaSesion>): List<UltimaSesion> {
        val (abiertas, guardadas) = base.withTransaction {
            val series = base.series().de(cuenta.gimnasio, cuenta.usuarioId)
            base.series().sesionesDe(cuenta.gimnasio, cuenta.usuarioId).filter { it.abierta(series, reloj()) }.map { it.id }.toSet() to
                base.resumen().de(cuenta.gimnasio, cuenta.usuarioId)
        }
        return nuevas
            .filter { nueva -> nueva.sesionId in abiertas && guardadas.none { it.ejercicioId == nueva.ejercicioId && it.sesionId != nueva.sesionId } }
            .mapNotNull { nueva ->
                try {
                    aGuardar(cuenta, nueva.ejercicioId, pedirAnterior(token, nueva.ejercicioId, nueva.fecha).body()?.firstOrNull())
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null // se vuelve a pedir la próxima vez que se abra
                }
            }
    }

    // ─── Completado automático ───

    /**
     * Pinta el ejercicio como completado cuando esta serie llega justo a las que pide la rutina. No se
     * sube como un check: lo marca la API al recibir las series, con la misma cuenta por día.
     */
    private suspend fun pintarSiSeCompleto(
        cuenta: Cuenta, sesion: SesionLocal, ejercicioId: Long, plan: RutinaResumenResponse?, esNueva: Boolean
    ) {
        val pedidas = seriesPedidas(plan, ejercicioId, sesion.dia) ?: return
        if (hechasEseDia(cuenta, sesion, ejercicioId) != pedidas) return
        val check = checkDelDia(cuenta, sesion, ejercicioId)
        // Una serie restaurada no cuenta como nueva para la API: no vuelve a marcar lo que se desmarcó.
        if (check != null && (check.completado || !esNueva)) return
        base.checks().guardar(
            CheckLocal(
                cuenta.gimnasio, cuenta.usuarioId, sesion.rutinaId, ejercicioId, sesion.dia,
                completado = true, revision = (check?.revision ?: 0) + 1, estado = CheckLocal.AUTOMATICO
            )
        )
    }

    /** Null si el ejercicio no está en la rutina. Si la rutina no dice cuántas, basta una. */
    private fun seriesPedidas(plan: RutinaResumenResponse?, ejercicioId: Long, fecha: String): Int? {
        val suyos = plan?.ejercicios.orEmpty().filter { it.ejercicioId == ejercicioId }
        val renglon = suyos.firstOrNull { it.dia == diaSemanaDe(fecha) } ?: suyos.minByOrNull { it.dia ?: 8 }
        return renglon?.let { it.series ?: 1 }
    }

    private suspend fun hechasEseDia(cuenta: Cuenta, sesion: SesionLocal, ejercicioId: Long): Int {
        val delDia = base.series().sesionesDe(cuenta.gimnasio, cuenta.usuarioId)
            .filter { it.rutinaId == sesion.rutinaId && it.dia == sesion.dia }.map { it.id }.toSet()
        return base.series().de(cuenta.gimnasio, cuenta.usuarioId).count { it.sesionId in delDia && it.ejercicioId == ejercicioId && !it.eliminada }
    }

    private suspend fun checkDelDia(cuenta: Cuenta, sesion: SesionLocal, ejercicioId: Long): CheckLocal? =
        base.checks().delEjercicio(cuenta.gimnasio, cuenta.usuarioId, sesion.rutinaId, ejercicioId, sesion.dia).firstOrNull { it.fecha == sesion.dia }

    private suspend fun sesionDe(cuenta: Cuenta, serie: SerieLocal) =
        base.series().sesionesDe(cuenta.gimnasio, cuenta.usuarioId).firstOrNull { it.id == serie.sesionId }

    private suspend fun plan(cuenta: Cuenta, sesion: SesionLocal) = sesion.plan?.let(::leerPlan) ?: vigente(cuenta, sesion.rutinaId)

    // ─── Apoyo ───

    /** Escribe solo si [cuenta] sigue siendo la que usa la app, y después programa la subida. */
    private suspend fun escribir(cuenta: Cuenta, cambio: suspend () -> Boolean): Boolean {
        val guardado = base.withTransaction { cuentaActiva() == cuenta && cambio() }
        if (guardado) {
            try {
                programarSubida()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // La serie ya está en el celular; la subida se vuelve a programar al volver a la app.
            }
        }
        return guardado
    }

    private fun leerPlan(json: String): RutinaResumenResponse? = runCatching { gson.fromJson(json, RutinaResumenResponse::class.java) }.getOrNull()

    private fun leerSeries(ultima: UltimaSesion): List<SerieLocal> {
        val tipo = object : TypeToken<List<SerieDeLaApi>>() {}.type
        val series: List<SerieDeLaApi> = runCatching { gson.fromJson<List<SerieDeLaApi>>(ultima.series, tipo) }.getOrNull().orEmpty()
        return series.mapNotNull {
            SerieLocal(
                it.id ?: return@mapNotNull null, ultima.gimnasio, ultima.usuarioId, ultima.sesionId, ultima.ejercicioId, it.numero ?: 1,
                it.pesoKg?.enCentesimas() ?: return@mapNotNull null, it.repeticiones ?: return@mapNotNull null, 0
            )
        }
    }

    companion object {
        /** El tope de la API por ejercicio y sesión. */
        const val MAXIMO_SERIES = 50
        private const val MISMA_SESION = 4 * 3_600_000L

        /** Se sigue en ella si no se terminó y pasaron menos de 4 horas desde su última serie. */
        private fun SesionLocal.abierta(series: List<SerieLocal>, ahora: Long): Boolean {
            if (terminada) return false
            val ultima = series.filter { it.sesionId == id }.maxOfOrNull { it.realizadaEn } ?: return false
            return abs(ahora - ultima) < MISMA_SESION // en valor absoluto: el reloj pudo retroceder
        }
    }
}

/** Un mismo ejercicio puede tocar varios días, con otras series: cuenta el de ese día. */
private fun RutinaResumenResponse.delDia(dia: Int, anotados: Set<Long>): RutinaResumenResponse {
    val deEseDia = delDia(ejercicios.orEmpty(), dia) { it.dia }
    val ids = deEseDia.map { it.ejercicioId }.toSet()
    return copy(ejercicios = deEseDia + ejercicios.orEmpty().filter { it.ejercicioId in anotados && it.ejercicioId !in ids }.distinctBy { it.ejercicioId })
}

/** El día al que pertenece: el que dijo la API o, mientras no suba, el del celular al empezar. */
internal val SesionLocal.dia: String get() = fecha ?: diaDe(iniciadaEn)

internal fun diaDe(instante: Long): String = diaDelGimnasio(instante)

internal fun BigDecimal.enCentesimas(): Int = movePointRight(2).setScale(0, RoundingMode.HALF_UP).toInt()

internal fun SerieLocal.porSubir() = copy(revision = revision + 1, estado = SerieLocal.PENDIENTE, motivo = null)
