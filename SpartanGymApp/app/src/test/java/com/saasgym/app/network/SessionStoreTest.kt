package com.saasgym.app.network

import android.content.Context
import com.saasgym.app.SaasGymApplication
import com.saasgym.app.datos.Cuenta
import com.saasgym.app.datos.DatosLocales
import com.saasgym.app.sesionDe
import com.saasgym.app.tokenDePrueba
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class SessionStoreTest {
    private val app: Context = RuntimeEnvironment.getApplication()

    @Test
    fun laCuentaSaleDelTokenYNoDelCodigoEscrito() {
        SessionStore.guardarGimnasio(app, "spartan-gym")
        SessionStore.guardar(app, sesionDe("ana"))
        assertEquals(Cuenta("gym-1", "ana"), SessionStore.ultimaCuenta(app))
    }

    @Test
    fun unaSesionGuardadaPorLaVersionAnteriorSigueValiendo() {
        app.getSharedPreferences("gym_session", Context.MODE_PRIVATE).edit()
            .putString("token", tokenDePrueba("gym-7")).putString("email", "ana@ejemplo.test")
            .putString("role", "ROLE_SOCIO").putString("user_id", "ana").commit()
        assertEquals("ana", SessionStore.cargar(app)?.userId)
        assertEquals(Cuenta("gym-7", "ana"), SessionStore.ultimaCuenta(app))
    }

    @Test
    fun sinSesionNoHayCuenta() {
        assertNull(SessionStore.ultimaCuenta(app))
    }

    @Test
    @Config(application = SaasGymApplication::class)
    fun alAbrirLaAppLaConexionYaTieneElGimnasioGuardado() {
        SessionStore.guardarGimnasio(app, "otro-gym")
        (app as SaasGymApplication).onCreate()
        DatosLocales.usar(null)
        assertEquals("otro-gym", RetrofitClient.gimnasioActual())
    }
}
