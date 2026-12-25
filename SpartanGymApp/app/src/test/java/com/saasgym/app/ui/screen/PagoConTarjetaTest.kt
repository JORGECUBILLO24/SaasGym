package com.saasgym.app.ui.screen

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performSemanticsAction
import com.saasgym.app.network.AppConfigResponse
import com.saasgym.app.network.CuentaBancariaApp
import com.saasgym.app.network.RetrofitClient
import com.saasgym.app.network.TipoMembresiaResponse
import com.saasgym.app.ui.theme.SaasGymAppTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Response
import java.io.IOException

/** Si el gimnasio publicó su página de pago, el socio la abre desde la cuenta. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h740dp-xhdpi")
class PagoConTarjetaTest {
    @get:Rule val pantalla = createComposeRule()
    private val abiertos = mutableListOf<String>()

    @After fun cerrar() = RetrofitClient.sustituir(null)

    private fun abrir(enlace: String?) {
        RetrofitClient.sustituir(apiFalsa { metodo, _ ->
            when (metodo) {
                "cuentasBancarias" -> Response.success(listOf(CuentaBancariaApp("b1", banco = "Banco Ejemplo", numeroCuenta = "0000-0000", enlacePago = enlace)))
                "misSolicitudesPago" -> Response.success(emptyList<Any>())
                else -> throw IOException("fuera de la prueba")
            }
        })
        val navegador = object : UriHandler { override fun openUri(uri: String) { abiertos += uri } }
        pantalla.setContent {
            CompositionLocalProvider(LocalUriHandler provides navegador) {
                SaasGymAppTheme { RenovarMembresiaUsuario(listOf(TipoMembresiaResponse(id = 1, nombre = "Mensual")), AppConfigResponse(), {}, {}) }
            }
        }
        pantalla.esperarTexto("0000-0000")
    }

    @Test
    fun abreLaPaginaDelGimnasio() {
        abrir("https://pagos.ejemplo.test/mensual")
        pantalla.esperarTexto("Pagar con tarjeta").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(listOf("https://pagos.ejemplo.test/mensual"), abiertos)
    }

    @Test
    fun sinPaginaNoHayBoton() {
        abrir(null)
        assertFalse(pantalla.hay("Pagar con tarjeta"))
    }
}
