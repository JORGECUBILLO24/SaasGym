package com.saasgym.app.ui.screen

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performClick
import com.saasgym.app.network.CuentaBancariaApp
import com.saasgym.app.network.ReservaClaseRequest
import com.saasgym.app.network.SesionClaseResponse
import com.saasgym.app.ui.theme.SaasGymAppTheme
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Response

/** El socio ve las clases de la semana y aparta o suelta su lugar. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h740dp-xhdpi")
class ClasesTest {
    @get:Rule val pantalla = createComposeRule()

    private var clases = listOf(SesionClaseResponse("c1", hoyIso(), "Yoga", instructor = "Luis", sucursal = "Centro", hora = "18:00", minutos = 60, cupo = 10, ocupados = 3))
    private var rechazo: String? = null
    private val pedidos = mutableListOf<String>()

    private val api = apiFalsa { metodo, args ->
        when (metodo) {
            "clases" -> Response.success(clases)
            "reservarClase" -> {
                pedidos += "${args[0]} ${(args[1] as ReservaClaseRequest).fecha}"
                rechazo?.let { Response.error<Any>(409, """{"detail":"$it"}""".toResponseBody("application/problem+json".toMediaType())) }
                    ?: Response.success(Unit).also { clases = clases.map { c -> c.copy(ocupados = 4, miReserva = "r1") } }
            }
            "soltarClase" -> { pedidos += "soltar ${args[0]}"; clases = clases.map { it.copy(ocupados = 3, miReserva = null) }; Response.success(Unit) }
            else -> error("No se esperaba $metodo")
        }
    }

    private fun abrir() = pantalla.setContent { SaasGymAppTheme { ClasesSocio(onVolver = {}, api = api) } }

    @Test
    fun apartaSuLugarYLoSuelta() {
        abrir()
        pantalla.esperarTexto("Quedan 7 lugares")
        pantalla.esperarTexto("Apartar mi lugar").performClick()
        pantalla.esperarTexto("Tienes tu lugar")
        pantalla.esperarTexto("Soltar mi lugar").performClick()
        pantalla.esperarTexto("Apartar mi lugar")
        assertEquals(listOf("c1 ${hoyIso()}", "soltar r1"), pedidos)
    }

    @Test
    fun siLaApiNoDejaDiceElMotivo() {
        rechazo = "Tu membresía no cubre ese día."
        abrir()
        pantalla.esperarTexto("Apartar mi lugar").performClick()
        pantalla.esperarTexto("Tu membresía no cubre ese día.")
    }

    @Test
    fun llenaOEmpezadaNoSePuedeApartarYSinClasesLoDice() {
        val clase = clases.first()
        assertEquals("Quedan 7 lugares", lugaresDe(clase))
        assertEquals("Queda 1 lugar", lugaresDe(clase.copy(ocupados = 9)))
        assertEquals("Llena", lugaresDe(clase.copy(ocupados = 10)))
        assertEquals("Ya empezó", lugaresDe(clase.copy(empezo = true)))
        clases = emptyList()
        abrir()
        pantalla.esperarTexto("Sin clases esta semana")
    }

    @Test
    fun soloAbrePagosConDireccionSegura() {
        val cuenta = CuentaBancariaApp("b1")
        assertNull(enlaceDePago(cuenta))
        assertNull(enlaceDePago(cuenta.copy(enlacePago = "http://pagos.ejemplo.test")))
        assertNull(enlaceDePago(cuenta.copy(enlacePago = "intent://algo")))
        assertEquals("https://pagos.ejemplo.test/x", enlaceDePago(cuenta.copy(enlacePago = " https://pagos.ejemplo.test/x ")))
    }
}
