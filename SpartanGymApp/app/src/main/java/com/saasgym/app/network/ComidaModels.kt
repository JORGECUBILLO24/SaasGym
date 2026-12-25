package com.saasgym.app.network

// Modelos de /api/comidas. Campos anulables, como el resto de la app: Gson deja null lo que
// la API no mande y la pantalla decide cómo mostrarlo.

data class AnalizarComidaRequest(val foto: String)

/** Ingrediente que la IA vio en la foto. unidad: G o UNIDAD; fuente: USDA o ESTIMADO. */
data class IngredientePropuesto(
    val nombre: String? = null,
    val nombreIngles: String? = null,
    val unidad: String? = null,
    val cantidadEstimada: Double? = null,
    val gramosPorUnidad: Double? = null,
    val pregunta: String? = null,
    val kcal100g: Double? = null,
    val proteina100g: Double? = null,
    val carbohidratos100g: Double? = null,
    val grasas100g: Double? = null,
    val fuente: String? = null,
    val referencia: String? = null
)

data class PropuestaComidaResponse(
    val nombreSugerido: String? = null,
    val confianza: String? = null,
    val ingredientes: List<IngredientePropuesto>? = null,
    val analisisRestantesHoy: Int? = null
)

data class IngredienteRequest(
    val nombre: String,
    val nombreIngles: String?,
    val unidad: String,
    val cantidad: Double,
    val gramosPorUnidad: Double?,
    val kcal100g: Double?,
    val proteina100g: Double?,
    val carbohidratos100g: Double?,
    val grasas100g: Double?
)

data class RegistrarComidaRequest(
    val nombre: String,
    val pesada: Boolean,
    val conFoto: Boolean,
    val ingredientes: List<IngredienteRequest>,
    /** Día elegido en el calendario (yyyy-MM-dd): la comida se guarda en esa fecha. */
    val fecha: String? = null
)

/** Un día de la tira de días: calorías, cuántas comidas y % de la meta. */
data class DiaComidasResponse(
    val fecha: String? = null,
    val caloriasKcal: Int? = null,
    val comidas: Int? = null,
    val porcentaje: Int? = null
)

data class IngredienteComidaResponse(
    val nombre: String? = null,
    val cantidad: Double? = null,
    val unidad: String? = null,
    val gramos: Double? = null,
    val caloriasKcal: Double? = null,
    val proteinaG: Double? = null,
    val carbohidratosG: Double? = null,
    val grasasG: Double? = null,
    val fuente: String? = null,
    val referencia: String? = null
)

data class ComidaRegistradaResponse(
    val id: String? = null,
    val fecha: String? = null,
    val hora: String? = null,
    val nombre: String? = null,
    val pesada: Boolean? = null,
    val conFoto: Boolean? = null,
    val caloriasKcal: Int? = null,
    val proteinaG: Double? = null,
    val carbohidratosG: Double? = null,
    val grasasG: Double? = null,
    val aportePct: Int? = null,
    val ingredientes: List<IngredienteComidaResponse>? = null
)

data class ResumenDiaComidasResponse(
    val fecha: String? = null,
    val metaKcal: Int? = null,
    val consumidasKcal: Int? = null,
    val restantesKcal: Int? = null,
    val porcentaje: Int? = null,
    val excedenteKcal: Int? = null,
    val grasaExcedenteG: Double? = null,
    val objetivo: String? = null,
    val metaProteinaG: Int? = null,
    val metaCarbohidratosG: Int? = null,
    val metaGrasasG: Int? = null,
    val proteinaG: Double? = null,
    val carbohidratosG: Double? = null,
    val grasasG: Double? = null,
    val iaDisponible: Boolean? = null,
    val analisisRestantesHoy: Int? = null,
    val comidas: List<ComidaRegistradaResponse>? = null,
    val descargo: String? = null,
    /** False: el plan del socio no abre Comidas. Null: la API todavía no lo manda. */
    val incluidaEnPlan: Boolean? = null
)
