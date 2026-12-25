package com.saasgym.app.network

// Modelos de /api/objetivo-fisico y de la vista del entrenador.

data class ObjetivoFisicoRequest(
    val alturaCm: Double,
    val pesoKg: Double,
    val edad: Int,
    /** MASCULINO o FEMENINO */
    val sexo: String,
    /** SEDENTARIA, LIGERA, MODERADA, INTENSA o MUY_INTENSA */
    val actividad: String,
    val brazoCm: Double? = null,
    val cinturaCm: Double? = null,
    /** BAJAR_PESO, GANAR_MUSCULO o CUERPO_ATLETICO */
    val objetivo: String,
    /** data URL de la foto; se analiza y se descarta en el servidor */
    val foto: String? = null
)

data class AnalisisFotoResponse(
    val observaciones: String? = null,
    val zonasPrioritarias: List<String>? = null
)

data class ObjetivoFisicoResponse(
    val id: String? = null,
    val fecha: String? = null,
    val objetivo: String? = null,
    val alturaCm: Double? = null,
    val pesoKg: Double? = null,
    val edad: Int? = null,
    val sexo: String? = null,
    val actividad: String? = null,
    val brazoCm: Double? = null,
    val cinturaCm: Double? = null,
    val imc: Double? = null,
    val categoriaImc: String? = null,
    val pesoSaludableMinKg: Double? = null,
    val pesoSaludableMaxKg: Double? = null,
    val indiceCinturaAltura: Double? = null,
    val riesgoCintura: String? = null,
    val grasaCorporalPct: Double? = null,
    /** RFM (cintura), FOTO (estimación de la IA) o IMC */
    val metodoGrasa: String? = null,
    val grasaFotoPct: Double? = null,
    val categoriaGrasa: String? = null,
    val masaMagraKg: Double? = null,
    val metabolismoBasalKcal: Int? = null,
    val gastoDiarioKcal: Int? = null,
    val caloriasObjetivoKcal: Int? = null,
    val proteinaG: Int? = null,
    val carbohidratosG: Int? = null,
    val grasasG: Int? = null,
    val conFoto: Boolean? = null,
    val analisisFoto: AnalisisFotoResponse? = null,
    val avisos: List<String>? = null,
    val descargo: String? = null
)

data class EstadoObjetivoResponse(
    val iaDisponible: Boolean? = null,
    val ultimo: ObjetivoFisicoResponse? = null,
    val rutinaAsignada: Boolean? = null,
    /** En lugar de `ultimo`, cuando con ese peso no corresponde ninguna meta. */
    val recomendacion: String? = null,
    /** False: el plan del socio no abre el análisis con foto. Null: la API todavía no lo manda. */
    val fotoIncluidaEnPlan: Boolean? = null
)

data class ObjetivoSocioEntrenadorResponse(
    val socioId: String? = null,
    val objetivo: ObjetivoFisicoResponse? = null,
    val rutinaAsignada: Boolean? = null,
    val fechaUltimaRutina: String? = null
)
