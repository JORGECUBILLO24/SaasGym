package com.saasgym.app.entrenamiento

/**
 * El descanso entre series. Guarda la hora de fin y no una cuenta que baja: así, al volver a la app
 * después de un rato, el tiempo es correcto. Las horas son del reloj que no se mueve si el celular
 * cambia de hora (`SystemClock.elapsedRealtime`).
 */
data class Descanso(val fin: Long) {
    /** Segundos que faltan, hacia arriba: mientras falte algo no dice 0. */
    fun quedan(ahora: Long): Int = ((fin - ahora).coerceAtLeast(0) + 999).div(1000).toInt()

    fun termino(ahora: Long): Boolean = ahora >= fin

    fun mover(segundos: Int, ahora: Long) = Descanso(maxOf(fin, ahora) + segundos * 1000L)

    /**
     * Si acaba de terminar a la vista del socio. [antes] es la última vez que se miró, null si la
     * app estaba fuera de pantalla: ahí no se avisa, solo se ve que ya terminó.
     */
    fun terminoEntre(antes: Long?, ahora: Long): Boolean = antes != null && !termino(antes) && termino(ahora)

    companion object {
        /** El valor inicial de la app del entrenador. */
        private const val POR_DEFECTO = 60

        /** Null si la rutina pide 0 segundos: no hay descanso. */
        fun empezar(segundos: Int?, ahora: Long): Descanso? =
            (segundos ?: POR_DEFECTO).takeIf { it > 0 }?.let { Descanso(ahora + it * 1000L) }
    }
}

fun tiempoDescanso(segundos: Int): String = "${segundos / 60}:${(segundos % 60).toString().padStart(2, '0')}"
