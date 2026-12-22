package com.saasgym.app.ui.screen

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import com.saasgym.app.network.NoLeidosResponse
import com.saasgym.app.network.RetrofitClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import retrofit2.Response

/** El globo de «Mensajes»: solo se consulta con sesión de socio o entrenador y no pasa de una cuenta a otra. */
@RunWith(RobolectricTestRunner::class)
class ContadorMensajesTest {
    @get:Rule val pantalla = createComposeRule()

    private var usuario by mutableStateOf("ana")
    private var rol by mutableStateOf("ROLE_SOCIO")
    private var pedidos = 0
    private var total = 3L
    private var visible = mutableIntStateOf(-1)

    private val api = apiFalsa { _, _ ->
        pedidos++
        Response.success(NoLeidosResponse(total))
    }

    @Before fun entrar() = RetrofitClient.setAuthToken("token")

    @After fun salir() = RetrofitClient.setAuthToken(null)

    private fun mostrar() = pantalla.setContent { visible = contadorDeMensajes(usuario, rol, api) }

    private fun pasarUnMinuto() {
        pantalla.mainClock.advanceTimeBy(61_000)
        pantalla.waitForIdle()
    }

    @Test
    fun conSesionDeSocioODeEntrenadorSeConsulta() {
        mostrar()
        pantalla.waitForIdle()
        assertEquals(3, visible.intValue)
        rol = "ROLE_ENTRENADOR"
        total = 5
        pantalla.waitForIdle()
        assertEquals(5, visible.intValue)
    }

    @Test
    fun sinSesionNoSeConsulta() {
        usuario = ""
        rol = ""
        RetrofitClient.setAuthToken(null)
        mostrar()
        pasarUnMinuto()
        assertEquals(0, pedidos)
    }

    @Test
    fun conOtroRolNoSeConsulta() {
        rol = "ROLE_RECEPCIONISTA"
        mostrar()
        pasarUnMinuto()
        assertEquals(0, pedidos)
    }

    @Test
    fun siLaSesionVencioNoSeSiguePreguntando() {
        mostrar()
        pantalla.waitForIdle()
        RetrofitClient.setAuthToken(null)
        val antes = pedidos
        pasarUnMinuto()
        assertEquals(antes, pedidos)
    }

    @Test
    fun alCerrarSesionElContadorSeBorraYNoLlegaALaSiguienteCuenta() {
        mostrar()
        pantalla.waitForIdle()
        assertEquals(3, visible.intValue)

        usuario = ""
        rol = ""
        pantalla.waitForIdle()
        assertEquals(0, visible.intValue)
        val antes = pedidos
        pasarUnMinuto()
        assertEquals(antes, pedidos)

        total = 0
        usuario = "beto"
        rol = "ROLE_SOCIO"
        pantalla.waitForIdle()
        assertEquals(0, visible.intValue)
    }
}
