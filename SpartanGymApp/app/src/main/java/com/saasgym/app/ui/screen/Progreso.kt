package com.saasgym.app.ui.screen

import com.saasgym.app.entrenamiento.enUnidad
import com.saasgym.app.entrenamiento.Unidad
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saasgym.app.network.AsistenciaHistorialResponse
import com.saasgym.app.network.ControlBiometricoResponse
import com.saasgym.app.network.DiaComidasResponse
import com.saasgym.app.network.ObjetivoFisicoResponse
import com.saasgym.app.network.RetrofitClient
import com.saasgym.app.ui.theme.FuenteTitulo
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Semanas que archiva la pantalla (8 = la actual y las 7 anteriores; el servidor permite hasta 62 días). */
internal const val SEMANAS_ARCHIVO = 8

// ─── Cálculos (funciones puras: se prueban sin dispositivo) ─────────────────

/** Un día "en meta": comió entre el 80 % y el 105 % de su meta. Más es "pasado"; menos, "bajo". */
internal enum class EstadoDia { SIN_REGISTRO, BAJO, EN_META, PASADO }

internal fun estadoDia(d: DiaComidasResponse?): EstadoDia {
    if (d == null || (d.comidas ?: 0) == 0) return EstadoDia.SIN_REGISTRO
    val pct = d.porcentaje ?: return EstadoDia.EN_META
    return when {
        pct > 105 -> EstadoDia.PASADO
        pct >= 80 -> EstadoDia.EN_META
        else -> EstadoDia.BAJO
    }
}

internal data class SemanaResumen(
    val lunes: String,
    val diasRegistrados: Int,
    val diasEnMeta: Int,
    val diasPasados: Int,
    /** Promedio de kcal de los días con comidas; null si no registró ninguno. */
    val kcalPromedio: Int?,
    /** Último peso registrado en esa semana; null si no hubo. */
    val pesoCierre: Double?,
    /** Días distintos que entró al gimnasio esa semana. */
    val visitas: Int,
    val estados: List<EstadoDia>
)

/** Día ("2026-12-19") de una fecha de la API ("2026-12-19T20:15:22"). */
internal fun diaDe(fecha: String?): String? =
    fecha?.trim()?.takeIf { Regex("""^\d{4}-\d{2}-\d{2}""").containsMatchIn(it) }?.take(10)

/** Días en que el socio entró al gimnasio (solo entradas permitidas; un rechazo no es una visita). */
internal fun diasConAsistencia(asistencias: List<AsistenciaHistorialResponse>): Set<String> =
    asistencias.filter { it.estado == null || it.estado.equals("Permitido", ignoreCase = true) }
        .mapNotNull { diaDe(it.fechaHora) }.toSet()

/** Faltas que tolera la racha en un mes y días de ir para ganarla: las mismas reglas que la API. */
internal const val FALTAS_PERMITIDAS_MES = 3
internal const val DIAS_PARA_ENCENDER = 7

/**
 * Racha como la calcula la API, para cuando no responde: cuenta los días que fue desde que
 * empezó, se gana con una semana de ir y se pierde con la tercera falta dentro del mismo mes.
 * Las faltas vuelven a cero al empezar el mes; hoy no es falta hasta que termina.
 */
internal fun rachaAsistencia(dias: Set<String>, hoy: String): Int {
    val primero = dias.filter { it <= hoy }.minOrNull() ?: return 0
    var asistidos = 0
    var faltas = 0
    var mes = primero.take(7)
    var dia = primero
    while (dia <= hoy) {
        if (dia.take(7) != mes) {
            mes = dia.take(7)
            faltas = 0
        }
        if (dia in dias) {
            asistidos++
        } else if (dia != hoy && asistidos > 0) {
            faltas++
            if (faltas >= FALTAS_PERMITIDAS_MES) {
                asistidos = 0
                faltas = 0
            }
        }
        dia = sumarDias(dia, 1)
    }
    return if (asistidos >= DIAS_PARA_ENCENDER) asistidos else 0
}

