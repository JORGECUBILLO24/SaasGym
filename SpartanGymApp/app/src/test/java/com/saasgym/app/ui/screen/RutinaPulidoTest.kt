package com.saasgym.app.ui.screen

import android.app.Application
import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import com.google.gson.Gson
import com.saasgym.app.datos.ANA
import com.saasgym.app.datos.DatosLocales
import com.saasgym.app.datos.RutinaGuardada
import com.saasgym.app.datos.baseEnMemoria
import com.saasgym.app.entrenamiento.Unidad
import com.saasgym.app.entrenamiento.diaSemanaDe
import com.saasgym.app.network.AppConfigResponse
import com.saasgym.app.network.EjercicioRutinaResponse
import com.saasgym.app.network.RutinaResumenResponse
import com.saasgym.app.ui.theme.SaasGymAppTheme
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
import org.robolectric.annotation.GraphicsMode

/** Rutina terminada, nombres largos y dos rutinas con el mismo nombre. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h740dp-xhdpi")
class RutinaPulidoTest {
    @get:Rule val pantalla = createComposeRule()

    private val app: Application = RuntimeEnvironment.getApplication()
    private val base = baseEnMemoria()
    private val hoy = diaSemanaDe(hoyIso())

    private lateinit var datos: DatosLocales

    @Before fun preparar() { datos = prepararApp(app, base) }
    @After fun cerrar() { DatosLocales.usar(null); base.close() }

    private fun ejercicio(id: Long, nombre: String, dia: Int?, hecho: Boolean) = EjercicioRutinaResponse(
        ejercicioId = id, ejercicio = nombre, tipoEjercicio = "Fuerza", equipo = "Barra", series = 2, repeticiones = 10,
        grupoMuscular = "Pecho", diaSemana = dia, completadoEstaSemana = hecho
    )

    private fun abrirRutina(vararg ejercicios: EjercicioRutinaResponse) {
        runBlocking {
            val rutina = RutinaResumenResponse(id = "r1", nombre = "Fuerza total", ejercicios = ejercicios.toList())
            base.rutinas().guardar(listOf(RutinaGuardada("gym-1", "ana", "r1", 0, lunesDe(hoyIso()), Gson().toJson(rutina))))
        }
        pantalla.setContent {
            SaasGymAppTheme { Surface { PantallaUsuario(usuario = "ana@ejemplo.test", socioId = "ana", appConfig = AppConfigResponse()) } }
        }
        pantalla.esperarTexto("Rutina").performClick()
        pantalla.esperarTexto("Mis rutinas")
    }

    private fun exacto(texto: String) = pantalla.onAllNodes(hasText(texto)).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun conTodoLoDeHoyHechoNoOfreceEntrenarSinoRepetir() {
        abrirRutina(ejercicio(1, "Sentadilla", hoy, hecho = true))
        pantalla.esperarTexto("Completado hoy")
        pantalla.esperarTexto("Repetir entrenamiento")
        assertFalse(exacto("Entrenar"))
        pantalla.esperarTexto("Ver plan completo").performScrollTo().performClick()
        pantalla.esperarTexto("Completado hoy")
        assertFalse(exacto("Entrenar"))
    }

    @Test
    fun sinDiaFijoLoHechoCuentaPorSemana() {
        // El check de la API es semanal: sin día no se puede afirmar que fue hoy.
        abrirRutina(ejercicio(1, "Sentadilla", null, hecho = true))
        pantalla.esperarTexto("Completado esta semana")
        assertFalse(exacto("Completado hoy"))
    }

    @Test
    fun siFaltaAlgoSigueElBotonDeEntrenar() {
        abrirRutina(ejercicio(1, "Sentadilla", hoy, hecho = true), ejercicio(2, "Remo", hoy, hecho = false))
        pantalla.esperarTexto("Entrenar")
        assertFalse(pantalla.hay("Completado"))
    }

    @Test
    fun unNombreLargoUsaDosLineas() {
        val largo = "Press de banca inclinado con mancuernas y agarre neutro en banco"
        abrirRutina(ejercicio(1, largo, hoy, hecho = false))
        val textos = mutableListOf<TextLayoutResult>()
        pantalla.esperarTexto(largo).performScrollTo()
        // La tarjeta junta sus textos en un nodo: el del nombre se busca sin juntar.
        pantalla.onNode(hasText(largo), useUnmergedTree = true).fetchSemanticsNode()
            .config[SemanticsActions.GetTextLayoutResult].action?.invoke(textos)
        assertEquals(2, textos.single().lineCount)
    }

    @Test
    fun elPesoDeLaRutinaSaleEnLaUnidadElegida() {
        runBlocking { datos.registro.elegirUnidad(ANA, Unidad.LB) }
        abrirRutina(ejercicio(1, "Sentadilla", hoy, hecho = false).copy(pesoSugeridoKg = 40.0))
        pantalla.esperarTexto("88.2 lb", parte = true)
        assertFalse(pantalla.hay("40kg") || pantalla.hay("40 kg"))
    }

    @Test
    fun dosRutinasConElMismoNombreSeDistinguen() {
        fun r(nombre: String, fecha: String?, entrenador: String? = null) =
            RutinaResumenResponse(nombre = nombre, fechaAsignacion = fecha, entrenador = entrenador)

        assertEquals(
            listOf("Fuerza · 3 dic 2026", "Fuerza · 10 dic 2026", "Cardio"),
            nombresDeRutinas(listOf(r("Fuerza", "2026-12-03"), r("Fuerza", "2026-12-10"), r("Cardio", "2026-12-10")))
        )
        assertEquals(
            listOf("Fuerza · Marta", "Fuerza · Luis"),
            nombresDeRutinas(listOf(r("Fuerza", "2026-12-03", "Marta"), r("Fuerza", "2026-12-03", "Luis")))
        )
        assertEquals(listOf("Fuerza · 1", "Fuerza · 2"), nombresDeRutinas(listOf(r("Fuerza", null), r("Fuerza", null))))
        assertTrue(nombresDeRutinas(emptyList()).isEmpty())
    }
}
