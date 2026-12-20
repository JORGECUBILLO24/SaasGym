package com.saasgym.app.network

// Modelos de /api/horario: el horario general del gimnasio y cómo queda cada día del calendario.
// Las horas vienen en 24 h («06:00»); la app las muestra con AM/PM.

data class HorarioGeneralResponse(
    /** LU, MA, MI, JU, VI, SA, DO */
    val diasSemana: List<String>? = null,
    val apertura: String? = null,
    val cierre: String? = null,
    /** «2026-12» */
    val meses: List<String>? = null
)

data class DiaHorarioResponse(
    val fecha: String? = null,
    /** ABIERTO, CERRADO o SIN_HORARIO */
    val estado: String? = null,
    val apertura: String? = null,
    val cierre: String? = null,
    val nota: String? = null,
    /** El admin le puso algo propio a ese día: cierre, otro horario o una nota. */
    val especial: Boolean? = null
)

data class HorarioResponse(
    val general: HorarioGeneralResponse? = null,
    val dias: List<DiaHorarioResponse>? = null
)
