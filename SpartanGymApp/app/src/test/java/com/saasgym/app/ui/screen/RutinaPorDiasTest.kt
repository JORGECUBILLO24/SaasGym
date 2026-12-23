package com.saasgym.app.ui.screen

import android.app.Application
import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.google.gson.Gson
import com.saasgym.app.datos.ANA
import com.saasgym.app.datos.DatosLocales
import com.saasgym.app.datos.RutinaGuardada
import com.saasgym.app.datos.baseEnMemoria
import com.saasgym.app.entrenamiento.Unidad
import com.saasgym.app.entrenamiento.diaSemanaDe
import com.saasgym.app.entrenamiento.nombreDia
import com.saasgym.app.network.AppConfigResponse
import com.saasgym.app.network.EjercicioRutinaResponse
import com.saasgym.app.network.RutinaResumenResponse
import com.saasgym.app.ui.theme.SaasGymAppTheme
import com.saasgym.app.viewmodel.EntrenarViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Inicio, Rutina, «Entrenar» y el plan completo cuando los ejercicios tienen día. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h740dp-xhdpi")
class RutinaPorDiasTest {
    @get:Rule val pantalla = createComposeRule()

    private val app: Application = RuntimeEnvironment.getApplication()
    private val base = baseEnMemoria()
    private lateinit var datosLocales: DatosLocales

    private val hoy = diaSemanaDe(hoyIso())
    private val manana = hoy % 7 + 1
    private fun ejercicio(id: Long, nombre: String, dia: Int?) = EjercicioRutinaResponse(
        ejercicioId = id, ejercicio = nombre, tipoEjercicio = "Fuerza", equipo = "Barra", series = 2, repeticiones = 10, diaSemana = dia, completadoEstaSemana = false
    )

    @Before fun preparar() { datosLocales = prepararApp(app, base) }
    @After fun cerrar() { DatosLocales.usar(null); base.close() }

    private fun conRutina(vararg ejercicios: EjercicioRutinaResponse) = runBlocking {
        datosLocales.registro.elegirUnidad(ANA, Unidad.KG)
        val rutina = RutinaResumenResponse(id = "r1", nombre = "Fuerza total", ejercicios = ejercicios.toList())
        base.rutinas().guardar(listOf(RutinaGuardada("gym-1", "ana", "r1", 0, lunesDe(hoyIso()), Gson().toJson(rutina))))
    }

    private fun abrirApp() = pantalla.setContent {
        SaasGymAppTheme { Surface { PantallaUsuario(usuario = "ana@ejemplo.test", socioId = "ana", appConfig = AppConfigResponse()) } }
    }

    private fun entrenar() = pantalla.setContent {
        SaasGymAppTheme { PantallaEntrenar(ANA, "r1", onSalir = {}, vm = EntrenarViewModel(app, datosLocales)) }
    }

    @Test
    fun elInicioYLaRutinaMuestranSoloLoDeHoyConSuDia() {
        conRutina(ejercicio(1, "Sentadilla", hoy), ejercicio(2, "Remo", manana), ejercicio(3, "Plancha", null))
        abrirApp()
        pantalla.esperarTexto("TU PLAN DE HOY · ${nombreDia(hoy).uppercase()}")
        pantalla.esperarTexto("2 ejercicios · Asignada")
        pantalla.esperarTexto("Ver entrenamiento").performClick()
        pantalla.esperarTexto("Hoy, ${nombreDia(hoy).lowercase()}")
        assertTrue(pantalla.hay("Sentadilla") && pantalla.hay("Plancha"))
        assertFalse(pantalla.hay("Remo"))
    }

    @Test
    fun elPlanCompletoSeAgrupaPorDia() {
        conRutina(ejercicio(1, "Sentadilla", hoy), ejercicio(2, "Remo", manana), ejercicio(3, "Plancha", null))
        abrirApp()
        pantalla.esperarTexto("Rutina").performClick()
        pantalla.esperarTexto("Ver plan completo").performScrollTo().performClick()
        pantalla.esperarTexto("Hoy, ${nombreDia(hoy).lowercase()}")
        pantalla.esperarTexto(nombreDia(manana))
        pantalla.esperarTexto("Cualquier día")
        assertTrue(listOf("Sentadilla", "Remo", "Plancha").all(pantalla::hay))
    }

    @Test
    fun siHoyNoHayLoDiceYMuestraCualSigue() {
        conRutina(ejercicio(2, "Remo", manana))
        abrirApp()
        pantalla.esperarTexto("Hoy no te toca entrenar. Sigue el ${nombreDia(manana).lowercase()}: 1 ejercicio.")
        pantalla.esperarTexto("Rutina").performClick()
        pantalla.esperarTexto("Hoy no te toca entrenar.")
        pantalla.esperarTexto(nombreDia(manana))
        assertTrue(pantalla.hay("Remo"))
        assertFalse(pantalla.hay("Entrenar"))
    }

    @Test
    fun entrenarMuestraSoloLoDeHoyYDiceElDia() {
        // El mismo ejercicio otro día, con otras series: cuentan las de hoy.
        conRutina(ejercicio(1, "Sentadilla", manana).copy(series = 5), ejercicio(1, "Sentadilla", hoy), ejercicio(2, "Remo", manana), ejercicio(3, "Plancha", null))
        entrenar()
        pantalla.esperarTexto("${nombreDia(hoy)} · 1 de 2 · Ver todos")
        assertFalse(pantalla.hay("Remo"))
        assertEquals(2, runBlocking { datosLocales.registro.elPlan() }!!.ejercicios!!.first().series)
    }

    @Test
    fun entrenarSinNadaParaHoyDiceCualSigue() {
        conRutina(ejercicio(2, "Remo", manana))
        entrenar()
        pantalla.esperarTexto("Hoy, ${nombreDia(hoy).lowercase()}, no te toca entrenar")
        pantalla.esperarTexto("Sigue el ${nombreDia(manana).lowercase()}: 1 ejercicio.", parte = true)
        assertTrue(pantalla.hay("Remo"))
    }

    private suspend fun com.saasgym.app.datos.RegistroSeries.elPlan() =
        observar(ANA, "r1").first().plan
}
