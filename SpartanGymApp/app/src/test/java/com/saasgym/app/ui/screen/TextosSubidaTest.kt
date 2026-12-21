package com.saasgym.app.ui.screen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TextosSubidaTest {
    @Test
    fun soloAvisaSiFaltaAlgo() {
        assertNull(textoPorSubir(0))
        assertEquals("Guardado en el celular · 2 por subir", textoPorSubir(2))
        assertNull(textoDetenidos(0, null))
        assertEquals("No se pudo subir 1 check. Ese ejercicio no pertenece a esta rutina.",
            textoDetenidos(1, "Ese ejercicio no pertenece a esta rutina."))
        assertNull(textoCierreConPendientes(0))
        assertEquals("Tienes 3 checks sin subir. Quedan ocultos en este celular y se suben cuando vuelvas a entrar con tu cuenta.",
            textoCierreConPendientes(3))
    }
}
