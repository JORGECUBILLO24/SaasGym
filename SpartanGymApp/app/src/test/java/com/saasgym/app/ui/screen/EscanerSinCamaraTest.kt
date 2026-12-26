package com.saasgym.app.ui.screen

import android.Manifest
import android.app.Application
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.util.Size
import androidx.activity.ComponentActivity
import androidx.camera.camera2.Camera2Config
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.CameraXConfig
import androidx.camera.core.RetryPolicy
import androidx.camera.lifecycle.ExperimentalCameraProviderConfiguration
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import com.saasgym.app.network.AppConfigResponse
import com.saasgym.app.network.RetrofitClient
import com.saasgym.app.ui.theme.SaasGymAppTheme
import org.junit.After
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
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowCameraCharacteristics
import org.robolectric.shadows.ShadowCameraManager
import org.robolectric.shadows.StreamConfigurationMapBuilder
import java.util.concurrent.Executor

/** La app se instala también donde no hay cámara. El escáner avisa en vez de cerrarla. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h740dp-xhdpi")
class EscanerSinCamaraTest {
    @get:Rule val pantalla = createAndroidComposeRule<ComponentActivity>()

    private val app: Application = RuntimeEnvironment.getApplication()
    private val camaras = app.getSystemService(CameraManager::class.java)
    private var enElEscaner by mutableStateOf(true)

    @Before fun preparar() {
        RetrofitClient.init(app)
        shadowOf(app).grantPermissions(Manifest.permission.CAMERA)
    }

    /** CameraX es una sola para todas las pruebas y se queda con las cámaras que vio al arrancar. */
    @After fun apagarCameraX() {
        bloqueada = false
        val unica = ProcessCameraProvider::class.java.getDeclaredField("sAppInstance").apply { isAccessible = true }
        (unica.get(null) as ProcessCameraProvider).shutdownAsync()
    }

    @Test
    fun sinNingunaCamaraAvisaEnVezDeCerrarse() {
        abrir()
        pantalla.esperarTexto(AVISO)
        pantalla.esperarTexto("Pide en recepción que registren tu entrada.")
        assertFalse(pantalla.hay("Buscando"))
        assertFalse(pantalla.hay("Esperando QR"))
        salir()
    }

    @Test
    fun siLaCamaraVuelveReintentarLaAbre() {
        abrir()
        pantalla.esperarTexto(AVISO)
        poner("0", CameraMetadata.LENS_FACING_BACK)
        pantalla.esperarTexto("Reintentar").performClick()
        pantalla.esperarTexto("Buscando el código…")
        esperarAbierta(CameraSelector.DEFAULT_BACK_CAMERA)
        assertFalse(pantalla.hay(AVISO))
        assertTrue(pantalla.hay("Esperando QR"))
    }

    @Test
    fun sinCamaraTraseraUsaLaFrontal() {
        poner("1", CameraMetadata.LENS_FACING_FRONT)
        abrir()
        esperarAbierta(CameraSelector.DEFAULT_FRONT_CAMERA)
        assertFalse(pantalla.hay(AVISO))
        assertTrue(pantalla.hay("Buscando el código…"))
    }

    @Test
    fun conLasDosUsaLaTrasera() {
        poner("0", CameraMetadata.LENS_FACING_BACK)
        poner("1", CameraMetadata.LENS_FACING_FRONT)
        abrir()
        esperarAbierta(CameraSelector.DEFAULT_BACK_CAMERA)
        assertFalse(abierta(CameraSelector.DEFAULT_FRONT_CAMERA))
    }

    @Test
    @androidx.annotation.OptIn(ExperimentalCameraProviderConfiguration::class)
    fun siCameraXNoArrancaAvisaYSePuedeSalir() {
        poner("0", CameraMetadata.LENS_FACING_BACK)
        ProcessCameraProvider.configureInstance(
            CameraXConfig.Builder.fromConfig(Camera2Config.defaultConfig())
                .setCameraFactoryProvider { _, _, _, _ -> error("la cámara no responde") }
                .setCameraProviderInitRetryPolicy(RetryPolicy.NEVER)
                .build()
        )
        abrir()
        pantalla.esperarTexto(AVISO)
        salir()
    }

    @Test
    @Config(shadows = [CamaraBloqueable::class])
    fun siElTelefonoLaBloqueaAvisaYReintentarLaAbre() {
        abrirBloqueada()
        pantalla.esperarTexto("Reintentar").performClick()
        pantalla.waitForIdle()
        bloqueada = false
        esperarAbierta(CameraSelector.DEFAULT_BACK_CAMERA)
        assertFalse(pantalla.hay(AVISO))
    }

    /** CameraX la vuelve a abrir sola al regresar a la app: el aviso no se queda puesto. */
    @Test
    @Config(shadows = [CamaraBloqueable::class])
    fun siSeDesbloqueaAlVolverElAvisoSeQuitaSolo() {
        abrirBloqueada()
        pantalla.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        bloqueada = false
        pantalla.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        esperarAbierta(CameraSelector.DEFAULT_BACK_CAMERA)
        assertFalse(pantalla.hay(AVISO))
        assertTrue(pantalla.hay("Esperando QR"))
    }

    /** Como un teléfono del trabajo que no deja usarla: da error al abrirla y no la suelta hasta que se desbloquea. */
    @Implements(CameraManager::class)
    class CamaraBloqueable : ShadowCameraManager() {
        override fun openCameraDeviceUserAsync(
            id: String, alCambiar: CameraDevice.StateCallback, hilo: Executor, usuario: Int, prioridad: Int
        ): CameraDevice = super.openCameraDeviceUserAsync(id, alCambiar, hilo, usuario, prioridad).also { camara ->
            if (bloqueada) hilo.execute {
                alCambiar.onError(camara, CameraDevice.StateCallback.ERROR_CAMERA_DISABLED)
                while (bloqueada) Thread.sleep(5)
            }
        }
    }

    private fun abrirBloqueada() {
        bloqueada = true
        poner("0", CameraMetadata.LENS_FACING_BACK)
        abrir()
        pantalla.esperarTexto(AVISO)
        assertFalse(pantalla.hay("Buscando"))
    }

    private fun abrir() = pantalla.setContent {
        SaasGymAppTheme { Surface { if (enElEscaner) TabQrAsistencia(appConfig = AppConfigResponse()) } }
    }

    private fun salir() {
        enElEscaner = false
        pantalla.waitForIdle()
        assertFalse(pantalla.hay("Registrar entrada"))
    }

    private fun poner(id: String, lado: Int) {
        val datos = ShadowCameraCharacteristics.newCameraCharacteristics()
        shadowOf(datos).apply {
            set(CameraCharacteristics.LENS_FACING, lado)
            set(CameraCharacteristics.SENSOR_ORIENTATION, 90)
            set(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL, CameraMetadata.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY)
            set(
                CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES,
                intArrayOf(CameraMetadata.REQUEST_AVAILABLE_CAPABILITIES_BACKWARD_COMPATIBLE)
            )
            set(
                CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP,
                StreamConfigurationMapBuilder.newBuilder()
                    .addOutputSize(ImageFormat.YUV_420_888, Size(1280, 720))
                    .addOutputSize(ImageFormat.PRIVATE, Size(1280, 720))
                    .build()
            )
        }
        shadowOf(camaras).addCamera(id, datos)
    }

    private fun abierta(cual: CameraSelector): Boolean {
        val proveedor = ProcessCameraProvider.getInstance(app)
        return proveedor.isDone && proveedor.get().getCameraInfo(cual).cameraState.value?.type == CameraState.Type.OPEN
    }

    private fun esperarAbierta(cual: CameraSelector) = pantalla.waitUntil(10_000) { pantalla.waitForIdle(); abierta(cual) }

    private companion object {
        const val AVISO = "No se pudo abrir la cámara"
        @Volatile var bloqueada = false
    }
}
