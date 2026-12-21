package com.saasgym.app.datos

import androidx.room.withTransaction
import com.saasgym.app.network.ResultadoSerie
import com.saasgym.app.network.SerieEnviada
import com.saasgym.app.network.SesionEnviada
import com.saasgym.app.network.SesionGuardada
import com.saasgym.app.network.SincronizarRequest
import com.saasgym.app.network.SincronizarResponse
import com.saasgym.app.network.codigoDeError
import com.saasgym.app.network.detalleDeError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.Response
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

/** Todo lo pendiente de la cuenta: primero las series y después los checks. Una subida a la vez. */
class SubidorPendientes(private val series: SubidorSeries, private val checks: SubidorChecks) {
    private val turno = Mutex()

    suspend fun subir(): ResultadoSubida = turno.withLock {
        val deSeries = series.subir()
        // Sin red o con la API saturada, los checks fallarían igual (y esperarían otra vez).
        if (deSeries == null) return@withLock ResultadoSubida.REINTENTAR
        val deChecks = checks.subir()
        if (deSeries == ResultadoSubida.LISTO) deChecks else ResultadoSubida.REINTENTAR
    }
}

/**
 * Sube las series pendientes de la cuenta con la sesión abierta. Repetir un envío no duplica: cada
 * serie lleva su id y su revisión. Como con los checks, cada envío lleva el token con el que empezó.
 */
class SubidorSeries(
    private val base: BaseLocal,
    private val sesionActual: () -> SesionGuardada?,
    private val cuentaActiva: () -> Cuenta?,
    private val reloj: () -> Long = System::currentTimeMillis,
    private val enviar: suspend (token: String, envio: SincronizarRequest) -> Response<SincronizarResponse>
) {
    /** Null si no hubo respuesta o la API pidió parar: no tiene sentido intentar nada más ahora. */
    suspend fun subir(): ResultadoSubida? {
        val token = sesionActual()?.token ?: return ResultadoSubida.LISTO
        val cuenta = cuentaActiva() ?: return ResultadoSubida.LISTO
        val intentadas = mutableSetOf<SerieLocal>()
        var resultado = ResultadoSubida.LISTO
        var cambiosDeId = 0

        while (sesionActual()?.token == token) {
            // Se vuelve a leer en cada vuelta: puede haber series nuevas, corregidas o con otro id.
            val sesiones = base.series().sesionesDe(cuenta.gimnasio, cuenta.usuarioId).associateBy { it.id }
            val lote = base.series().de(cuenta.gimnasio, cuenta.usuarioId)
                .filter { it.estado == SerieLocal.PENDIENTE && it !in intentadas && it.sesionId in sesiones }.take(MAXIMO_POR_ENVIO)
            if (lote.isEmpty()) break
            intentadas += lote

            val respuesta = try {
                enviar(token, envio(cuenta, lote, sesiones))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return null // sin red o respuesta ilegible
            }
            val cuerpo = if (respuesta.isSuccessful) null else runCatching { respuesta.errorBody()?.string() }.getOrNull()
            when (decidir(respuesta.code(), codigoDeError(cuerpo))) {
                Decision.SUBIDO -> {
                    val aplicado = aplicar(cuenta, lote, respuesta.body())
                    if (!aplicado.completo) resultado = ResultadoSubida.REINTENTAR
                    if (aplicado.cambioIds && ++cambiosDeId > MAXIMO_CAMBIOS_DE_ID) return ResultadoSubida.REINTENTAR
                }
                Decision.DETENER -> detener(cuenta, lote, detalleDeError(cuerpo) ?: "El servidor no lo aceptó (código ${respuesta.code()}).")
                Decision.MAS_TARDE -> { resultado = ResultadoSubida.REINTENTAR; break }
                Decision.CORTAR -> return null
                Decision.ESPERAR_SESION -> return ResultadoSubida.LISTO
            }
        }
        return resultado
    }

    private fun envio(cuenta: Cuenta, lote: List<SerieLocal>, sesiones: Map<String, SesionLocal>) = SincronizarRequest(
        socioId = cuenta.usuarioId,
        enviadoEn = utc(reloj()),
        sesiones = lote.groupBy { it.sesionId }.map { (id, series) ->
            val sesion = sesiones.getValue(id)
            SesionEnviada(id, sesion.rutinaId, utc(sesion.iniciadaEn), series.map {
                SerieEnviada(
                    it.id, it.ejercicioId, it.numero, BigDecimal.valueOf(it.pesoCentesimas.toLong(), 2), it.repeticiones,
                    utc(it.realizadaEn), it.revision, it.eliminada
                )
            })
        }
    )

    private class Aplicado(val completo: Boolean, val cambioIds: Boolean)

    private suspend fun aplicar(cuenta: Cuenta, lote: List<SerieLocal>, respuesta: SincronizarResponse?): Aplicado = base.withTransaction {
        val resultados = respuesta?.series.orEmpty().associateBy { it.id }
        val confirmadas = respuesta?.sesiones.orEmpty().filter { it.id != null }.associateBy { it.id }
        val sigueActiva = cuentaActiva() == cuenta
        var completo = true
        val sinId = mutableListOf<SerieLocal>()

        for (enviada in lote) {
            val resultado = resultados[enviada.id]
            // Si cambió mientras se enviaba, sigue pendiente con su valor nuevo.
            val actual = base.series().una(cuenta.gimnasio, cuenta.usuarioId, enviada.id) ?: continue
            val igual = actual == enviada
            when (resultado?.estado) {
                "GUARDADA", "YA_ESTABA" -> if (igual) guardarSubida(actual, sigueActiva)
                "DESACTUALIZADA" -> if (igual) {
                    val delServidor = actual.conLaDelServidor(resultado)
                    if (delServidor == null) completo = false else guardarSubida(delServidor, sigueActiva)
                }
                "RECHAZADA" -> when {
                    resultado.codigo == "ID_NO_DISPONIBLE" -> sinId += actual
                    !igual -> {}
                    // El socio la borró y la API nunca la tuvo: no queda nada que avisar.
                    actual.eliminada -> base.series().borrar(actual.id)
                    else -> base.series().guardar(
                        actual.copy(estado = SerieLocal.DETENIDA, motivo = resultado.mensaje ?: "El servidor no aceptó esta serie.")
                    )
                }
                else -> completo = false // no vino, o es un estado que esta versión no conoce
            }
        }
        generarOtrosIds(cuenta, sinId, confirmadas.keys)
        for (sesion in base.series().sesionesDe(cuenta.gimnasio, cuenta.usuarioId)) {
            val fecha = confirmadas[sesion.id]?.fecha
            if (fecha != null && fecha != sesion.fecha) base.series().guardar(sesion.copy(fecha = fecha))
        }
        base.confirmarAutomaticos(cuenta)
        if (!sigueActiva) base.series().borrarSesionesVacias()
        Aplicado(completo, cambioIds = sinId.isNotEmpty())
    }

    /** Ya cerró sesión: lo subido es un dato del socio que no debe quedar en el celular. */
    private suspend fun guardarSubida(serie: SerieLocal, sigueActiva: Boolean) {
        if (sigueActiva) base.series().guardar(serie.copy(estado = SerieLocal.SUBIDA)) else base.series().borrar(serie.id)
    }

    private fun SerieLocal.conLaDelServidor(resultado: ResultadoSerie): SerieLocal? {
        val servidor = resultado.serie ?: return null
        val borrada = servidor.eliminada == true
        return copy(
            numero = servidor.numero ?: numero,
            pesoCentesimas = servidor.pesoKg?.enCentesimas() ?: return null,
            repeticiones = servidor.repeticiones ?: return null,
            revision = servidor.revision ?: return null,
            eliminada = borrada,
            motivo = if (borrada) "Esta serie se borró en otro celular." else "Esta serie se cambió en otro celular."
        )
    }

    /**
     * El id ya lo usa otra persona. La serie estrena id, y también su sesión si la API no la confirmó
     * como de este socio: si la confirmó, cambiarla partiría el entrenamiento en dos.
     */
    private suspend fun generarOtrosIds(cuenta: Cuenta, series: List<SerieLocal>, confirmadas: Set<String?>) {
        for (serie in series) {
            base.series().borrar(serie.id)
            base.series().guardar(serie.copy(id = UUID.randomUUID().toString(), revision = 1))
        }
        for (vieja in series.map { it.sesionId }.distinct().filter { it !in confirmadas }) {
            val sesion = base.series().sesionesDe(cuenta.gimnasio, cuenta.usuarioId).firstOrNull { it.id == vieja } ?: continue
            val nueva = UUID.randomUUID().toString()
            base.series().guardar(sesion.copy(id = nueva))
            base.series().moverSeries(vieja, nueva)
            base.series().borrarSesion(vieja)
        }
    }

    private suspend fun detener(cuenta: Cuenta, lote: List<SerieLocal>, motivo: String) = base.withTransaction {
        lote.forEach { enviada ->
            if (base.series().una(cuenta.gimnasio, cuenta.usuarioId, enviada.id) == enviada) {
                base.series().guardar(enviada.copy(estado = SerieLocal.DETENIDA, motivo = motivo))
            }
        }
    }

    private companion object {
        /** El tope de la API. */
        const val MAXIMO_POR_ENVIO = 200
        const val MAXIMO_CAMBIOS_DE_ID = 3
    }
}

