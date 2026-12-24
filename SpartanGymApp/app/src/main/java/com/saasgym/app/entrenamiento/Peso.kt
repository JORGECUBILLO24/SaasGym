package com.saasgym.app.entrenamiento

/**
 * El peso se maneja siempre en centésimas de kilo, como entero: así se compara sin errores de
 * decimales. Las libras son solo la forma de verlo y de escribirlo.
 */
enum class Unidad(val simbolo: String, val hablada: String, internal val decimales: Int, internal val paso: Int) {
    /** Se trabaja en centésimas de kilo; cada toque son 2.5 kg. */
    KG("kg", "kilos", decimales = 2, paso = 250),

    /** Se trabaja en décimas de libra; cada toque son 5 lb. */
    LB("lb", "libras", decimales = 1, paso = 50);

    /** Lo que se ve en pantalla, sin decimales: centésimas de kilo o décimas de libra. */
    internal fun desdeCentesimas(centesimas: Int): Int =
        if (this == KG) centesimas else ((centesimas * 20_000_000L + LIBRA) / (2 * LIBRA)).toInt()

    internal fun aCentesimas(visible: Int): Int =
        if (this == KG) visible else ((visible * LIBRA + 5_000_000L) / 10_000_000L).toInt()

    internal val maximo: Int get() = if (this == KG) MAXIMO_CENTESIMAS else 22_046

    private companion object {
        /** 1 lb = 0.45359237 kg. */
        const val LIBRA = 45_359_237L
    }
}

/** Un peso de la API (kilos) en la unidad elegida; en libras, con un decimal. */
fun enUnidad(kg: Double, unidad: Unidad): Double =
    if (unidad == Unidad.KG) kg else Math.round(kg / 0.45359237 * 10) / 10.0

/** Lo escrito en la unidad elegida, en los kilos que espera la API. */
fun aKilos(valor: Double, unidad: Unidad): Double =
    if (unidad == Unidad.KG) valor else Math.round(valor * 0.45359237 * 100) / 100.0

/** Los topes que acepta la API: de 0 a 1000 kg y de 1 a 500 repeticiones. */
internal const val MAXIMO_CENTESIMAS = 100_000
internal const val MAXIMO_REPETICIONES = 500

/** Una serie hecha: lo que importa para la siguiente vez. */
data class Marca(val pesoCentesimas: Int, val repeticiones: Int)

fun textoPeso(centesimas: Int, unidad: Unidad): String {
    val visible = unidad.desdeCentesimas(centesimas)
    val escala = if (unidad == Unidad.KG) 100 else 10
    val decimales = (visible % escala).toString().padStart(unidad.decimales, '0').trimEnd('0')
    return "${visible / escala}" + if (decimales.isEmpty()) "" else ".$decimales"
}

/** "40 kg", o "Sin peso" si es 0. */
fun pesoConUnidad(centesimas: Int, unidad: Unidad): String =
    if (centesimas == 0) "Sin peso" else "${textoPeso(centesimas, unidad)} ${unidad.simbolo}"

fun textoMarca(marca: Marca, unidad: Unidad): String = "${pesoConUnidad(marca.pesoCentesimas, unidad)} × ${marca.repeticiones}"

/** Para TalkBack: "40 kilos por 10". */
fun marcaHablada(marca: Marca, unidad: Unidad): String = "${pesoHablado(marca.pesoCentesimas, unidad)} por ${marca.repeticiones}"

fun pesoHablado(centesimas: Int?, unidad: Unidad): String = when (centesimas) {
    null -> "sin definir"
    0 -> "sin peso"
    else -> "${textoPeso(centesimas, unidad)} ${unidad.hablada}"
}

/** Null si no es un peso válido: con punto o coma, y solo los decimales que se muestran. */
fun leerPeso(texto: String, unidad: Unidad): Int? {
    val partes = Regex("""(\d{1,4})(?:[.,](\d{1,${unidad.decimales}}))?""").matchEntire(texto.trim())?.groupValues ?: return null
    val visible = (partes[1] + partes[2].padEnd(unidad.decimales, '0')).toInt()
    return if (visible > unidad.maximo) null else unidad.aCentesimas(visible)
}

/**
 * Lo que se guarda después de escribir en el teclado. Si se ve igual que [anterior] no se convierte:
 * 40 kg son 88.2 lb en pantalla, y convertir ese número daría 40.01 kg.
 */
fun pesoEscrito(texto: String, unidad: Unidad, anterior: Int?): Int? {
    val nuevo = leerPeso(texto, unidad) ?: return null
    return if (anterior != null && unidad.desdeCentesimas(nuevo) == unidad.desdeCentesimas(anterior)) anterior else nuevo
}

/** Al siguiente múltiplo: 41 kg pasa a 42.5, y 88.2 lb pasa a 90. */
fun subirPeso(centesimas: Int?, unidad: Unidad): Int {
    val visible = unidad.desdeCentesimas(centesimas ?: 0)
    if (centesimas != null && visible >= unidad.maximo) return centesimas
    return unidad.aCentesimas(minOf((visible / unidad.paso + 1) * unidad.paso, unidad.maximo))
}

fun bajarPeso(centesimas: Int?, unidad: Unidad): Int {
    val visible = unidad.desdeCentesimas(centesimas ?: 0)
    return unidad.aCentesimas(maxOf((visible - 1).floorDiv(unidad.paso) * unidad.paso, 0))
}

fun leerRepeticiones(texto: String): Int? = texto.trim().toIntOrNull()?.takeIf { it in 1..MAXIMO_REPETICIONES }
fun subirRepeticiones(actual: Int?): Int = ((actual ?: 0) + 1).coerceIn(1, MAXIMO_REPETICIONES)
fun bajarRepeticiones(actual: Int?): Int = ((actual ?: 0) - 1).coerceIn(1, MAXIMO_REPETICIONES)
