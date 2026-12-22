package com.saasgym.app.ui.screen

import android.app.Application
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.work.testing.WorkManagerTestInitHelper
import com.google.gson.Gson
import com.saasgym.app.datos.BaseLocal
import com.saasgym.app.datos.DatosLocales
import com.saasgym.app.datos.RutinaGuardada
import com.saasgym.app.network.EjercicioRutinaResponse
import com.saasgym.app.network.RetrofitClient
import com.saasgym.app.network.RutinaResumenResponse
import com.saasgym.app.network.SaasGymApi
import com.saasgym.app.network.SessionStore
import com.saasgym.app.sesionDe
import kotlinx.coroutines.runBlocking
import java.io.IOException
import java.lang.reflect.Proxy

internal val SIN_RED = Proxy.newProxyInstance(SaasGymApi::class.java.classLoader, arrayOf(SaasGymApi::class.java)) { _, metodo, _ ->
    if (metodo.name == "toString") "sin red" else throw IOException("sin red")
} as SaasGymApi

/** Una API que responde lo que diga la prueba según el nombre del método. */
internal fun apiFalsa(responder: (metodo: String, args: Array<out Any?>) -> Any?): SaasGymApi =
    Proxy.newProxyInstance(SaasGymApi::class.java.classLoader, arrayOf(SaasGymApi::class.java)) { yo, metodo, args ->
        when (metodo.name) {
            "toString" -> "api falsa"
            "hashCode" -> System.identityHashCode(yo)
            "equals" -> yo === args[0]
            else -> responder(metodo.name, args.orEmpty())
        }
    } as SaasGymApi

/** Fuerza con barra (3 series), mancuernas y caminadora. */
internal val RUTINA_DE_PRUEBA = RutinaResumenResponse(
    id = "r1", nombre = "Tren superior", ejercicios = listOf(
        EjercicioRutinaResponse(
            ejercicioId = 25, ejercicio = "Press de banca con barra", tipoEjercicio = "Fuerza", equipo = "Barra",
            series = 3, repeticiones = 10, pesoSugeridoKg = 40.0, tiempoDescansoSegundos = 90, completadoEstaSemana = false
        ),
        EjercicioRutinaResponse(
            ejercicioId = 30, ejercicio = "Curl con mancuerna", tipoEjercicio = "Fuerza", equipo = "Mancuerna",
            series = 2, repeticiones = 12, tiempoDescansoSegundos = 0, completadoEstaSemana = false
        ),
        EjercicioRutinaResponse(
            ejercicioId = 40, ejercicio = "Caminadora", tipoEjercicio = "Cardio", duracionSegundos = 1200, completadoEstaSemana = false
        )
    )
)

internal fun prepararApp(app: Application, base: BaseLocal, api: SaasGymApi = SIN_RED): DatosLocales = runBlocking {
    WorkManagerTestInitHelper.initializeTestWorkManager(app)
    RetrofitClient.init(app)
    SessionStore.guardar(app, sesionDe("ana"))
    base.rutinas().guardar(listOf(RutinaGuardada("gym-1", "ana", "r1", 0, lunesDe(hoyIso()), Gson().toJson(RUTINA_DE_PRUEBA))))
    DatosLocales(app, base) { api }.also { DatosLocales.usar(it) }
}

/** Lo guardado se lee en otros hilos: se espera a que aparezca. */
internal fun ComposeContentTestRule.esperarTexto(texto: String, parte: Boolean = false): SemanticsNodeInteraction {
    waitUntil(10_000) { onAllNodes(hasText(texto, substring = parte)).fetchSemanticsNodes().isNotEmpty() }
    return onNodeWithText(texto, substring = parte)
}

internal fun ComposeContentTestRule.esperarDescripcion(texto: String): SemanticsNodeInteraction {
    waitUntil(10_000) { onAllNodesWithContentDescription(texto).fetchSemanticsNodes().isNotEmpty() }
    return onNodeWithContentDescription(texto)
}

internal fun ComposeContentTestRule.hay(texto: String): Boolean =
    onAllNodes(hasText(texto, substring = true)).fetchSemanticsNodes().isNotEmpty() ||
        onAllNodes(hasContentDescription(texto, substring = true)).fetchSemanticsNodes().isNotEmpty()
