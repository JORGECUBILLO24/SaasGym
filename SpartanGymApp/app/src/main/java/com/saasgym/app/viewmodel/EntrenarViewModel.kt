package com.saasgym.app.viewmodel

import android.app.Application
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.saasgym.app.datos.Cuenta
import com.saasgym.app.datos.DatosEntrenamiento
import com.saasgym.app.datos.DatosLocales
import com.saasgym.app.datos.RegistroSeries
import com.saasgym.app.datos.SerieLocal
import com.saasgym.app.entrenamiento.Marca
import com.saasgym.app.entrenamiento.dia
import com.saasgym.app.entrenamiento.Propuesta
import com.saasgym.app.entrenamiento.Unidad
import com.saasgym.app.entrenamiento.VistaEjercicio
import com.saasgym.app.entrenamiento.propuesta
import com.saasgym.app.entrenamiento.vistaDe
import com.saasgym.app.network.RutinaResumenResponse
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import java.util.UUID

/** Lo último que se hizo y todavía se puede deshacer. */
data class Deshacer(val texto: String, val serie: String, val ejercicioId: Long, val fila: Int, val marca: Marca, val eraBorrado: Boolean)

/**
 * La pantalla de entrenamiento. Lo guardado vive en la base local; aquí solo está lo que el socio
 * tiene a medias: lo que cambió y no ha guardado, y las filas que agregó.
 */
