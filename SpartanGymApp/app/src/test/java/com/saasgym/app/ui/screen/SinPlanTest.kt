package com.saasgym.app.ui.screen

import android.app.Application
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.height
import com.saasgym.app.network.AppConfigResponse
import com.saasgym.app.network.DashboardResponse
import com.saasgym.app.network.RetrofitClient
import com.saasgym.app.ui.theme.SaasGymAppTheme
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

/** Sin plan activo o sin entrenador, la app no habla como si los hubiera. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h740dp-xhdpi")
class SinPlanTest {
    @get:Rule val pantalla = createComposeRule()

    private val app: Application = RuntimeEnvironment.getApplication()
    private val sinPlan = DashboardResponse(tipoMembresia = "Sin Membresía Activa", nombreEntrenador = "N/A")

    @Before fun preparar() { RetrofitClient.init(app) }

    private fun mostrar(contenido: @Composable () -> Unit) = pantalla.setContent {
        SaasGymAppTheme { Column(Modifier.verticalScroll(rememberScrollState())) { contenido() } }
    }

    @Test
    fun elInicioDiceQueNoHayPlanYDondeRenovarlo() {
        mostrar { ResumenMembresia(sinPlan, onClick = {}) }
        pantalla.esperarTexto("Sin plan activo")
        pantalla.esperarTexto("Renuévalo en Pagos o en recepción")
        assertFalse(pantalla.hay("Sin fecha") || pantalla.hay("N/A"))
    }

    @Test
    fun elDetalleDelPlanExplicaComoRenovarSinHablarDeUnPlanVigente() {
        var renovar = false
        mostrar {
            DetalleMembresiaUsuario(AppConfigResponse(), sinPlan, plan = null, tipos = emptyList(),
                tipoMembresiaSiguienteId = null, tipoMembresiaSiguiente = null,
                onPlanSiguienteActualizado = {}, onRenovar = { renovar = true }, onVolver = {})
        }
        pantalla.esperarTexto("No tienes un plan activo", parte = true)
        assertFalse(pantalla.hay("seguirá vigente") || pantalla.hay("Plan para el próximo período") || pantalla.hay("N/A"))
        pantalla.esperarTexto("Renovar plan").performScrollTo().performClick()
        assertTrue(renovar)
    }

    @Test
    fun conPlanElDetalleSigueExplicandoElProximoPeriodo() {
        mostrar {
            DetalleMembresiaUsuario(AppConfigResponse(), DashboardResponse(tipoMembresia = "Mensual", fechaVencimiento = "2027-01-15"),
                plan = null, tipos = emptyList(), tipoMembresiaSiguienteId = null, tipoMembresiaSiguiente = null,
                onPlanSiguienteActualizado = {}, onRenovar = {}, onVolver = {})
        }
        pantalla.esperarTexto("seguirá vigente", parte = true)
        assertFalse(pantalla.hay("No tienes un plan activo"))
    }

    private fun credencial(vencimiento: String) = mostrar {
        CredencialSistemaCard(nombre = "Ana", correo = "ana@ejemplo.test", bloqueTitulo = "Membresía",
            bloqueValor = "Sin Membresía Activa de prueba", sucursal = "Centro", permisos = "Socio",
            detalles = listOf("Vencimiento" to vencimiento))
    }

    @Test
    fun elPerfilSinPlanNoDiceSinVencimientoYSusDosTarjetasMidenIgual() {
        credencial("")
        pantalla.esperarTexto("Pagos o recepción")
        assertFalse(pantalla.hay("Sin vencimiento") || pantalla.hay("Sin fecha"))
        val tarjetas = pantalla.onAllNodesWithTag("dato-principal")
        assertEquals(tarjetas[0].getUnclippedBoundsInRoot().height, tarjetas[1].getUnclippedBoundsInRoot().height)
    }

    @Test
    fun sinEntrenadorNoSeDiceQueYaVeLosDatos() {
        mostrar { EstadoRutina(asignada = false, conEntrenador = false) }
        pantalla.esperarTexto("Esperando tu rutina")
        assertFalse(pantalla.hay("entrenador"))
    }

    @Test
    fun conEntrenadorSiSeDice() {
        mostrar { EstadoRutina(asignada = false, conEntrenador = true) }
        pantalla.esperarTexto("Tu entrenador ya ve tus datos, no tu foto.")
    }
}
