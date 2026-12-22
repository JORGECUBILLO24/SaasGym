package com.saasgym.app.ui.screen

/**
 * Posición de la rutina que el socio eligió. La lista cambia por detrás cuando responde la API: se
 * sigue la rutina, no el lugar que ocupaba. Sin elegir, la primera; -1 si ya no está.
 */
internal fun indiceDeRutina(ids: List<String>, elegida: String?): Int =
    if (elegida == null) 0 else ids.indexOf(elegida)

/**
 * Android puede restaurar la pantalla en la que se quedó aunque la sesión haya vencido mientras
 * tanto. Ahí nada cargaría ni subiría, y no habría aviso: hay que volver al inicio de sesión.
 *
 * Entrenar es la excepción: usa solo lo guardado en el celular, así que basta con que esos datos sigan
 * teniendo dueño ([hayCuenta]: la sesión venció, pero nadie la cerró ni el gimnasio se quedó sin servicio).
 */
internal fun quedoSinSesion(haySesion: Boolean, hayCuenta: Boolean, pantalla: String): Boolean = when (pantalla) {
    "inicio" -> false
    "entrenar", "sin_conexion" -> !haySesion && !hayCuenta
    else -> !haySesion
}

/** [sinConexion]: entró a entrenar desde el inicio de sesión, no desde su cuenta. */
internal fun alSalirDeEntrenar(haySesion: Boolean, sinConexion: Boolean): String = when {
    sinConexion -> "sin_conexion"
    haySesion -> "usuario"
    else -> "inicio"
}
