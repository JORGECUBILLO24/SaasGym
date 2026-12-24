package com.saasgym.app.entrenamiento

import com.saasgym.app.network.EjercicioRutinaResponse

/**
 * A qué renglón corresponde cada día en que se hizo un ejercicio, con la misma regla que la API: cada
 * renglón se cumple una vez, primero el programado para ese día; lo hecho otro día cubre el primero
 * que siga pendiente, de lunes a domingo.
 */
fun <T> repartir(renglones: List<T>, dia: (T) -> Int?, fechas: Collection<String>): Map<String, T> {
    val pendientes = renglones.sortedBy { dia(it) ?: 8 }.toMutableList()
    val enOrden = fechas.distinct().sorted()
    val reparto = linkedMapOf<String, T>()
    enOrden.forEach { fecha ->
        val i = pendientes.indexOfFirst { dia(it) == diaSemanaDe(fecha) }
        if (i >= 0) reparto[fecha] = pendientes.removeAt(i)
    }
    enOrden.filterNot { it in reparto }.forEach { fecha -> if (pendientes.isNotEmpty()) reparto[fecha] = pendientes.removeAt(0) }
    return reparto
}

/**
 * Cómo queda cada renglón de un mismo ejercicio con lo tocado en el celular ([checks]: fecha y si quedó
 * marcado) encima de lo que dijo la API.
 */
fun completadosConChecks(renglones: List<EjercicioRutinaResponse>, checks: Map<String, Boolean>): List<Boolean> {
    val hechos = renglones.map { it.completadoEstaSemana == true }.toMutableList()
    if (checks.isEmpty()) return hechos
    if (renglones.size == 1) return listOf(checks.values.any { it })

    fun deEseDia(fecha: String) = renglones.indexOfFirst { it.dia == diaSemanaDe(fecha) }
    val marcadas = checks.filterValues { it }.keys.sorted()
    checks.filterValues { !it }.keys.forEach { fecha -> deEseDia(fecha).let { if (it >= 0) hechos[it] = false } }
    marcadas.forEach { fecha -> deEseDia(fecha).let { if (it >= 0) hechos[it] = true } }
    marcadas.filter { deEseDia(it) < 0 }.forEach { _ ->
        renglones.indices.sortedBy { renglones[it].dia ?: 8 }.firstOrNull { !hechos[it] }?.let { hechos[it] = true }
    }
    return hechos
}
