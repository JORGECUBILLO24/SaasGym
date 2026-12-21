package com.saasgym.app.entrenamiento

/** Lo que aparece en los controles antes de guardar. Nulo es «falta ponerlo». */
data class Propuesta(val pesoCentesimas: Int?, val repeticiones: Int?) {
    /** Lista para guardar, o null si falta algo. */
    fun completa(): Marca? = if (pesoCentesimas == null || repeticiones == null) null else Marca(pesoCentesimas, repeticiones)
}

fun Marca.propuesta() = Propuesta(pesoCentesimas, repeticiones)

/**
 * Qué valor sale en la fila [fila] (desde 1). Gana el primero que exista: lo que el socio ya cambió
 * ahí, la misma serie de la vez pasada, la anterior de hoy, la última de aquella vez y lo que sugiere
 * la rutina. Sin peso por ningún lado, solo los ejercicios de peso corporal empiezan en 0.
 */
fun precarga(
    fila: Int, borrador: Propuesta?, hechasHoy: List<Marca>, vezPasada: List<Marca>, sugerida: Propuesta, pesoCorporal: Boolean
): Propuesta = borrador
    ?: vezPasada.getOrNull(fila - 1)?.propuesta()
    ?: hechasHoy.lastOrNull()?.propuesta()
    ?: vezPasada.lastOrNull()?.propuesta()
    ?: sugerida.copy(pesoCentesimas = sugerida.pesoCentesimas ?: if (pesoCorporal) 0 else null)

/** Lo que sugiere el entrenador, solo si trae algo distinto de lo que se hizo la vez pasada. */
fun sugerenciaDistinta(sugerida: Propuesta, vezPasada: Marca?): Propuesta? = sugerida.takeIf {
    (it.pesoCentesimas != null && it.pesoCentesimas != vezPasada?.pesoCentesimas) ||
        (it.repeticiones != null && it.repeticiones != vezPasada?.repeticiones)
}