class EntrenarViewModel @JvmOverloads constructor(
    application: Application,
    private val datosLocales: DatosLocales = DatosLocales.de(application),
    /** El reloj que no se mueve si el celular cambia de hora. */
    private val reloj: () -> Long = SystemClock::elapsedRealtime
) : AndroidViewModel(application) {

    var datos by mutableStateOf<DatosEntrenamiento?>(null)
        private set
    var falloAlLeer by mutableStateOf(false)
        private set
    var falloAlGuardar by mutableStateOf(false)
        private set
    var deshacer by mutableStateOf<Deshacer?>(null)
        private set

    private var cuenta: Cuenta? = null
    private var sesionVista: String? = null
    private var diaVisto = 0
    private var rutinaId = ""

    /** La rutina como estaba al abrir la pantalla: si la cambian mientras tanto, se termina con esta. */
    private var planAbierto by mutableStateOf<RutinaResumenResponse?>(null)
    private val borradores = mutableStateMapOf<Pair<Long, Int>, Propuesta>()
    private val objetivos = mutableStateMapOf<Long, Int>()

    /**
     * El id de lo que se está guardando o no se pudo guardar en cada fila: reintentar no crea dos series.
     * Una vez guardada se olvida, porque al borrar otra las filas se renumeran y esa fila será de una serie nueva.
     */
    private val ids = mutableMapOf<Pair<Long, Int>, String>()
    private var ultimoGuardado = -PAUSA_ENTRE_SERIES

    val plan: RutinaResumenResponse? get() = datos?.let { if (it.sesionId != null) it.plan else planAbierto ?: it.plan }

    /** Escucha lo guardado mientras la pantalla está al frente; al volver, mira de nuevo la hora. */
    suspend fun observar(cuenta: Cuenta, rutinaId: String) {
        if (this.cuenta != cuenta || this.rutinaId != rutinaId) {
            olvidarLoAMedias()
            datos = null
            sesionVista = null
            this.cuenta = cuenta
            this.rutinaId = rutinaId
        }
        falloAlLeer = false
        datosLocales.registro.observar(cuenta, rutinaId).catch { falloAlLeer = true }.collect { nuevos ->
            val antes = sesionVista
            // Se terminó, o pasaron más de 4 horas: lo que estaba a medias era de la otra sesión.
            if (antes != null && nuevos.sesionId != antes) olvidarLoAMedias()
            sesionVista = nuevos.sesionId
            datos = nuevos
            if (planAbierto == null || nuevos.dia != diaVisto) planAbierto = nuevos.plan
            diaVisto = nuevos.dia
        }
    }

    /** La última vez de cada ejercicio, para precargar. Sin red, se usa lo que haya. */
    suspend fun actualizarResumen(cuenta: Cuenta) {
        try {
            datosLocales.registro.actualizarResumen(cuenta)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    fun vista(ejercicioId: Long): VistaEjercicio? {
        val ejercicio = plan?.ejercicios?.firstOrNull { it.ejercicioId == ejercicioId } ?: return null
        return vistaDe(ejercicio, datos ?: return null, objetivos[ejercicioId]) { fila -> borradores[ejercicioId to fila] }
    }

    fun cambiar(ejercicioId: Long, fila: Int, propuesta: Propuesta) { borradores[ejercicioId to fila] = propuesta }

    fun agregarSerie(ejercicioId: Long) { vista(ejercicioId)?.let { objetivos[ejercicioId] = it.filas.size + 1 } }

    fun elegirUnidad(unidad: Unidad) = escribir({ cuenta -> elegirUnidad(cuenta, unidad); true })

    /** [alGuardar] corre solo si la serie quedó en el celular: ahí empieza el descanso. */
    fun guardar(ejercicioId: Long, fila: Int, marca: Marca, alGuardar: () -> Unit = {}) {
        val plan = plan ?: return
        // Un segundo toque puede caer cuando la pantalla ya pasó a la fila siguiente.
        val ahora = reloj()
        if (ahora - ultimoGuardado < PAUSA_ENTRE_SERIES) return
        ultimoGuardado = ahora
        val clave = ejercicioId to fila
        val id = ids.getOrPut(clave) { UUID.randomUUID().toString() }
        escribir({ guardar(it, id, plan, ejercicioId, marca) }) {
            if (ids[clave] == id) ids.remove(clave)
            borradores.remove(clave)
            deshacer = Deshacer("Serie $fila guardada", id, ejercicioId, fila, marca, eraBorrado = false)
            alGuardar()
        }
    }

    fun corregir(serie: SerieLocal, marca: Marca) = escribir({ corregir(it, serie.id, marca) })

    fun borrar(serie: SerieLocal, numero: Int) = escribir({ borrar(it, serie.id) }) {
        deshacer = Deshacer("Serie $numero borrada", serie.id, serie.ejercicioId, numero, serie.marca, eraBorrado = true)
    }

    fun deshacer() {
        val ultimo = deshacer ?: return
        deshacer = null
        if (ultimo.eraBorrado) {
            escribir({ restaurar(it, ultimo.serie) })
        } else {
            // La fila vuelve a quedar libre con los mismos valores, para corregirlos.
            borradores[ultimo.ejercicioId to ultimo.fila] = ultimo.marca.propuesta()
            escribir({ borrar(it, ultimo.serie) })
        }
    }

    /** Al salir de la pantalla: la próxima vez se abre con la rutina que haya entonces. */
    fun alSalir() { datos = null; planAbierto = null; deshacer = null }

    /** Pasaron los segundos para deshacer [cual]. */
    fun olvidarDeshacer(cual: Deshacer) { if (deshacer == cual) deshacer = null }

    fun olvidarFallo() { falloAlGuardar = false }

    /** Los ejercicios que solo llevan check, y el check manual de los demás. */
    fun marcar(ejercicioId: Long, completado: Boolean) {
        val dia = plan?.ejercicios?.firstOrNull { it.ejercicioId == ejercicioId }?.dia
        escribir({ datosLocales.repositorio.marcar(it, rutinaId, ejercicioId, completado, dia); true })
    }

    fun terminar(alTerminar: () -> Unit) = escribir({ terminar(it, rutinaId); true }) { olvidarLoAMedias(); alTerminar() }

    fun reintentarSubida() = escribir({ datosLocales.repositorio.reintentarDetenidos(it); true })

    private fun olvidarLoAMedias() {
        borradores.clear(); objetivos.clear(); ids.clear()
        planAbierto = null
        deshacer = null
    }

    /** Fuera del alcance de la pantalla: salir enseguida no puede perder lo que se tocó. */
    private fun escribir(cambio: suspend RegistroSeries.(Cuenta) -> Boolean, despues: () -> Unit = {}) {
        val cuenta = cuenta ?: return
        viewModelScope.launch {
            val guardado = datosLocales.alcance.async {
                try {
                    datosLocales.registro.cambio(cuenta)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    false // p. ej. el celular sin espacio
                }
            }.await()
            if (guardado) despues() else falloAlGuardar = true
        }
    }

    private companion object {
        /** Nadie hace dos series en menos de un segundo. */
        const val PAUSA_ENTRE_SERIES = 1_000L
    }
}
