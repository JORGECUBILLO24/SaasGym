package com.saasgym.app.util

import android.app.Application
import android.content.Context
import com.saasgym.app.network.AppConfigResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** La marca guardada solo vale para el gimnasio del que vino. */
@RunWith(RobolectricTestRunner::class)
class MarcaGuardadaTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val marca = AppConfigResponse(gymName = "Gimnasio Uno", appName = "Uno Fit", accentColor = "#112233", fondoLogin = "/fondo.webp")

    @Test
    fun conSuCodigoVuelveEntera() {
        MarcaGuardada.guardar(app, "gimnasio-uno", marca)

        assertEquals(marca, MarcaGuardada.leer(app, "gimnasio-uno"))
    }

    @Test
    fun conOtroCodigoTodoEsSaasGym() {
        MarcaGuardada.guardar(app, "gimnasio-uno", marca)

        val leida = MarcaGuardada.leer(app, "gimnasio-dos")

        assertEquals("SaasGym", leida.nombreVisibleApp())
        assertNull(leida.accentColor)
        assertNull(leida.fondoLogin)
    }

    @Test
    fun sinCodigoTodoEsSaasGym() {
        MarcaGuardada.guardar(app, "gimnasio-uno", marca)

        assertEquals("SaasGym", MarcaGuardada.leer(app, "").nombreVisibleApp())
    }

    @Test
    fun loQueGuardoLaVersionAnteriorSinCodigoNoSeUsa() {
        app.getSharedPreferences("gym_branding", Context.MODE_PRIVATE).edit()
            .putString("gym_name", "Spartan Gym").putString("app_name", "Spartan Gym").commit()

        assertEquals("SaasGym", MarcaGuardada.leer(app, "").nombreVisibleApp())
        assertEquals("SaasGym", MarcaGuardada.leer(app, "spartan-gym").nombreVisibleApp())
    }
}