/** Visitas por semana que pide su nivel de actividad (lo que eligió en Mi objetivo). */
internal fun metaSemanal(actividad: String?): Int = when (actividad) {
    "SEDENTARIA" -> 2
    "LIGERA" -> 2
    "MODERADA" -> 3
    "INTENSA" -> 5
    "MUY_INTENSA" -> 6
    else -> 3
}

/** Semanas de lunes a domingo, de la más reciente a la más antigua: comidas, peso y visitas. */
internal fun resumenSemanas(
    dias: Map<String, DiaComidasResponse>,
    pesos: List<ControlBiometricoResponse>,
    hoy: String,
    semanas: Int = SEMANAS_ARCHIVO,
    asistencia: Set<String> = emptySet()
): List<SemanaResumen> {
    val lunesActual = lunesDe(hoy)
    return (0 until semanas).map { i ->
        val lunes = sumarDias(lunesActual, -7 * i)
        val semana = (0..6).map { sumarDias(lunes, it) }
        val conComida = semana.mapNotNull { dias[it] }.filter { (it.comidas ?: 0) > 0 }
        val estados = semana.map { if (it > hoy) EstadoDia.SIN_REGISTRO else estadoDia(dias[it]) }
        val peso = pesos.filter { diaDe(it.fechaRegistro)?.let { d -> d >= lunes && d <= semana.last() } == true && it.pesoKg != null }
            .maxByOrNull { it.fechaRegistro.orEmpty() }?.pesoKg
        SemanaResumen(
            lunes = lunes,
            diasRegistrados = conComida.size,
            diasEnMeta = estados.count { it == EstadoDia.EN_META },
            diasPasados = estados.count { it == EstadoDia.PASADO },
            kcalPromedio = conComida.takeIf { it.isNotEmpty() }?.map { it.caloriasKcal ?: 0 }?.average()?.roundToInt(),
            pesoCierre = peso,
            visitas = semana.count { it in asistencia },
            estados = estados
        )
    }
}

/** La semana actual siempre; las anteriores solo si tienen algo (las vacías son ruido). */
internal fun semanasVisibles(semanas: List<SemanaResumen>, hoy: String): List<SemanaResumen> =
    semanas.filter { it.lunes == lunesDe(hoy) || it.diasRegistrados > 0 || it.pesoCierre != null || it.visitas > 0 }

/** Un dato comparado entre la primera y la última evaluación de Mi objetivo. */
internal data class Comparacion(val nombre: String, val antes: Double, val ahora: Double, val unidad: String, val favorable: Boolean?)

/**
 * Antes y ahora: peso, grasa y masa magra. Bajar grasa y subir masa magra siempre es bueno;
 * el peso depende del objetivo (bajar de peso: bajar; ganar músculo: subir; atlético: neutral).
 */
internal fun comparar(primero: ObjetivoFisicoResponse, ultimo: ObjetivoFisicoResponse, unidad: Unidad = Unidad.KG): List<Comparacion> {
    fun signo(delta: Double, mejorSiBaja: Boolean?): Boolean? =
        if (abs(delta) < 0.05 || mejorSiBaja == null) null else (delta < 0) == mejorSiBaja
    val pesoAntes = primero.pesoKg ?: 0.0
    val pesoAhora = ultimo.pesoKg ?: 0.0
    val pesoMejorSiBaja = when (ultimo.objetivo) { "BAJAR_PESO" -> true; "GANAR_MUSCULO" -> false; else -> null }
    val grasaAntes = primero.grasaCorporalPct ?: 0.0
    val grasaAhora = ultimo.grasaCorporalPct ?: 0.0
    val magraAntes = primero.masaMagraKg ?: 0.0
    val magraAhora = ultimo.masaMagraKg ?: 0.0
    return listOf(
        Comparacion("Peso", enUnidad(pesoAntes, unidad), enUnidad(pesoAhora, unidad), unidad.simbolo, signo(pesoAhora - pesoAntes, pesoMejorSiBaja)),
        Comparacion("Grasa", grasaAntes, grasaAhora, "%", signo(grasaAhora - grasaAntes, true)),
        Comparacion("Masa magra", enUnidad(magraAntes, unidad), enUnidad(magraAhora, unidad), unidad.simbolo, signo(magraAhora - magraAntes, false))
    )
}

