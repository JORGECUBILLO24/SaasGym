package com.saasgym.app.network

// Modelos de /api/rachas: la racha de asistencia y las recompensas que define el admin.

data class RecompensaRachaResponse(
    val id: String? = null,
    val dias: Int? = null,
    val titulo: String? = null,
    val descripcion: String? = null,
    /** DESCUENTO, PREMIO o MENSAJE */
    val tipo: String? = null,
    val porcentaje: Int? = null,
    val activa: Boolean? = null
)

data class RecompensaSocioResponse(
    val recompensa: RecompensaRachaResponse? = null,
    val alcanzada: Boolean? = null,
    val diasFaltantes: Int? = null
)

data class MiRachaResponse(
    val racha: Int? = null,
    val fueHoy: Boolean? = null,
    val mejorRacha: Int? = null,
    /** APAGADA, ENCENDIDA, EPICA o LEGENDARIA */
    val nivel: String? = null,
    val recompensas: List<RecompensaSocioResponse>? = null,
    val siguiente: RecompensaSocioResponse? = null
)
