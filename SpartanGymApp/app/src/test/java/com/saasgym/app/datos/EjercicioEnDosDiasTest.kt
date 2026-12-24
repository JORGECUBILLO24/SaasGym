package com.saasgym.app.datos

import com.saasgym.app.entrenamiento.Marca
import com.saasgym.app.network.EjercicioRutinaResponse
import com.saasgym.app.network.ResumenEntrenamientosResponse
import com.saasgym.app.network.RutinaResumenResponse
import com.saasgym.app.sesionDe
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import retrofit2.Response

/** El mismo ejercicio en lunes y jueves: cada día se marca y cuenta por separado, también sin red. */
@RunWith(RobolectricTestRunner::class)
class EjercicioEnDosDiasTest {
    private val base = baseEnMemoria()
    private var hoy = "2026-12-23" // miércoles; la semana va del 21 al 27
    private var ahora = instante("2026-12-23", 19)
    private var lunesHecho = false
    private var juevesHecho = false

    private fun press(dia: Int, series: Int, hecho: Boolean) = EjercicioRutinaResponse(
        ejercicioId = 25, ejercicio = "Press banca", tipoEjercicio = "Fuerza", equipo = "Barra",
        series = series, repeticiones = 10, diaSemana = dia, completadoEstaSemana = hecho
    )

    private fun rutina() = RutinaResumenResponse(
        id = "r1", nombre = "Pecho", ejercicios = listOf(press(1, 3, lunesHecho), press(4, 2, juevesHecho))
    )

    private val repo = RepositorioRutinas(base, { ANA }, { Response.success(listOf(rutina())) }, {}, { hoy })
    private val registro = RegistroSeries(base, { ANA }, { sesionDe("ana") },
        { Response.success(ResumenEntrenamientosResponse(emptyList())) }, { _, _, _ -> Response.success(emptyList()) }, {}, { ahora })

    @After fun cerrar() = base.close()

    private fun prueba(bloque: suspend () -> Unit) = runBlocking { repo.actualizar(ANA); bloque() }

    /** Si están hechos el lunes y el jueves, en ese orden. */
    private suspend fun dias() = withTimeout(10_000) { repo.observar(ANA).first() }
        .rutinas.single().ejercicios!!.map { it.completadoEstaSemana == true }

    private suspend fun avance() = withTimeout(10_000) { repo.observar(ANA).first() }.rutinas.single().progresoSemana!!

    private suspend fun enviados() = base.checks().de("gym-1", "ana").map { it.fecha to it.completado }.toSet()

    @Test
    fun marcarElLunesNoMarcaElJueves() = prueba {
        repo.marcar(ANA, "r1", 25, true, dia = 1)
        assertEquals(listOf(true, false), dias())
        assertEquals(0.5, avance(), 0.0001)
        // Se sube con la fecha del lunes: la API lo pone en ese renglón.
        assertEquals(setOf("2026-12-21" to true), enviados())
    }

    @Test
    fun marcarElJuevesNoMarcaElLunesAunqueNoHayaLlegado() = prueba {
        repo.marcar(ANA, "r1", 25, true, dia = 4)
        assertEquals(listOf(false, true), dias())
        assertEquals(setOf("2026-12-24" to true), enviados())
    }

    @Test
    fun losDosDiasSeMarcanCadaUnoPorSuLado() = prueba {
        repo.marcar(ANA, "r1", 25, true, dia = 1)
        repo.marcar(ANA, "r1", 25, true, dia = 4)
        assertEquals(listOf(true, true), dias())
        repo.marcar(ANA, "r1", 25, false, dia = 4)
        assertEquals(listOf(true, false), dias())
    }

    @Test
    fun desmarcarElLunesQueVinoDeLaApiNoTocaElJueves() {
        lunesHecho = true
        juevesHecho = false
        prueba {
            repo.marcar(ANA, "r1", 25, false, dia = 1)
            assertEquals(listOf(false, false), dias())
            // Pudo haberse hecho hoy, miércoles: se quita también esa fecha.
            assertEquals(setOf("2026-12-21" to false, "2026-12-23" to false), enviados())
        }
    }

    @Test
    fun conLosDosHechosDesmarcarUnoNoBorraLaFechaDeHoy() {
        lunesHecho = true
        juevesHecho = true
        prueba {
            repo.marcar(ANA, "r1", 25, false, dia = 1)
            assertEquals(listOf(false, true), dias())
            assertEquals(setOf("2026-12-21" to false), enviados())
        }
    }

    @Test
    fun laSesionDeOtroDiaCubreElPrimeroPendiente() = prueba {
        repo.marcar(ANA, "r1", 25, true) // hoy miércoles, sin decir de qué día
        assertEquals(listOf(true, false), dias())
    }

    @Test
    fun entrenarElJuevesNoLoDaPorHechoPorqueSeHizoElLunes() {
        lunesHecho = true
        hoy = "2026-12-24"
        ahora = instante("2026-12-24", 19)
        prueba {
            val datos = withTimeout(10_000) { registro.observar(ANA, "r1").first() }
            assertEquals(listOf(4), datos.plan!!.ejercicios!!.map { it.diaSemana })
            assertEquals(emptySet<Long>(), datos.hechos)
        }
    }

    @Test
    fun lasSeriesDelJuevesCompletanSoloElJuevesConLasSuyas() {
        hoy = "2026-12-24"
        ahora = instante("2026-12-24", 19)
        prueba {
            listOf("s1", "s2").forEach { ahora += 60_000; registro.guardar(ANA, it, rutina(), 25, Marca(4000, 10)) }
            assertEquals(listOf(false, true), dias())
            assertEquals(0.5, avance(), 0.0001)
        }
    }

    @Test
    fun unaSerieDelJuevesAvanzaSoloElJueves() {
        hoy = "2026-12-24"
        ahora = instante("2026-12-24", 19)
        prueba {
            registro.guardar(ANA, "s1", rutina(), 25, Marca(4000, 10))
            assertEquals(listOf(false, false), dias())
            assertEquals(0.25, avance(), 0.0001) // media de uno de los dos
        }
    }
}
