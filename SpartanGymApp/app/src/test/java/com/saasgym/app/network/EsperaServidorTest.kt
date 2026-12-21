package com.saasgym.app.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EsperaServidorTest {

    @Test
    fun elClienteEsperaMasQueElArranqueEnFrio() {
        // El arranque en frío medido en producción es de ~209 s: la espera debe cubrirlo con margen.
        assertEquals(300L, EsperaServidor.LECTURA_SEGUNDOS)
        assertTrue(EsperaServidor.LECTURA_SEGUNDOS > 209)
    }

    @Test
    fun elAvisoDiceCuantoPuedeTardar() {
        assertEquals(
            "El servidor se está activando, puede tardar hasta 4 minutos",
            EsperaServidor.MENSAJE_ACTIVANDO
        )
        // 4 minutos = 240 s, por debajo de la espera real del cliente.
        assertTrue(240 < EsperaServidor.LECTURA_SEGUNDOS)
    }
}
