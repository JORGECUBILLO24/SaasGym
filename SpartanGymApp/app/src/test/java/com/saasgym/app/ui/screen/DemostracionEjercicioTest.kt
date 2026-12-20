package com.saasgym.app.ui.screen

import com.saasgym.app.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DemostracionEjercicioTest {

    @Test
    fun rutaRelativaDeLaApi_seCompletaConLaUrlBase() {
        val esperado = BuildConfig.API_BASE_URL.trimEnd('/') + "/gifs/0025.gif"
        assertEquals(esperado, urlDeGif("/gifs/0025.gif"))
        assertEquals(esperado, urlDeGif("gifs/0025.gif"))
    }

    @Test
    fun lasImagenesFijasVienenDeLaApi() {
        assertEquals("https://api.gym.com/imagenes/fondo_login.webp", urlArchivoApi(IMAGEN_FONDO_LOGIN, "https://api.gym.com/"))
        assertEquals("https://api.gym.com/imagenes/logo-marca-sistema.webp", urlArchivoApi(IMAGEN_LOGO_SISTEMA, "https://api.gym.com"))
    }

    @Test
    fun urlAbsoluta_seRespeta_yVaciaEsNula() {
        assertEquals("https://cdn.ejemplo.com/a.gif", urlDeGif("https://cdn.ejemplo.com/a.gif"))
        assertNull(urlDeGif(null))
        assertNull(urlDeGif("  "))
    }

    @Test
    fun fuerza_muestraSeriesRepeticionesPesoYTiempo() {
        val datos = datosEjercicio("Fuerza", 4, 12, 20.0, 90, null)
        assertEquals(
            listOf(
                DatoEjercicio("4", "series"),
                DatoEjercicio("12", "repeticiones"),
                DatoEjercicio("20", "kg"),
                DatoEjercicio("1:30", "tiempo")
            ),
            datos
        )
    }

    @Test
    fun cardio_noMuestraSeries_ySoloLoQueExiste() {
        assertEquals(
            listOf(DatoEjercicio("20:00", "tiempo"), DatoEjercicio("45s", "descanso")),
            datosEjercicio("Cardio", 3, 10, null, 1200, 45)
        )
    }

    @Test
    fun ultimoPasoDeRelleno_seQuita() {
        assertEquals(
            listOf("Acuéstate en el banco.", "Baja la barra al pecho."),
            pasosUtiles(listOf("Acuéstate en el banco.", "Baja la barra al pecho.", "Repite hasta completar las repeticiones."))
        )
    }

    @Test
    fun pasosUtiles_conservaUnUnicoPasoYDescartaVacios() {
        assertEquals(listOf("Repite el movimiento."), pasosUtiles(listOf("Repite el movimiento.")))
        assertEquals(listOf("Sujeta la barra."), pasosUtiles(listOf("  ", "Sujeta la barra.")))
    }

    @Test
    fun ultimoPasoConInformacion_seConserva() {
        val pasos = listOf("Sujeta la mancuerna.", "Completa la cantidad de repeticiones y luego cambia de brazo.")
        assertEquals(pasos, pasosUtiles(pasos))
        val alterno = listOf("Sube la rodilla.", "Repite con la otra pierna.")
        assertEquals(alterno, pasosUtiles(alterno))
    }
}
