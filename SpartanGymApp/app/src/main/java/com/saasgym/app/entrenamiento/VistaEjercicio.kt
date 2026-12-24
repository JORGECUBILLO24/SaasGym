package com.saasgym.app.entrenamiento

import com.saasgym.app.datos.DatosEntrenamiento
import com.saasgym.app.datos.RegistroSeries
import com.saasgym.app.datos.SerieLocal
import com.saasgym.app.network.EjercicioRutinaResponse
import kotlin.math.roundToInt

/** Una fila de la lista de series: la guardada, o lo que se propone para la que falta. */
data class FilaSerie(val numero: Int, val serie: SerieLocal?, val propuesta: Propuesta)

data class VistaEjercicio(
    val filas: List<FilaSerie>,
    /** La que toca ahora; null si ya se hicieron todas. */
    val actual: FilaSerie?,
    /** Lo de la vez pasada en la fila que toca. */
    val vezPasada: Marca?,
    /** Lo que sugiere el entrenador, si es distinto. */
    val sugerida: Propuesta?
)

private val SOLO_CHECK = setOf("cardio", "movilidad", "estiramiento")

/** Se mira el tipo y no si trae repeticiones: la app del entrenador las manda siempre. */
val EjercicioRutinaResponse.anotaSeries: Boolean get() = tipoEjercicio?.trim()?.lowercase() !in SOLO_CHECK

val EjercicioRutinaResponse.sugerencia: Propuesta
    get() = Propuesta(
        pesoSugeridoKg?.let { (it * 100).roundToInt() }?.takeIf { it in 0..MAXIMO_CENTESIMAS },
        repeticiones?.takeIf { it in 1..MAXIMO_REPETICIONES }
    )

fun etiquetaPeso(equipo: String?): String = if (equipo.es("Mancuerna")) "Peso de una mancuerna" else "Peso"

private fun String?.es(otro: String) = this?.trim().equals(otro, ignoreCase = true)

/**
 * Las filas de un ejercicio: las guardadas, renumeradas sin huecos, y las que faltan para las que pide
 * la rutina o para [objetivo] si el socio agregó más. [borrador] es lo que ya cambió en una fila.
 */
fun vistaDe(ejercicio: EjercicioRutinaResponse, datos: DatosEntrenamiento, objetivo: Int?, borrador: (fila: Int) -> Propuesta?): VistaEjercicio {
    val hechas = datos.series.filter { it.ejercicioId == ejercicio.ejercicioId }
    val vezPasada = datos.vezPasada[ejercicio.ejercicioId].orEmpty()
    val total = maxOf(maxOf(ejercicio.series ?: 1, objetivo ?: 1).coerceIn(1, RegistroSeries.MAXIMO_SERIES), hechas.size)
    val filas = (1..total).map { numero ->
        val serie = hechas.getOrNull(numero - 1)
        FilaSerie(
            numero, serie, serie?.marca?.propuesta() ?: precarga(
                numero, borrador(numero), hechas.map { it.marca }, vezPasada, ejercicio.sugerencia, ejercicio.equipo.es("Peso corporal")
            )
        )
    }
    val actual = filas.firstOrNull { it.serie == null }
    val antes = vezPasada.getOrNull((actual ?: filas.last()).numero - 1) ?: vezPasada.lastOrNull()
    // La sugerencia solo se dice si alguna de las series que faltan no la dice ya.
    val sugerida = sugerenciaDistinta(ejercicio.sugerencia, antes)?.takeIf { s -> filas.any { it.serie == null && s.aportaSobre(it.propuesta) } }
    return VistaEjercicio(filas, actual, antes, sugerida)}

private fun Propuesta.aportaSobre(fila: Propuesta) =
    (pesoCentesimas != null && pesoCentesimas != fila.pesoCentesimas) || (repeticiones != null && repeticiones != fila.repeticiones)

/** Por dónde empezar: el primero sin completar esta semana o, si están todos, el primero. */
fun primerPendiente(ejercicios: List<EjercicioRutinaResponse>, hechos: Set<Long>): Long? =
    (ejercicios.firstOrNull { it.ejercicioId !in hechos } ?: ejercicios.firstOrNull())?.ejercicioId

fun textoPropuesta(propuesta: Propuesta, unidad: Unidad): String {
    val (peso, repeticiones) = propuesta
    return when {
        peso != null && repeticiones != null -> textoMarca(Marca(peso, repeticiones), unidad)
        peso != null -> pesoConUnidad(peso, unidad)
        repeticiones != null -> if (repeticiones == 1) "1 repetición" else "$repeticiones repeticiones"
        else -> "—"
    }
}

enum class EstadoSubida { TODO_SUBIDO, POR_SUBIR, SUBIENDO, FALLO }

/** [fallo]: ya se intentó y se está esperando para volver a probar. */
fun estadoSubida(porSubir: Int, detenidas: Int, corriendo: Boolean, fallo: Boolean): EstadoSubida = when {
    porSubir == 0 && detenidas == 0 -> EstadoSubida.TODO_SUBIDO
    porSubir > 0 && corriendo -> EstadoSubida.SUBIENDO
    detenidas > 0 || fallo -> EstadoSubida.FALLO
    else -> EstadoSubida.POR_SUBIR
}

fun textoEstadoSubida(estado: EstadoSubida, sinSubir: Int): String = when (estado) {
    EstadoSubida.TODO_SUBIDO -> "Todo subido"
    EstadoSubida.POR_SUBIR -> "Guardado en el celular · $sinSubir por subir"
    EstadoSubida.SUBIENDO -> "Subiendo…"
    EstadoSubida.FALLO -> "No se pudo subir · $sinSubir en el celular"
}
