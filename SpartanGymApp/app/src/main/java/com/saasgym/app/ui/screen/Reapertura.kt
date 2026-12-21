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
 */
internal fun quedoSinSesion(haySesion: Boolean, pantalla: String): Boolean = !haySesion && pantalla != "inicio"