// ─── Pantalla ───────────────────────────────────────────────────────────────

/**
 * Progreso: no repite lo que ya se registra en otros lados (peso y medidas van en Mi
 * objetivo, comidas en Comidas). Junta todo para ver cómo vas: antes y ahora, la racha de
 * días yendo al gimnasio, la asistencia por semana y el archivo por semanas, días y fotos.
 */
@Composable
internal fun ProgresoSocio(
    progreso: List<ControlBiometricoResponse>,
    socioId: String,
    recarga: Int = 0,
    esperando: Boolean = false,
    onAbrirDia: (String) -> Unit,
    onIrAObjetivo: () -> Unit,
    onVolver: () -> Unit
) {
    val hoy = remember { hoyIso() }
    var objetivos by remember { mutableStateOf<List<ObjetivoFisicoResponse>>(emptyList()) }
    var dias by remember { mutableStateOf<Map<String, DiaComidasResponse>>(emptyMap()) }
    var asistencia by remember { mutableStateOf<Set<String>>(emptySet()) }
    var miRacha by remember { mutableStateOf<com.saasgym.app.network.MiRachaResponse?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    /** Sin esto, la racha y el archivo dirían ceros que nadie confirmó. */
    var cargado by remember { mutableStateOf(false) }
    var pidiendo by remember { mutableStateOf(true) }
    var pestana by rememberSaveable { mutableStateOf(0) }

    LaunchedEffect(recarga, esperando) {
        if (esperando) return@LaunchedEffect
        error = null
        pidiendo = true
        try {
            val desde = sumarDias(lunesDe(hoy), -7 * (SEMANAS_ARCHIVO - 1))
            val o = RetrofitClient.apiService.historialObjetivoFisico()
            if (o.isSuccessful) objetivos = o.body().orEmpty()
            val d = RetrofitClient.apiService.diasDeComidas(desde, hoy)
            if (d.isSuccessful) dias = d.body().orEmpty().mapNotNull { dia -> dia.fecha?.let { it to dia } }.toMap()
            val a = RetrofitClient.apiService.obtenerAsistenciasSocio(socioId)
            if (a.isSuccessful) asistencia = diasConAsistencia(a.body().orEmpty())
            // La racha y sus recompensas las calcula el servidor; si falla, se calcula aquí.
            runCatching { RetrofitClient.apiService.miRacha() }.getOrNull()?.takeIf { it.isSuccessful }?.body()?.let { miRacha = it }
            val fallo = listOf(o, d, a).firstOrNull { !it.isSuccessful }
            if (fallo != null) error = motivoFallo(fallo.code()) else cargado = true
        } catch (_: Exception) {
            error = motivoFallo(null)
        }
        pidiendo = false
    }

    val ordenados = objetivos.sortedBy { it.fecha.orEmpty() }
    val semanas = remember(dias, progreso, asistencia) { resumenSemanas(dias, progreso, hoy, asistencia = asistencia) }
    val meta = metaSemanal(ordenados.lastOrNull()?.actividad)

    Column(Modifier.padding(horizontal = 20.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        BotonVolver(onVolver)
        SeccionHeader("Progreso", "Cómo vas desde que empezaste")
        error?.let { Mensaje("No se pudo cargar todo tu progreso. $it", esError = true) }
        if (!cargado) {
            Text(if (pidiendo || esperando) CARGANDO else "—", color = PaletaMovil.TextoSecundario, fontSize = 14.sp)
            return@Column
        }

        val racha = miRacha?.racha ?: rachaAsistencia(asistencia, hoy)
        val fueHoy = miRacha?.fueHoy ?: (hoy in asistencia)
        Entrada(0) {
            RachaDestacada(racha, fueHoy, miRacha?.mejorRacha, miRacha?.faltasMes,
                miRacha?.faltasPermitidasMes, miRacha?.diasParaEncender)
        }
        miRacha?.recompensas?.takeIf { it.isNotEmpty() }?.let { lista -> Entrada(1) { RecompensasRacha(racha, lista, miRacha?.siguiente) } }
        Entrada(2) { CalendarioAsistencia(asistencia, hoy, meta, semanas.firstOrNull()?.visitas ?: 0, racha) }
        Entrada(3) { AntesYAhora(ordenados, onIrAObjetivo) }

        Text("ARCHIVO", color = PaletaMovil.TextoSecundario, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pildora("Semanas", pestana == 0) { pestana = 0 }
            Pildora("Días", pestana == 1) { pestana = 1 }
            Pildora("Fotos (${objetivos.count { it.conFoto == true }})", pestana == 2) { pestana = 2 }
        }
        AnimatedContent(
            targetState = pestana,
            transitionSpec = {
                val adelante = targetState > initialState
                (slideInHorizontally(tween(280)) { if (adelante) it / 4 else -it / 4 } + fadeIn(tween(280))) togetherWith
                    (slideOutHorizontally(tween(220)) { if (adelante) -it / 4 else it / 4 } + fadeOut(tween(180)))
            },
            label = "archivo"
        ) { vista ->
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when (vista) {
                    0 -> {
                        val visibles = semanasVisibles(semanas, hoy)
                        visibles.forEachIndexed { i, s -> Entrada(i) { FilaSemana(s, hoy) } }
                        val vacias = semanas.size - visibles.size
                        if (vacias > 0) {
                            Text("${if (vacias == 1) "1 semana anterior" else "$vacias semanas anteriores"} sin registros",
                                color = PaletaMovil.TextoSecundario, fontSize = 13.sp, modifier = Modifier.padding(start = 4.dp))
                        }
                    }
                    1 -> ArchivoDias(dias, progreso, asistencia, hoy, onAbrirDia)
                    else -> ArchivoFotos(objetivos)
                }
            }
        }
    }
}

// ─── Antes y ahora (reemplaza "Registrar peso": eso ya se hace en Mi objetivo) ──

@Composable
private fun AntesYAhora(ordenados: List<ObjetivoFisicoResponse>, onIrAObjetivo: () -> Unit) {
    val primero = ordenados.firstOrNull()
    val ultimo = ordenados.lastOrNull()
    Tarjeta {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Antes y ahora", color = PaletaMovil.Texto, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (primero != null && ordenados.size > 1) {
                Text("Desde ${com.saasgym.app.util.fechaLegible(primero.fecha) ?: "tu 1.ª evaluación"}",
                    color = PaletaMovil.TextoSecundario, fontSize = 12.sp)
            }
        }
        when {
            primero == null || ultimo == null -> Text("Registra tu objetivo para tener tu punto de partida.", color = PaletaMovil.TextoSuave, fontSize = 15.sp)
            ordenados.size == 1 -> {
                Text("Tu punto de partida: ${pesoEn(primero.pesoKg, unidadDelSocio())} · grasa ${numeroCorto(primero.grasaCorporalPct)} %",
                    color = PaletaMovil.TextoSuave, fontSize = 15.sp)
                Text("Actualiza tu objetivo más adelante para ver cuánto cambiaste.", color = PaletaMovil.TextoSecundario, fontSize = 13.sp)
            }
            else -> comparar(primero, ultimo, unidadDelSocio()).forEach { FilaComparacion(it) }
        }
        Surface(onClick = onIrAObjetivo, color = Color.Transparent, shape = RoundedCornerShape(8.dp)) {
            Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Flag, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Actualizar peso y medidas en Mi objetivo", color = MaterialTheme.colorScheme.primary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun FilaComparacion(c: Comparacion) {
    val delta = c.ahora - c.antes
    val color = when (c.favorable) { true -> PaletaMovil.Verde; false -> PaletaMovil.Error; null -> PaletaMovil.TextoSuave }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(c.nombre, color = PaletaMovil.TextoSecundario, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Text("${numeroCorto(c.antes)} → ", color = PaletaMovil.TextoSecundario, fontSize = 15.sp)
        Text("${numeroCorto(c.ahora)} ${c.unidad}", color = PaletaMovil.Texto, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(10.dp))
        EstadoSuave("${if (delta > 0) "+" else ""}${String.format(Locale.ROOT, "%.1f", delta)}", color)
    }
}

// ─── Archivo ────────────────────────────────────────────────────────────────

/** 7 puntos (lunes a domingo): verde en meta, rojo pasado, ámbar bajo, gris sin registro. */
@Composable
private fun PuntosSemana(estados: List<EstadoDia>) {
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        estados.forEach { e -> Box(Modifier.size(10.dp).clip(CircleShape).background(colorEstado(e))) }
    }
}

