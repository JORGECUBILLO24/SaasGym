package com.saasgym.app.ui.screen

import com.saasgym.app.datos.SinSubir

/** "2 series", "1 check" o "2 series y 1 check". */
private fun cuantos(series: Int, checks: Int): String = listOfNotNull(
    if (series == 0) null else if (series == 1) "1 serie" else "$series series",
    if (checks == 0) null else if (checks == 1) "1 check" else "$checks checks"
).joinToString(" y ")

internal fun textoPorSubir(porSubir: Int): String? =
    if (porSubir == 0) null else "Guardado en el celular · $porSubir por subir"

internal fun textoDetenidos(series: SinSubir, checks: SinSubir, motivo: String?): String? =
    if (series.detenidos + checks.detenidos == 0) null
    else "No se pudo subir ${cuantos(series.detenidos, checks.detenidos)}." + motivo?.takeIf { it.isNotBlank() }?.let { " $it" }.orEmpty()

/** Va en la pregunta de cerrar sesión: qué falta y qué pasa con eso. */
internal fun textoCierreConPendientes(series: Int, checks: Int): String? =
    if (series + checks == 0) null
    else "Tienes ${cuantos(series, checks)} sin subir. Si cierras igual, lo que falta queda oculto en este celular " +
        "y se sube cuando vuelvas a entrar con tu cuenta."
