package com.saasgym.app.ui.screen

import com.saasgym.app.network.ContactoSocioRequest

/**
 * HU-37: validación del formulario «Mis datos de contacto» con las mismas reglas que la API
 * (ValidacionCuenta), para avisar antes de enviar. La API vuelve a validar igual.
 */
internal const val MAXIMO_DIRECCION = 200

private val FORMATO_CORREO = Regex("""^[^\s@]+@[^\s@]+\.[^\s@]+$""")
private val FORMATO_TELEFONO = Regex("""[0-9+()\- ]{7,20}""")

internal sealed interface ResultadoContacto {
    data class Valido(val request: ContactoSocioRequest) : ResultadoContacto
    data class Invalido(val mensaje: String) : ResultadoContacto
}

internal fun validarContactoSocio(correo: String, telefono: String, direccion: String): ResultadoContacto {
    val correoNormalizado = correo.trim().lowercase()
    if (correoNormalizado.isEmpty() || correoNormalizado.length > 100 || !FORMATO_CORREO.matches(correoNormalizado)) {
        return ResultadoContacto.Invalido("Ingresa un correo electrónico válido.")
    }
    val telefonoNormalizado = telefono.trim().replace(Regex("""\s+"""), " ").ifEmpty { null }
    if (telefonoNormalizado != null &&
        (!FORMATO_TELEFONO.matches(telefonoNormalizado) || telefonoNormalizado.count(Char::isDigit) < 7)
    ) {
        return ResultadoContacto.Invalido("Ingresa un teléfono válido (mínimo 7 dígitos).")
    }
    val direccionNormalizada = direccion.trim().ifEmpty { null }
    if (direccionNormalizada != null && direccionNormalizada.length > MAXIMO_DIRECCION) {
        return ResultadoContacto.Invalido("La dirección admite hasta $MAXIMO_DIRECCION caracteres.")
    }
    return ResultadoContacto.Valido(ContactoSocioRequest(correoNormalizado, telefonoNormalizado, direccionNormalizada))
}

/** La API exige la contraseña actual para cambiar el correo; si no cambia, no se manda. */
internal fun conPasswordActual(
    contacto: ContactoSocioRequest,
    correoActual: String?,
    passwordActual: String
): ResultadoContacto = when {
    !cambiaElCorreo(correoActual, contacto.email) -> ResultadoContacto.Valido(contacto)
    passwordActual.isBlank() ->
        ResultadoContacto.Invalido("Escribe tu contraseña actual para cambiar el correo.")
    else -> ResultadoContacto.Valido(contacto.copy(passwordActual = passwordActual))
}

/** Cambiar el correo cierra las sesiones en la API: la app debe volver a pedir el inicio de sesión. */
internal fun cambiaElCorreo(correoActual: String?, correoNuevo: String): Boolean =
    !correoNuevo.equals(correoActual?.trim(), ignoreCase = true)