@Composable @ReadOnlyComposable
internal fun colorEstado(e: EstadoDia): Color = when (e) {
    EstadoDia.EN_META -> PaletaMovil.Verde
    EstadoDia.PASADO -> PaletaMovil.Error
    EstadoDia.BAJO -> PaletaMovil.Ambar
    EstadoDia.SIN_REGISTRO -> PaletaMovil.Borde
}

@Composable
private fun FilaSemana(s: SemanaResumen, hoy: String) {
    val esActual = s.lunes == lunesDe(hoy)
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = PaletaMovil.TarjetaOscura,
        border = BorderStroke(1.dp, if (esActual) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f) else PaletaMovil.Borde)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CuadroFecha(s.lunes, resaltado = esActual)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (esActual) "Esta semana" else rangoSemana(s.lunes), color = PaletaMovil.Texto, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text(
                        listOfNotNull(
                            "${s.visitas} ${if (s.visitas == 1) "visita" else "visitas"} al gym",
                            s.kcalPromedio?.let { "$it kcal/día" }
                        ).joinToString(" · "),
                        color = PaletaMovil.TextoSecundario, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                s.pesoCierre?.let { Text(pesoEn(it, unidadDelSocio()), color = PaletaMovil.Texto, fontSize = 15.sp, fontWeight = FontWeight.Bold) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                PuntosSemana(s.estados)
                Spacer(Modifier.weight(1f))
                if (s.diasRegistrados > 0) {
                    Text("${s.diasEnMeta} en meta" + if (s.diasPasados > 0) " · ${s.diasPasados} pasado${if (s.diasPasados > 1) "s" else ""}" else "",
                        color = PaletaMovil.TextoSuave, fontSize = 13.sp)
                }
            }
        }
    }
}

