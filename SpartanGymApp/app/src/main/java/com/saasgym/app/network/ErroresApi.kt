package com.saasgym.app.network

import com.google.gson.Gson
import com.google.gson.JsonObject

/**
 * Pide a la API el formato de error RFC 9457. Sin este header la API responde texto plano.
 * application/json va primero: si problem+json tuviera más prioridad, Spring también
 * negociaría las respuestas exitosas como problem+json.
 */
const val ACCEPT_ERRORES = "application/json, application/problem+json;q=0.9, */*;q=0.8"

/**
 * Mensaje para mostrarle al usuario a partir del cuerpo de un error de la API.
 * Si es RFC 9457 devuelve `detail`; si es texto plano (API vieja), el texto tal cual;
 * si está vacío, null, para que la pantalla use su mensaje por defecto con el código.
 */
fun mensajeDeError(cuerpo: String?): String? {
    val texto = cuerpo?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    if (!texto.startsWith("{")) return texto
    return campo(texto, "detail") ?: texto
}

/** Solo el `detail` de un error de la API; null si respondió otra cosa (p. ej. la página web de un proxy). */
fun detalleDeError(cuerpo: String?): String? =
    cuerpo?.trim()?.takeIf { it.startsWith("{") }?.let { campo(it, "detail") }

/** El campo `codigo` de un error de la API («ACCESO_DENEGADO»…); null si no lo trae. */
fun codigoDeError(cuerpo: String?): String? =
    cuerpo?.trim()?.takeIf { it.startsWith("{") }?.let { campo(it, "codigo") }

// Gson().fromJson y no JsonParser.parseString: este último no existe en la Gson 2.8.5
// que trae converter-gson 2.9.0.
private fun campo(json: String, nombre: String): String? = runCatching {
    val valor = Gson().fromJson(json, JsonObject::class.java).get(nombre)
    if (valor == null || valor.isJsonNull) null else valor.asString
}.getOrNull()?.takeIf { it.isNotBlank() }
