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
    val siguiente: RecompensaSocioResponse? = null,
    /** Días sin ir este mes desde que empezó la racha; con faltasPermitidasMes se pierde. */
    val faltasMes: Int? = null,
    val faltasPermitidasMes: Int? = null,
    /** Días de asistencia que faltan para ganar la racha (se gana con una semana de ir). */
    val diasParaEncender: Int? = null,
    /** El mayor descuento ganado: se aplica al renovar, en recepción o por transferencia. */
    val descuentoVigente: RecompensaRachaResponse? = null
)

/** Precio con el descuento por racha, redondeado a centavos como lo cobra la API. */
fun precioConDescuento(precio: Double?, porcentaje: Int?): Double? {
    if (precio == null) return null
    if (porcentaje == null || porcentaje <= 0) return precio
    val descuento = Math.round(precio * porcentaje) / 100.0
    return Math.round((precio - descuento) * 100) / 100.0
}
