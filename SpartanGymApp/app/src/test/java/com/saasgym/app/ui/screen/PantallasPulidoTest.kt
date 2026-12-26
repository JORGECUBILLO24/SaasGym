package com.saasgym.app.ui.screen

import android.app.Application
import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.createComposeRule
import com.saasgym.app.network.AppConfigResponse
import com.saasgym.app.network.RetrofitClient
import com.saasgym.app.ui.theme.SaasGymAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** QR sin permiso, días del horario y la fecha corta de Comidas. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h740dp-xhdpi")
class PantallasPulidoTest {
    @get:Rule val pantalla = createComposeRule()

    private val app: Application = RuntimeEnvironment.getApplication()

    @Before fun preparar() { RetrofitClient.init(app) }

    @Test
    fun sinPermisoDeCamaraElQrNoDiceQueEstaBuscando() {
        pantalla.setContent { SaasGymAppTheme { Surface { TabQrAsistencia(appConfig = AppConfigResponse()) } } }
        pantalla.esperarTexto("Permitir cámara")
        assertFalse(pantalla.hay("Buscando"))
        assertFalse(pantalla.hay("Esperando QR"))
        assertFalse(pantalla.hay("Escanear otro QR"))
    }

    /** El socio escanea el QR del gimnasio con la app. La app nunca enseña un código suyo. */
    @Test
    fun seEntraEscaneandoElQrDelGimnasio() {
        pantalla.setContent { SaasGymAppTheme { Surface { TabQrAsistencia(appConfig = AppConfigResponse()) } } }
        pantalla.esperarTexto("Escanea el QR del gimnasio")
        assertFalse(pantalla.hay("mi código"))
    }

    @Test
    fun losDiasDelHorarioVanDeLunesADomingoSinMx() {
        assertEquals(listOf("L", "M", "M", "J", "V", "S", "D"), SEMANA.map { it.first })
        assertEquals("Lunes", SEMANA.first().second)
    }

    @Test
    fun laFechaDeComidasEsCorta() {
        assertEquals("Hoy, 23 dic", fechaBreve("2026-12-23", hoy = "2026-12-23"))
        assertEquals("Ayer, 22 dic", fechaBreve("2026-12-22", hoy = "2026-12-23"))
        assertEquals("Lun 21 dic", fechaBreve("2026-12-21", hoy = "2026-12-23"))
    }
}
