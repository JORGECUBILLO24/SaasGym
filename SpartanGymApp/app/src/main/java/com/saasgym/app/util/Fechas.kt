package com.saasgym.app.util

/**
 * Fechas de la API ("2026-12-14" o "2026-12-14T19:05:33.12") en texto para personas.
 *
 * Sin java.time a propósito: la app soporta minSdk 24 y java.time no existe en Android 7
 * (sin desugaring). Antes, en esos teléfonos todas las fechas salían "Sin fecha".
 */
private val MESES = listOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic")
private val FECHA = Regex("""^(\d{4})-(\d{2})-(\d{2})""")
private val HORA = Regex("""[T ](\d{2}):(\d{2})""")

/** "2026-12-14..." -> "14 dic 2026"; null si no es una fecha. */
fun fechaLegible(valor: String?): String? {
    val m = FECHA.find(valor?.trim().orEmpty()) ?: return null
    val (anio, mes, dia) = m.destructured
    val nombreMes = MESES.getOrNull(mes.toInt() - 1) ?: return null
    val numeroDia = dia.toInt().takeIf { it in 1..31 } ?: return null
    return "$numeroDia $nombreMes $anio"
}

/** "...T19:05:33" -> "7:05 p. m."; null si no trae hora. */
fun horaLegible(valor: String?): String? {
    val m = HORA.find(valor?.trim().orEmpty()) ?: return null
    val h = m.groupValues[1].toInt()
    val min = m.groupValues[2]
    if (h > 23) return null
    val h12 = when {
        h == 0 -> 12
        h > 12 -> h - 12
        else -> h
    }
    return "$h12:$min ${if (h < 12) "a. m." else "p. m."}"
}

/** "14 dic 2026 · 7:05 p. m." (o solo la fecha si no trae hora). */
fun fechaHoraLegible(valor: String?): String? {
    val fecha = fechaLegible(valor) ?: return null
    return horaLegible(valor)?.let { "$fecha · $it" } ?: fecha
}
