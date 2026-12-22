package com.saasgym.app.network

import java.math.BigDecimal

/** Lo pendiente de subir. [socioId] no decide nada: si no es quien tiene la sesión, la API rechaza todo. */
data class SincronizarRequest(
    val socioId: String,
    /** Hora del celular al enviar: con ella la API nota un reloj mal puesto. */
    val enviadoEn: String,
    val sesiones: List<SesionEnviada>
)

data class SesionEnviada(val id: String, val rutinaId: String, val iniciadaEn: String, val series: List<SerieEnviada>)

/** Crear, corregir y borrar son lo mismo: el mismo id con la revisión siguiente. */
data class SerieEnviada(
    val id: String,
    val ejercicioId: Long,
    val numero: Int,
    val pesoKg: BigDecimal,
    val repeticiones: Int,
    val realizadaEn: String,
    val revision: Int,
    val eliminada: Boolean
)

data class SincronizarResponse(
    /** Las que quedaron guardadas, con su día. */
    val sesiones: List<SesionConfirmada>? = null,
    val series: List<ResultadoSerie>? = null
)

data class SesionConfirmada(val id: String? = null, val fecha: String? = null)

data class ResultadoSerie(
    val id: String? = null,
    /** GUARDADA, YA_ESTABA, DESACTUALIZADA o RECHAZADA. */
    val estado: String? = null,
    val codigo: String? = null,
    val mensaje: String? = null,
    /** Con DESACTUALIZADA, la versión que tiene la API. */
    val serie: SerieDeLaApi? = null
)

data class SerieDeLaApi(
    val id: String? = null,
    val numero: Int? = null,
    val pesoKg: BigDecimal? = null,
    val repeticiones: Int? = null,
    val revision: Int? = null,
    val eliminada: Boolean? = null
)

/** La última vez de cada ejercicio de las rutinas del socio. (El récord también viene; aún no se usa.) */
data class ResumenEntrenamientosResponse(val ejercicios: List<ResumenEjercicio>? = null)

data class ResumenEjercicio(val ejercicioId: Long? = null, val ultimaSesion: SesionDeEjercicio? = null)

data class SesionDeEjercicio(val id: String? = null, val fecha: String? = null, val series: List<SerieDeLaApi>? = null)
