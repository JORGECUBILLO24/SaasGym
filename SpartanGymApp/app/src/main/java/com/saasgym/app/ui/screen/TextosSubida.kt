package com.saasgym.app.ui.screen

private fun checks(n: Int) = if (n == 1) "1 check" else "$n checks"

internal fun textoPorSubir(porSubir: Int): String? =
    if (porSubir == 0) null else "Guardado en el celular · $porSubir por subir"

internal fun textoDetenidos(detenidos: Int, motivo: String?): String? =
    if (detenidos == 0) null
    else "No se pudo subir ${checks(detenidos)}." + motivo?.takeIf { it.isNotBlank() }?.let { " $it" }.orEmpty()

/** Se agrega a la pregunta de cerrar sesión: qué pasa con lo que todavía no sube. */
internal fun textoCierreConPendientes(sinSubir: Int): String? = when (sinSubir) {
    0 -> null
    1 -> "Tienes 1 check sin subir. Queda oculto en este celular y se sube cuando vuelvas a entrar con tu cuenta."
    else -> "Tienes $sinSubir checks sin subir. Quedan ocultos en este celular y se suben cuando vuelvas a entrar con tu cuenta."
}
