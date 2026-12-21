package com.saasgym.app.ui.screen

import com.saasgym.app.network.ContactoSocioRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** HU-37: el formulario valida como la API antes de enviar. Datos de prueba. */
class ContactoSocioTest {

    @Test
    fun normalizaCorreoTelefonoYDireccion() {
        val resultado = validarContactoSocio(" Ana@Ejemplo.com ", " +505  8888 1111 ", "  Del parque 2c al sur ")
        assertEquals(
            ResultadoContacto.Valido(ContactoSocioRequest("ana@ejemplo.com", "+505 8888 1111", "Del parque 2c al sur")),
            resultado
        )
    }

    @Test
    fun telefonoYDireccionVaciosSeEnvianComoNulos() {
        val resultado = validarContactoSocio("ana@ejemplo.com", "  ", "")
        assertEquals(ResultadoContacto.Valido(ContactoSocioRequest("ana@ejemplo.com", null, null)), resultado)
    }

    @Test
    fun rechazaCorreoTelefonoYDireccionInvalidos() {
        assertEquals(
            ResultadoContacto.Invalido("Ingresa un correo electrónico válido."),
            validarContactoSocio("ana@", "88881111", "")
        )
        assertEquals(
            ResultadoContacto.Invalido("Ingresa un teléfono válido (mínimo 7 dígitos)."),
            validarContactoSocio("ana@ejemplo.com", "8888-11", "")
        )
        assertTrue(validarContactoSocio("ana@ejemplo.com", "", "x".repeat(MAXIMO_DIRECCION + 1)) is ResultadoContacto.Invalido)
    }

    @Test
    fun laContrasenaSoloSeExigeYSeMandaSiCambiaElCorreo() {
        val contacto = ContactoSocioRequest("ana.nueva@ejemplo.com", "+505 8888 1111", null)
        assertEquals(
            ResultadoContacto.Invalido("Escribe tu contraseña actual para cambiar el correo."),
            conPasswordActual(contacto, "ana@ejemplo.com", "  ")
        )
        assertEquals(
            ResultadoContacto.Valido(contacto.copy(passwordActual = "ClaveDePrueba1!")),
            conPasswordActual(contacto, "ana@ejemplo.com", "ClaveDePrueba1!")
        )
        // Mismo correo: aunque haya algo escrito en el campo, no viaja.
        assertEquals(
            ResultadoContacto.Valido(contacto),
            conPasswordActual(contacto, "Ana.Nueva@Ejemplo.com", "ClaveDePrueba1!")
        )
    }

    @Test
    fun soloCambiarMayusculasNoEsCambiarDeCorreo() {
        assertFalse(cambiaElCorreo("Ana@Ejemplo.com", "ana@ejemplo.com"))
        assertTrue(cambiaElCorreo("ana@ejemplo.com", "ana.nueva@ejemplo.com"))
    }
}
