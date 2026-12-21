package com.saasgym.app.network

/**
 * Cuánto se espera a que la API despierte. En el plan gratis de Render la API se duerme y el
 * primer pedido espera a que arranque (hoy unos 3,5 minutos): el cliente aguanta 5.
 */
object EsperaServidor {
    /** Tiempo máximo de lectura de cualquier petición (la primera puede caer en el arranque en frío). */
    const val LECTURA_SEGUNDOS = 300L

    /** Segundos de espera en el login antes de explicar por qué tarda. */
    const val AVISO_DESPUES_DE_SEGUNDOS = 6L

    const val MENSAJE_ACTIVANDO = "El servidor se está activando, puede tardar hasta 4 minutos"
}
