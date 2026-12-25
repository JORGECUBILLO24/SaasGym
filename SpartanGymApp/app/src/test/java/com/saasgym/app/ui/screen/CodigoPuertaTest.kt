package com.saasgym.app.ui.screen

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.saasgym.app.network.AsistenciaQrTokenResponse
import com.saasgym.app.ui.theme.SaasGymAppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import retrofit2.Response
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h740dp-xhdpi")
class CodigoPuertaTest {
    @get:Rule val pantalla = createComposeRule()

    @Test
    fun elCodigoDibujadoSeLeeIgual() {
        val texto = "GIMNASIO_ASISTENCIA|7f1c|abc|1766700000|firma-_="
        val dibujo = dibujarQr(texto)
        // Como en la pantalla: cada punto más grande, sin difuminar.
        val lado = dibujo.width * 6
        val puntos = IntArray(lado * lado) { dibujo.getPixel((it % lado) / 6, (it / lado) / 6) }
        assertEquals(texto, QRCodeReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(lado, lado, puntos)))).text)
    }

    @Test
    fun seRenuevaAntesDeVencer() {
        var pedidos = 0
        pantalla.setContent {
            SaasGymAppTheme { CodigoPuerta { pedidos++; Response.success(AsistenciaQrTokenResponse(token = "t$pedidos", ttlSegundos = 180)) } }
        }
        pantalla.onNodeWithContentDescription("Código QR de entrada").assertExists()
        assertEquals(1, pedidos)
        pantalla.mainClock.advanceTimeBy(151_000)
        pantalla.waitForIdle()
        assertEquals(2, pedidos)
    }

    @Test
    fun sinConexionLoDiceYSePuedeReintentar() {
        var conRed = false
        pantalla.setContent {
            SaasGymAppTheme { CodigoPuerta { if (conRed) Response.success(AsistenciaQrTokenResponse(token = "t", ttlSegundos = 180)) else throw IOException("sin red") } }
        }
        conRed = true
        pantalla.onNodeWithText("Reintentar").performClick()
        pantalla.onNodeWithContentDescription("Código QR de entrada").assertExists()
    }
}
