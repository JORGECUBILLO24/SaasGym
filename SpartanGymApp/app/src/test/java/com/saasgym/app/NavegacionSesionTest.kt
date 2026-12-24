package com.saasgym.app

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import com.saasgym.app.datos.DatosLocales
import com.saasgym.app.datos.baseEnMemoria
import com.saasgym.app.network.AuthResponse
import com.saasgym.app.network.RetrofitClient
import com.saasgym.app.network.SessionStore
import com.saasgym.app.ui.screen.apiFalsa
import com.saasgym.app.ui.screen.esperarTexto
import com.saasgym.app.ui.screen.hay
import com.saasgym.app.ui.screen.prepararApp
import com.saasgym.app.ui.theme.SaasGymAppTheme
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertNotEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast
import retrofit2.Response
import java.io.IOException

/** Quien vuelve a entrar empieza por Inicio, no por la pestaña donde cerró la sesión. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h740dp-xhdpi")
class NavegacionSesionTest {
    @get:Rule val pantalla = createAndroidComposeRule<ComponentActivity>()

    private val app: Application = RuntimeEnvironment.getApplication()
    private val base = baseEnMemoria()

    private val api = apiFalsa { metodo, _ ->
        when (metodo) {
            "salud" -> Response.success("{}".toResponseBody(null))
            "login" -> Response.success(AuthResponse(id = "ana", token = tokenDePrueba(), email = "ana@ejemplo.test", rol = "ROLE_SOCIO"))
            else -> throw IOException("fuera de la prueba")
        }
    }

    @Before fun preparar() {
        prepararApp(app, base)
        RetrofitClient.sustituir(api) { true }
        RetrofitClient.setAuthToken(SessionStore.cargar(app)?.token) // lo que hace MainActivity
    }

    @After fun cerrar() { RetrofitClient.sustituir(null); DatosLocales.usar(null); base.close() }

    private fun tocar(pestana: String) {
        pantalla.waitUntil(10_000) { pantalla.onAllNodes(hasText(pestana) and isSelectable()).fetchSemanticsNodes().isNotEmpty() }
        pantalla.onNode(hasText(pestana) and isSelectable()).performClick()
    }

    private fun entrar() {
        pantalla.esperarTexto("Correo electrónico")
        pantalla.onAllNodes(hasSetTextAction())[0].performTextReplacement("mi-gimnasio")
        pantalla.onAllNodes(hasSetTextAction())[1].performTextReplacement("ana@ejemplo.test")
        pantalla.onAllNodes(hasSetTextAction())[2].performTextReplacement("x")
        pantalla.onNode(hasText("Iniciar sesión") and hasClickAction()).performScrollTo().performClick()
    }

    /** La API contesta 401 a un pedido con el token guardado: igual que en el teléfono. */
    private fun rechazarElToken() {
        val cliente = OkHttpClient.Builder().addInterceptor(RetrofitClient.interceptor).addInterceptor { cadena ->
            okhttp3.Response.Builder().request(cadena.request()).protocol(Protocol.HTTP_1_1).code(401).message("no")
                .body("{}".toResponseBody(null)).build()
        }.build()
        cliente.newCall(Request.Builder().url("http://localhost/api/socio").build()).execute().close()
    }

    private fun enInicio() {
        pantalla.waitUntil(10_000) { pantalla.onAllNodes(isSelected()).fetchSemanticsNodes().isNotEmpty() }
        pantalla.onNode(hasText("Inicio") and isSelectable()).assertIsSelected()
        // El saludo en un aviso flotante tapaba el botón del QR.
        assertNotEquals("Bienvenido", ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun trasCerrarSesionDesdePerfilSeEntraPorInicio() {
        pantalla.setContent { SaasGymAppTheme { SaasGymNavigation(sesionGuardada = SessionStore.cargar(app)) } }
        tocar("Perfil")
        // Por semántica: desplazado al borde, el toque caería sobre la barra de abajo.
        pantalla.esperarTexto("Cerrar sesión").performSemanticsAction(SemanticsActions.OnClick)
        pantalla.esperarTexto("¿Cerrar sesión?")
        pantalla.onAllNodes(hasText("Cerrar sesión") and hasClickAction()).let { it[it.fetchSemanticsNodes().lastIndex].performClick() }
        entrar()
        enInicio()
    }

    @Test
    fun trasVencerLaSesionEnPerfilSeEntraPorInicio() {
        pantalla.setContent { SaasGymAppTheme { SaasGymNavigation(sesionGuardada = SessionStore.cargar(app)) } }
        tocar("Perfil")
        pantalla.esperarTexto("Cerrar sesión")
        rechazarElToken()
        entrar()
        enInicio()
    }
}