/** Los días con algo registrado (comidas, peso o visita al gym), del más reciente al más antiguo. */
@Composable
private fun ArchivoDias(
    dias: Map<String, DiaComidasResponse>,
    progreso: List<ControlBiometricoResponse>,
    asistencia: Set<String>,
    hoy: String,
    onAbrirDia: (String) -> Unit
) {
    val pesosPorDia = progreso.filter { it.pesoKg != null }.groupBy { diaDe(it.fechaRegistro) }
        .mapValues { (_, l) -> l.maxByOrNull { it.fechaRegistro.orEmpty() }?.pesoKg }
    val conDatos = (dias.filterValues { (it.comidas ?: 0) > 0 }.keys + pesosPorDia.keys.filterNotNull() + asistencia)
        .filter { it <= hoy && it >= sumarDias(hoy, -DIAS_ATRAS_PERMITIDOS) }.distinct().sortedDescending()
    if (conDatos.isEmpty()) {
        Tarjeta { Text("Aún no hay días registrados. Tus comidas y tus entradas al gym aparecerán aquí.", color = PaletaMovil.TextoSuave, fontSize = 15.sp) }
        return
    }
    conDatos.forEachIndexed { i, iso ->
        val d = dias[iso]
        Entrada(i) {
            Surface(onClick = { onAbrirDia(iso) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
                color = PaletaMovil.TarjetaOscura, border = BorderStroke(1.dp, PaletaMovil.Borde)) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    CuadroFecha(iso, resaltado = iso == hoy)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(tituloFecha(iso, hoy), color = PaletaMovil.Texto, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (iso in asistencia) EstadoSuave("Fuiste al gym", PaletaMovil.Verde)
                        if ((d?.comidas ?: 0) > 0) {
                            Text("${d?.caloriasKcal ?: 0} kcal · ${d?.comidas} ${if (d?.comidas == 1) "comida" else "comidas"}" +
                                (d?.porcentaje?.let { " · $it %" } ?: ""), color = PaletaMovil.TextoSuave, fontSize = 13.sp)
                            BarraAnimada((d?.porcentaje ?: 0) / 100f, alto = 6.dp)
                        }
                        pesosPorDia[iso]?.let { Text("Peso: ${pesoEn(it, unidadDelSocio())}", color = PaletaMovil.TextoSecundario, fontSize = 13.sp) }
                    }
                    Spacer(Modifier.width(8.dp))
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Ver comidas del día", tint = PaletaMovil.TextoSecundario)
                }
            }
        }
    }
}

