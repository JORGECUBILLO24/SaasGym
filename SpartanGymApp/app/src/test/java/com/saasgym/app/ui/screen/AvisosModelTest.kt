package com.saasgym.app.ui.screen

import com.saasgym.app.network.NotificacionResponse
import org.junit.Assert.assertEquals
import org.junit.Test

class AvisosModelTest {

    @Test
    fun clasificaLosTiposDeAvisoDeLaApi() {
        assertEquals(CategoriaAviso.COMUNICADO, categoriaAviso("General"))
        assertEquals(CategoriaAviso.RUTINA, categoriaAviso("RUTINA"))
        assertEquals(CategoriaAviso.PAGO, categoriaAviso("pago"))
        assertEquals(CategoriaAviso.VENCIMIENTO, categoriaAviso("alerta"))
        assertEquals(CategoriaAviso.VENCIMIENTO, categoriaAviso("vencimiento"))
    }

    @Test
    fun cuentaComoNoLeidosLosAvisosQueNoTienenLeidaVerdadero() {
        val avisos = listOf(
            NotificacionResponse(id = "1", leida = false),
            NotificacionResponse(id = "2", leida = true),
            NotificacionResponse(id = "3", leida = null)
        )

        assertEquals(2, contarAvisosNoLeidos(avisos))
    }

    @Test
    fun formateaLaFechaIsoParaLaTarjeta() {
        assertEquals("3 dic 2026 · 11:33 p. m.", fechaVisibleAviso("2026-12-03T23:33:09.123"))
        assertEquals("Fecha no disponible", fechaVisibleAviso(null))
    }
}
