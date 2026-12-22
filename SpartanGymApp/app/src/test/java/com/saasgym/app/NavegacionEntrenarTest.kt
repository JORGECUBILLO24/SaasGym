package com.saasgym.app

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.saasgym.app.datos.ANA
import com.saasgym.app.datos.DatosLocales
import com.saasgym.app.datos.SerieLocal
import com.saasgym.app.datos.baseEnMemoria
import com.saasgym.app.entrenamiento.Unidad
import com.saasgym.app.network.RetrofitClient
import com.saasgym.app.network.SessionStore
import com.saasgym.app.ui.screen.esperarDescripcion
import com.saasgym.app.ui.screen.esperarTexto
import com.saasgym.app.ui.screen.hay
import com.saasgym.app.ui.screen.prepararApp
import com.saasgym.app.ui.theme.SaasGymAppTheme
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Cómo se entra a entrenar y a dónde se vuelve, con sesión, sin ella y si vence a la mitad. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h740dp-xhdpi")
class NavegacionEntrenarTest {
    @get:Rule val pantalla = createAndroidComposeRule<ComponentActivity>()

    private val app: Application = RuntimeEnvironment.getApplication()
    private val base = baseEnMemoria()
    private lateinit var datosLocales: DatosLocales

    @Before
    fun preparar() {
        datosLocales = prepararApp(app, base)
        runBlocking { datosLocales.registro.elegirUnidad(ANA, Unidad.KG) }
    }

    @After fun cerrar() { DatosLocales.usar(null); base.close() }

    private fun abrir() = pantalla.setContent { SaasGymAppTheme { SaasGymNavigation(sesionGuardada = SessionStore.cargar(app)) } }

    private fun vencer() = SessionStore.vencer(app, SessionStore.cargar(app)!!.token)

    private fun atras() = pantalla.runOnUiThread { pantalla.activity.onBackPressedDispatcher.onBackPressed() }

    @Test
    fun conSesionEntraDesdeSuRutinaYVuelveAElla() {
        abrir()
        pantalla.esperarTexto("Rutina").performClick()
        pantalla.esperarTexto("Entrenar").performScrollTo().performClick()
        pantalla.esperarTexto("GUARDAR SERIE 1")
        atras()
        pantalla.esperarTexto("Mis rutinas")
    }

    @Test
    fun siVenceMientrasEntrenaSigueYAlSalirVaAIniciarSesion() {
        abrir()
        pantalla.esperarTexto("Rutina").performClick()
        pantalla.esperarTexto("Entrenar").performScrollTo().performClick()
        pantalla.esperarTexto("GUARDAR SERIE 1")
        vencer()
        pantalla.esperarTexto("GUARDAR SERIE 1").performClick()
        pantalla.esperarTexto("Tu sesión venció.", parte = true)
        pantalla.esperarTexto("GUARDAR SERIE 2")
        atras()
        pantalla.esperarTexto("Correo electrónico")
    }

    @Test
    fun conLaSesionVencidaSeEntrenaSinConexionYSeVuelveAlInicio() {
        vencer()
        abrir()
        pantalla.esperarTexto("Entrenar sin conexión").performScrollTo().performClick()
        pantalla.esperarDescripcion("Entrenar Tren superior").performClick()
        pantalla.esperarTexto("GUARDAR SERIE 1")
        atras()
        pantalla.esperarDescripcion("Entrenar Tren superior")
        atras()
        pantalla.esperarTexto("Correo electrónico")
    }

    @Test
    fun siElGimnasioSeQuedaSinServicioSaleDeEntrenarYConservaLoQueFaltaSubir() {
        abrir()
        pantalla.esperarTexto("Rutina").performClick()
        pantalla.esperarTexto("Entrenar").performScrollTo().performClick()
        pantalla.esperarTexto("GUARDAR SERIE 1").performClick()
        pantalla.esperarTexto("GUARDAR SERIE 2")

        RetrofitClient.setAuthToken(SessionStore.cargar(app)!!.token)
        responder(401)

        pantalla.esperarTexto("Correo electrónico")
        pantalla.waitForIdle()
        assertFalse(pantalla.hay("Entrenar sin conexión"))
        fun sinSubir() = runBlocking { base.series().de("gym-1", "ana") }.map { it.estado }
        assertEquals(listOf(SerieLocal.PENDIENTE), sinSubir())

        // Al volver a entrar siguen ahí, listas para subir.
        runBlocking { datosLocales.entrar(sesionDe("ana")) }
        assertEquals(listOf(SerieLocal.PENDIENTE), sinSubir())
        assertEquals(ANA, SessionStore.cuentaSinConexion(app))
    }

    @Test
    fun siElCorteSeSabeAlIntentarEntrarElBotonDesaparece() {
        SessionStore.guardarGimnasio(app, "gym-uno")
        RetrofitClient.setGimnasioSlug("gym-uno")
        vencer()
        RetrofitClient.setAuthToken(null)
        abrir()
        pantalla.esperarTexto("Entrenar sin conexión")

        responder(403)

        pantalla.waitUntil(10_000) { !pantalla.hay("Entrenar sin conexión") }
        pantalla.esperarTexto("Correo electrónico")
    }

    /** Un pedido cualquiera que la API rechaza porque el gimnasio se quedó sin servicio. */
    private fun responder(codigo: Int) {
        val http = OkHttpClient.Builder().addInterceptor(RetrofitClient.interceptor).addInterceptor { chain ->
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(codigo).message("")
                .body("""{"codigo":"GIMNASIO_NO_DISPONIBLE","detail":"No disponible."}""".toResponseBody(null)).build()
        }.build()
        http.newCall(Request.Builder().url("https://api.test/").build()).execute().close()
    }

    @Test
    fun sinDatosGuardadosNoHayBoton() {
        SessionStore.limpiar(app) // cerró sesión: no hay cuenta de quién entrenar
        abrir()
        pantalla.esperarTexto("Correo electrónico")
        pantalla.waitForIdle()
        assertFalse(pantalla.hay("Entrenar sin conexión"))
    }
}