/** Cada evaluación de Mi objetivo (con o sin foto), como una ficha del archivo. */
@Composable
private fun ArchivoFotos(objetivos: List<ObjetivoFisicoResponse>) {
    val ordenados = objetivos.sortedByDescending { it.fecha.orEmpty() }
    if (ordenados.isEmpty()) {
        Tarjeta { Text("Cuando registres tu objetivo con foto, cada análisis queda archivado aquí.", color = PaletaMovil.TextoSuave, fontSize = 15.sp) }
        return
    }
    GrupoPlegable(null, ordenados.mapIndexed { i, o ->
        @Composable {
            FilaPlegable(
                titulo = (diaDe(o.fecha)?.let { tituloFecha(it).substringAfter("· ").replaceFirstChar { c -> c.uppercase() } } ?: "Sin fecha") +
                    (com.saasgym.app.util.horaLegible(o.fecha)?.let { " · $it" } ?: ""),
                resumen = "${nombreObjetivo(o.objetivo)} · ${pesoEn(o.pesoKg, unidadDelSocio())} · grasa ${numeroCorto(o.grasaCorporalPct)} %",
                icono = if (o.conFoto == true) Icons.Rounded.CameraAlt else Icons.Rounded.Restaurant,
                abiertoAlInicio = i == 0
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    o.categoriaImc?.let { EstadoSuave(it, colorImc(it)) }
                    if (o.conFoto == true) EstadoSuave("Con foto", MaterialTheme.colorScheme.primary)
                }
                FilaDato("Peso", pesoEn(o.pesoKg, unidadDelSocio()))
                FilaDato("IMC", numeroCorto(o.imc))
                FilaDato("Grasa", "${numeroCorto(o.grasaCorporalPct)} % · ${o.categoriaGrasa ?: ""}")
                FilaDato("Masa magra", pesoEn(o.masaMagraKg, unidadDelSocio()))
                metaVisible(o)?.let {
                    FilaDato("Meta", "${kcalAprox(it.kcal).conMayuscula()} al día")
                    Text(AVISO_ESTIMACION, color = PaletaMovil.Texto, fontSize = 14.sp, lineHeight = 20.sp)
                }
                o.analisisFoto?.zonasPrioritarias?.takeIf { it.isNotEmpty() }?.let {
                    Text("Priorizar: ${it.joinToString(", ")}", color = MaterialTheme.colorScheme.primary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
                o.analisisFoto?.observaciones?.takeIf { it.isNotBlank() }?.let { Text(it, color = PaletaMovil.TextoSuave, fontSize = 14.sp) }
                Text("La foto no se guarda: queda solo este análisis.", color = PaletaMovil.TextoSecundario, fontSize = 12.sp)
            }
        }
    })
}
