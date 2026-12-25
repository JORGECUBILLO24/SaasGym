package com.saasgym.app.network

/** Una clase del gimnasio en un día concreto. Se repite cada semana. */
data class SesionClaseResponse(
    val claseId: String? = null,
    /** «2026-12-28» */
    val fecha: String? = null,
    val nombre: String? = null,
    val descripcion: String? = null,
    val instructor: String? = null,
    val sucursal: String? = null,
    /** «18:00» */
    val hora: String? = null,
    val minutos: Int? = null,
    val cupo: Int? = null,
    val ocupados: Int? = null,
    val empezo: Boolean? = null,
    /** Mi lugar apartado; null si no tengo. */
    val miReserva: String? = null
)

data class ReservaClaseRequest(val fecha: String)
