package com.saasgym.app.datos

/**
 * De quién son los datos guardados en el celular. Todo lo local se separa por gimnasio y usuario.
 * [gimnasio] es el id que viene en la sesión, no el código que escribe el socio: el código se puede
 * renombrar y lo pendiente quedaría sin dueño.
 */
data class Cuenta(val gimnasio: String, val usuarioId: String)