/**
 * Un completado que solo se pintó pasa a «subido» cuando sus series ya no esperan subir: la API ya
 * decidió si lo marca, y la próxima rutina que llegue lo reemplaza.
 */
internal suspend fun BaseLocal.confirmarAutomaticos(cuenta: Cuenta) {
    val automaticos = checks().de(cuenta.gimnasio, cuenta.usuarioId).filter { it.estado == CheckLocal.AUTOMATICO }
    if (automaticos.isEmpty()) return
    val esperan = conSeriesPendientes(cuenta)
    automaticos.filter { (it.rutinaId to it.ejercicioId) !in esperan }.forEach { checks().guardar(it.copy(estado = CheckLocal.SUBIDO)) }
}

/** Las rutinas y ejercicios que tienen series sin subir. */
internal suspend fun BaseLocal.conSeriesPendientes(cuenta: Cuenta): Set<Pair<String, Long>> {
    val rutinaDe = series().sesionesDe(cuenta.gimnasio, cuenta.usuarioId).associate { it.id to it.rutinaId }
    return series().de(cuenta.gimnasio, cuenta.usuarioId).filter { it.estado == SerieLocal.PENDIENTE }
        .mapNotNull { serie -> rutinaDe[serie.sesionId]?.let { it to serie.ejercicioId } }.toSet()
}

/** Instante en UTC, como lo espera la API. Sin java.time: la app admite Android 7. */
internal fun utc(instante: Long): String =
    SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.ROOT).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(instante))
