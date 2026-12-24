package com.saasgym.app.ui.screen

import android.app.Application
import android.os.Looper
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import com.saasgym.app.datos.DatosLocales
import com.saasgym.app.datos.baseEnMemoria
import com.saasgym.app.network.AppConfigResponse
import com.saasgym.app.network.ConversacionResponse
import com.saasgym.app.network.DashboardResponse
import com.saasgym.app.network.EntrenadorDashboardResponse
import com.saasgym.app.network.EntrenadorPerfilResponse
import com.saasgym.app.network.PerfilActualResponse
import com.saasgym.app.network.RetrofitClient
import com.saasgym.app.ui.theme.SaasGymAppTheme
import okhttp3.ResponseBody.Companion.toResponseBody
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import retrofit2.Response
import java.io.IOException
import java.time.Duration

/** La API del plan gratis se duerme: las pantallas la esperan solas y no presentan como dato lo que no cargó. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h740dp-xhdpi")
class EsperaEnPantallasTest {
    @get:Rule val pantalla = createComposeRule()

    private val app: Application = RuntimeEnvironment.getApplication()
    private val base = baseEnMemoria()

    private var despierto = true
    private var hayInternet = true
    private var cargas = 0
    private var dashboard = DashboardResponse(
        nombreCompleto = "Ana Pérez", tipoMembresia = "Membresía Mensual", fechaVencimiento = "2027-01-15",
        nombreEntrenador = "Luis Mora", totalEjercicios = 3, estadoAcceso = "Activo"
    )

    private val api = apiFalsa { metodo, _ ->
        if (!despierto || !hayInternet) throw IOException("sin respuesta")
        when (metodo) {
            "salud" -> Response.success("{}".toResponseBody(null))
            "obtenerDashboardSocio" -> { cargas++; Response.success(dashboard) }
            "obtenerPerfilActual" -> Response.success(PerfilActualResponse(nombres = "Ana", apellidos = "Pérez", email = "ana@ejemplo.test"))
            "obtenerDashboardEntrenador" -> { cargas++; Response.success(EntrenadorDashboardResponse(clientesAsignados = 4, rutinasCreadas = 2)) }
            "obtenerPerfilEntrenador" -> Response.success(EntrenadorPerfilResponse(nombres = "Luis", activo = true))
            "obtenerClientesEntrenador", "listarRutinas", "listarEjercicios",
            "listarProductosCatalogo", "listarSocios" -> Response.success(emptyList<Any>())
            "listarConversaciones" -> { cargas++; Response.success(listOf(ConversacionResponse(id = "c1", socioNombre = "Ana Pérez"))) }
            else -> throw IOException("fuera de la prueba")
        }
    }

    @Before fun preparar() {
        prepararApp(app, base)
        RetrofitClient.sustituir(api) { hayInternet }
    }

    @After fun cerrar() { RetrofitClient.sustituir(null); DatosLocales.usar(null); base.close() }

    private fun socio(pestana: Int = -1) = pantalla.setContent {
        SaasGymAppTheme { PantallaUsuario(socioId = "ana", appConfig = AppConfigResponse(), irA = pestana) }
    }

    private fun entrenador(pestana: Int = -1) = pantalla.setContent {
        SaasGymAppTheme { PantallaEntrenador(appConfig = AppConfigResponse(), irA = pestana) }
    }

    /** El reloj de la espera es el del teléfono; las animaciones, el de la prueba. */
    private fun pasan(segundos: Int) = repeat(segundos) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        pantalla.mainClock.advanceTimeBy(1_000)
    }

    /** Sigue pasando el tiempo hasta que aparezca: lo guardado se lee en otros hilos. */
    private fun llega(texto: String) {
        var vueltas = 0
        while (!pantalla.hay(texto)) {
            assertTrue("no llegó «$texto»", vueltas++ < 200)
            pasan(1)
            Thread.sleep(10)
        }
    }

    private fun deslizar() = pantalla.onNodeWithTag("recargable").performTouchInput { swipeDown(startY = top + 10, endY = bottom - 10) }

    @Test
    fun conElServidorDormidoAvisaYAlDespertarCargaSolo() {
        despierto = false
        socio()
        llega("El servidor se está activando")
        llega("Tren superior") // lo guardado en el celular no se tapa
        assertFalse(pantalla.hay("No se pudo actualizar"))
        assertEquals(0, cargas)

        despierto = true
        llega("Membresía Mensual")
        assertFalse(pantalla.hay("El servidor se está activando"))
        assertEquals(1, cargas)
    }

    @Test
    fun sinInternetLoDiceSinEsperarYOfreceReintentar() {
        hayInternet = false
        socio()
        llega("No hay conexión a internet")
        llega("Reintentar")
        assertFalse(pantalla.hay("El servidor se está activando"))
    }

    @Test
    fun siSeAgotaLaEsperaNoCulpaAlInternet() {
        despierto = false
        socio()
        pasan(310)
        llega("El servidor no respondió")
        llega("Reintentar")
        assertFalse(pantalla.hay("internet"))
    }

    @Test
    fun elPerfilSinRespuestaNoAfirmaNada() {
        despierto = false
        socio(pestana = 5)
        pasan(10)
        llega("Cargando…")
        listOf("Sin plan activo", "Sin correo registrado", "Sin registrar", "Sin asignar").forEach {
            assertFalse("dice «$it»", pantalla.hay(it))
        }

        despierto = true
        llega("ana@ejemplo.test")
        llega("Luis Mora")
    }

    @Test
    fun unSocioSinPlanSiLoDice() {
        dashboard = DashboardResponse(tipoMembresia = "Sin Membresía Activa", totalEjercicios = 0, nombreEntrenador = "N/A")
        socio(pestana = 5)
        llega("Sin plan activo")
        llega("Sin asignar")
    }

    @Test
    fun deslizarRecargaUnaSolaVez() {
        socio()
        llega("Membresía Mensual")
        despierto = false
        deslizar()
        pasan(2)
        deslizar()
        pasan(2)
        despierto = true
        pasan(30)
        assertEquals(2, cargas)
    }

    @Test
    fun deslizarSinInternetConservaLoQueSeVeia() {
        socio()
        llega("Membresía Mensual")
        hayInternet = false
        deslizar()
        llega("No hay conexión a internet")
        llega("Membresía Mensual")
        llega("Tren superior")
    }

    @Test
    fun elEntrenadorTambienEsperaYNoDiceQueNoTieneSocios() {
        despierto = false
        entrenador()
        pasan(10)
        llega("El servidor se está activando")
        assertFalse(pantalla.hay("Aún sin socios") || pantalla.hay("Aún no hay rutinas"))

        despierto = true
        llega("4 socios a tu cargo")
        assertFalse(pantalla.hay("El servidor se está activando"))
    }

    @Test
    fun venderNoDiceQueNoHayProductosMientrasElServidorDuerme() {
        despierto = false
        entrenador(pestana = 2)
        pasan(40)
        assertFalse(pantalla.hay("aún no tiene productos"))

        despierto = true
        llega("Tu sucursal aún no tiene productos.")
    }

    private fun mensajes() = pantalla.setContent {
        SaasGymAppTheme { MensajeriaScreen(esEntrenador = true, onVolver = {}, api = api) }
    }

    @Test
    fun mensajesEsperaAlServidorYCargaLaListaSola() {
        despierto = false
        mensajes()
        llega("El servidor se está activando")

        despierto = true
        llega("Ana Pérez")
        assertFalse(pantalla.hay("El servidor se está activando") || pantalla.hay("Conectando"))
    }

    @Test
    fun laListaDeMensajesSeRecargaDeslizando() {
        mensajes()
        llega("Ana Pérez")
        deslizar()
        pasan(5)
        assertEquals(2, cargas)

        hayInternet = false
        deslizar()
        llega("No hay conexión a internet")
        llega("Ana Pérez")
    }

    @Test
    fun elMensajeDeFalloSoloCulpaALaRedCuandoNoLaHay() {
        assertEquals("El servidor no respondió. Inténtalo en un momento.", motivoFallo(null))
        hayInternet = false
        assertEquals("No hay conexión a internet. Revisa tu conexión.", motivoFallo(null))
    }
}
