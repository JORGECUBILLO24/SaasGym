package com.saasgym.app.ui.screen

import com.saasgym.app.ui.theme.FuenteTitulo
import android.app.DatePickerDialog
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Assignment
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.saasgym.app.util.fechaHoraLegible
import com.saasgym.app.util.comprimirParaPerfil
import com.saasgym.app.R
import com.saasgym.app.network.*
import com.saasgym.app.ui.components.escalaAlPresionar
import java.util.Calendar

// ─── Paleta ─────────────────────────────────────────────────────────────────
private val ENT_BG    = Color(0xFF050505)
private val ENT_CARD  = Color(0xFF111111)
private val ENT_CARD2 = Color(0xFF181818)
private val ENT_BORDE = Color(0xFF1E1E1E)
private val ENT_GRIS  = Color(0xFFA0A0A0)
private val ENT_GRIS2 = Color(0xFF9A9A9A)

// ─── Helpers color API ───────────────────────────────────────────────────────
private fun entHex(hex: String?, fb: Color): Color {
    val c = hex?.trim()?.removePrefix("#") ?: return fb
    if (!c.matches(Regex("[0-9a-fA-F]{6}"))) return fb
    return try { Color(("ff$c").toLong(16)) } catch (_: Exception) { fb }
}
private fun entDark(c: Color, p: Float): Color {
    val b = 1f - p.coerceIn(0f, 1f)
    return Color(c.red * b, c.green * b, c.blue * b, 1f)
}
private data class EntAp(val accent: Color, val hover: Color, val soft: Color) {
    companion object {
        fun desde(cfg: AppConfigResponse): EntAp {
            val a = entHex(cfg.accentColor, Color(0xFFE10613))
            return EntAp(a, entHex(cfg.accentHoverColor, entDark(a, .22f)), entHex(cfg.accentSoftColor, entDark(a, .66f)))
        }
    }
}

// ─── Helpers fecha — sin java.time (compatible con minSdk 24) ────────────────
private fun calHoy(): Calendar = Calendar.getInstance()
private fun calToIso(cal: Calendar): String =
    "%04d-%02d-%02d".format(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))
private fun calMas(dias: Int): String {
    val c = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, dias) }
    return calToIso(c)
}
private fun isoADisplay(iso: String): String {
    val p = iso.split("-")
    if (p.size != 3) return iso
    return "${p[2]}/${p[1]}/${p[0]}"
}
private fun isoACal(iso: String): Calendar {
    val p = iso.split("-").map { it.toIntOrNull() ?: 0 }
    return Calendar.getInstance().apply {
        set(p.getOrElse(0) { 2024 }, (p.getOrElse(1) { 1 }) - 1, p.getOrElse(2) { 1 })
    }
}

private data class EntNavItem(val label: String, val icon: ImageVector)

// ═══════════════════════════════════════════════════════════════════════════
//  PANTALLA PRINCIPAL ENTRENADOR
// ═══════════════════════════════════════════════════════════════════════════
@Composable
fun PantallaEntrenador(
    usuario: String = "Entrenador",
    appConfig: AppConfigResponse,
    onCerrarSesion: () -> Unit = {}
) {
    var seccion     by rememberSaveable { mutableIntStateOf(0) }
    var subPantalla by rememberSaveable { mutableStateOf("") }
    var rutinaSeleccionada by remember { mutableStateOf<RutinaResumenResponse?>(null) }

    var dash      by remember { mutableStateOf<EntrenadorDashboardResponse?>(null) }
    var clientes  by remember { mutableStateOf<List<EntrenadorClienteResponse>>(emptyList()) }
    var perfil    by remember { mutableStateOf<EntrenadorPerfilResponse?>(null) }
    var rutinas   by remember { mutableStateOf<List<RutinaResumenResponse>>(emptyList()) }
    val ejercicios = remember { mutableStateListOf<EjercicioCatalogoResponse>() }
    var cargando  by remember { mutableStateOf(true) }
    var cargadoUnaVez by remember { mutableStateOf(false) }
    var confirmarSalida by remember { mutableStateOf(false) }
    val erroresSeccion = remember { mutableStateMapOf<Int, String>() }
    val scope     = rememberCoroutineScope()

    val ap = remember(appConfig.accentColor, appConfig.accentHoverColor, appConfig.accentSoftColor) {
        EntAp.desde(appConfig)
    }

    fun recargar() {
        scope.launch {
            cargando = true; erroresSeccion.clear()
            suspend fun <T> cargar(seccion: Int, llamada: suspend () -> retrofit2.Response<T>, aplicar: (T) -> Unit) {
                try {
                    val r = llamada(); val cuerpo = r.body()
                    if (!r.isSuccessful || cuerpo == null) erroresSeccion[seccion] = motivoFallo(r.code())
                    else aplicar(cuerpo)
                } catch (e: Exception) { erroresSeccion[seccion] = motivoFallo(null) }
            }
            // En paralelo y una sola vez: antes se recargaba TODO (con pantalla de carga) cada vez
            // que el entrenador tocaba una pestaña.
            coroutineScope {
                launch { cargar(0, { RetrofitClient.apiService.obtenerDashboardEntrenador() }) { dash = it } }
                launch { cargar(1, { RetrofitClient.apiService.obtenerClientesEntrenador() }) { clientes = it } }
                launch { cargar(4, { RetrofitClient.apiService.obtenerPerfilEntrenador() }) { perfil = it } }
                launch { cargar(3, { RetrofitClient.apiService.listarRutinas() }) { rutinas = it } }
                // La biblioteca solo hace falta al armar rutinas: su fallo no tapa la pestaña.
                launch { cargar(5, { RetrofitClient.apiService.listarEjercicios() }) { ejercicios.clear(); ejercicios.addAll(it) } }
            }
            cargando = false
            cargadoUnaVez = true
        }
    }
    LaunchedEffect(Unit) { recargar() }
    // Al cambiar de pestaña se refresca por debajo, sin pantalla de carga: así lo que cambie
    // desde la web (socios nuevos, rutinas editadas) aparece sin tener que reabrir la app.
    LaunchedEffect(seccion) { if (cargadoUnaVez && !cargando) recargar() }

    BackHandler(enabled = subPantalla.isEmpty() && seccion != 0) { seccion = 0 }

    if (confirmarSalida) {
        AlertDialog(
            onDismissRequest = { confirmarSalida = false },
            icon = { Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, tint = ap.accent) },
            title = { Text("¿Cerrar sesión?", color = Color.White, fontWeight = FontWeight.Bold) },
            text = { Text("Tendrás que volver a ingresar tu correo y contraseña para entrar.", color = ENT_GRIS) },
            confirmButton = {
                Button(
                    onClick = { confirmarSalida = false; onCerrarSesion() },
                    colors = ButtonDefaults.buttonColors(containerColor = ap.accent),
                    shape = RoundedCornerShape(12.dp)
                ) { Text("Cerrar sesión", color = Color.White, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { confirmarSalida = false }) { Text("Cancelar", color = ENT_GRIS) } },
            containerColor = ENT_CARD,
            shape = RoundedCornerShape(16.dp)
        )
    }

    // Modo crear rutina: ocupa toda la pantalla sin scaffold
    if (subPantalla == "detalle_rutina") {
        rutinaSeleccionada?.let { rutina ->
            DetalleRutinaEntrenador(rutina, ap, { subPantalla = "" }, { subPantalla = "editar_rutina" })
        }
        return
    }
    if (subPantalla == "crear_rutina" || subPantalla == "editar_rutina") {
        PantallaCrearRutina(
            rutinaInicial = if (subPantalla == "editar_rutina") rutinaSeleccionada else null,
            perfil     = perfil,
            clientes   = clientes,
            ejercicios = ejercicios,
            ap         = ap,
            onVolver   = { subPantalla = if (subPantalla == "editar_rutina") "detalle_rutina" else "" },
            onGuardado = { subPantalla = ""; recargar() }
        )
        return
    }

    Scaffold(
        containerColor = ENT_BG,
        bottomBar = { EntBarraNav(seccion, ap.accent) { seccion = it } }
    ) { scaffoldPad ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(scaffoldPad)
                .background(ENT_BG),
            contentAlignment = Alignment.TopCenter
        ) {
            Box(Modifier.fillMaxWidth().widthIn(max = 640.dp).fillMaxHeight()) {
                when {
                    !cargadoUnaVez -> EntCargando(ap.accent, appConfig.nombreVisibleApp())
                    erroresSeccion[seccion] != null -> EntError(erroresSeccion[seccion]!!, ap, cargando, ::recargar)
                    else -> when (seccion) {
                        0 -> TabInicio(
                            dash = dash,
                            perfil = perfil,
                            usuario = usuario,
                            appConfig = appConfig,
                            ap = ap,
                            onCrearRutina = { subPantalla = "crear_rutina" }
                        )
                        1 -> TabClientes(clientes, ap, appConfig)
                        2 -> TabVenderEntrenador(appConfig, ap.accent)
                        3 -> TabRutinas(rutinas, ap, { subPantalla = "crear_rutina" }, { rutinaSeleccionada = it; subPantalla = "detalle_rutina" })
                        4 -> TabPerfil(perfil, appConfig, ap, { confirmarSalida = true }, ::recargar)
                    }
                }
            }
        }
    }
}

// ─── Bottom Nav ──────────────────────────────────────────────────────────────
@Composable
private fun EntBarraNav(sel: Int, accent: Color, onSelect: (Int) -> Unit) {
    val tabs = listOf(
        EntNavItem("Inicio",   Icons.Rounded.Home),
        EntNavItem("Clientes", Icons.Rounded.People),
        EntNavItem("Vender",   Icons.Rounded.ShoppingCart),
        EntNavItem("Rutinas",  Icons.Rounded.FitnessCenter),
        EntNavItem("Perfil",   Icons.Rounded.Person)
    )
    NavigationBar(containerColor = ENT_CARD, tonalElevation = 0.dp) {
        tabs.forEachIndexed { i, t ->
            NavigationBarItem(
                selected = sel == i, onClick = { onSelect(i) },
                icon  = { Icon(t.icon, t.label) },
                label = { Text(t.label, fontSize = 12.sp, fontWeight = if (sel == i) FontWeight.SemiBold else FontWeight.Medium) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = accent, selectedTextColor = accent,
                    indicatorColor = accent.copy(alpha = 0.18f),
                    unselectedIconColor = ENT_GRIS, unselectedTextColor = ENT_GRIS
                )
            )
        }
    }
}

// ─── Cargando / Error ────────────────────────────────────────────────────────
@Composable
private fun EntCargando(accent: Color, nombreGimnasio: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = accent, strokeWidth = 2.dp)
            Spacer(Modifier.height(12.dp))
            Text("Cargando $nombreGimnasio…", color = ENT_GRIS, fontSize = 13.sp, textAlign = TextAlign.Center)
        }
    }
}
@Composable
private fun EntError(msg: String, ap: EntAp, cargando: Boolean, onReintentar: () -> Unit) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Surface(shape = RoundedCornerShape(16.dp), color = ENT_CARD, border = BorderStroke(1.dp, ap.accent.copy(.3f))) {
            Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Rounded.CloudOff, contentDescription = null, tint = ap.accent, modifier = Modifier.size(30.dp))
                Spacer(Modifier.height(10.dp))
                Text("No se pudo cargar esta sección", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Spacer(Modifier.height(4.dp))
                Text(msg, color = ENT_GRIS2, fontSize = 13.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = onReintentar, enabled = !cargando, modifier = Modifier.heightIn(min = 48.dp)) {
                    if (cargando) CircularProgressIndicator(Modifier.size(16.dp), color = ap.accent, strokeWidth = 2.dp)
                    else Text("Reintentar", color = ap.accent, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════
//  TAB INICIO
// ═══════════════════════════════════════════════════════════════════════════
@Composable
private fun TabInicio(
    dash: EntrenadorDashboardResponse?,
    perfil: EntrenadorPerfilResponse?,
    usuario: String,
    appConfig: AppConfigResponse,
    ap: EntAp,
    onCrearRutina: () -> Unit
) {
    val nombreCompleto = listOfNotNull(perfil?.nombres?.trim(), perfil?.apellidos?.trim())
        .filter { it.isNotBlank() }
        .joinToString(" ")
        .ifBlank { usuario.substringBefore('@').ifBlank { "Entrenador" } }
    val nombreCorto = nombreCompleto.trim().split(Regex("\\s+")).firstOrNull().orEmpty().ifBlank { "Entrenador" }
    val recientes = dash?.rutinasRecientes.orEmpty()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(Modifier.fillMaxWidth().widthIn(max = 480.dp).padding(bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            MarcaAplicacion(
                appConfig = appConfig,
                modifier = Modifier.fillMaxWidth().heightIn(max = 54.dp)
            )
            Spacer(Modifier.height(7.dp))
            Text("Hola, $nombreCorto", color = ENT_GRIS, fontSize = 14.sp, textAlign = TextAlign.Center)
            Text(
                "Panel de entrenador",
                color = Color.White,
                fontSize = 23.sp,
                lineHeight = 28.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(16.dp))
            Text("RESUMEN", modifier = Modifier.fillMaxWidth(), color = ENT_GRIS, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            EntStatSummary(dash)

            Spacer(Modifier.height(12.dp))
            val rutinaInteractionSource = remember { MutableInteractionSource() }
            Button(
                onClick = onCrearRutina,
                interactionSource = rutinaInteractionSource,
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).escalaAlPresionar(rutinaInteractionSource),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ap.accent)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(7.dp))
                Text("Crear rutina", fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }

            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Rutinas recientes", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text("Planes de tus socios", color = ENT_GRIS, fontSize = 12.sp)
                }
                Text("${recientes.size}", color = ap.accent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(7.dp))
            if (recientes.isNotEmpty()) {
                recientes.take(5).forEach { rutina ->
                    EntRutinaItem(rutina, ap)
                }
            } else {
                Spacer(Modifier.height(12.dp))
                Icon(Icons.Rounded.FitnessCenter, null, tint = ap.accent, modifier = Modifier.size(24.dp))
                Spacer(Modifier.height(5.dp))
                Text("Aún no hay rutinas", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                Text("Crea un plan para acompañar a tus socios.", color = ENT_GRIS, fontSize = 12.sp, textAlign = TextAlign.Center)
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════
//  TAB CLIENTES
// ═══════════════════════════════════════════════════════════════════════════
@Composable
private fun TabClientes(clientes: List<EntrenadorClienteResponse>, ap: EntAp, appConfig: AppConfigResponse) {
    var elegido by remember { mutableStateOf<EntrenadorClienteResponse?>(null) }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().height(120.dp)) {
            ImagenMarca(
                source = appConfig.fondoLogin,
                fallbackResource = R.drawable.fondo_login,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.Black.copy(.7f), ENT_BG))))
            Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
                Text("Socios de mi sucursal", color = Color.White, fontSize = 24.sp, fontFamily = FuenteTitulo, fontWeight = FontWeight.Bold)
                Text(if (clientes.size == 1) "1 socio en tu sucursal" else "${clientes.size} socios en tu sucursal", color = ap.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
        if (clientes.isEmpty()) {
            Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.PeopleAlt, null, tint = ENT_GRIS, modifier = Modifier.size(40.dp))
                    Spacer(Modifier.height(10.dp))
                    Text("Sin socios en esta sucursal", color = ENT_GRIS, fontSize = 13.sp)
                }
            }
        } else {
            LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(clientes) { c ->
                    val ini = "${c.nombres?.firstOrNull() ?: ""}${c.apellidos?.firstOrNull() ?: ""}".uppercase().ifBlank { "?" }
                    val activo = c.estadoAcceso.equals("Activo", ignoreCase = true)
                    Surface(Modifier.fillMaxWidth().clickable { elegido = c }.heightIn(min = 48.dp), RoundedCornerShape(16.dp), color = ENT_CARD, border = BorderStroke(1.dp, ENT_BORDE)) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(44.dp).background(ap.soft, CircleShape), contentAlignment = Alignment.Center) {
                                FotoPerfilCredencial(
                                    fotoUrl = c.fotoUrl,
                                    modifier = Modifier.size(44.dp).clip(CircleShape)
                                ) {
                                    Text(ini, color = ap.accent, fontWeight = FontWeight.Black, fontSize = 15.sp)
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(listOfNotNull(c.nombres, c.apellidos).joinToString(" ").ifBlank { "Socio" }, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(c.email ?: "Sin email", color = ENT_GRIS, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            val dot by animateColorAsState(if (activo) Color(0xFF22C55E) else ENT_GRIS, tween(150), label = "")
                            Column(horizontalAlignment = Alignment.End) {
                                Box(Modifier.size(8.dp).background(dot, CircleShape))
                                Spacer(Modifier.height(3.dp))
                                Text(if (activo) "Activo" else "Inactivo", color = dot, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
    elegido?.let { socio -> DetalleSocioEntrenador(socio, ap) { elegido = null } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DetalleSocioEntrenador(socio: EntrenadorClienteResponse, ap: EntAp, onCerrar: () -> Unit) {
    var rutinas by remember(socio.id) { mutableStateOf<List<RutinaResumenResponse>>(emptyList()) }
    var asistencias by remember(socio.id) { mutableStateOf<List<AsistenciaHistorialResponse>>(emptyList()) }
    var error by remember(socio.id) { mutableStateOf<String?>(null) }
    var cargando by remember(socio.id) { mutableStateOf(true) }
    var intento by remember(socio.id) { mutableIntStateOf(0) }
    LaunchedEffect(socio.id, intento) {
        cargando = true; error = null
        try {
            val id = socio.id
            if (id == null) {
                error = "Este socio no tiene identificador en el sistema."
            } else {
                val r = RetrofitClient.apiService.obtenerRutinasSocio(id)
                val a = RetrofitClient.apiService.obtenerAsistenciasSocio(id)
                val cuerpoRutinas = r.body()
                val cuerpoAsistencias = a.body()
                when {
                    !r.isSuccessful || cuerpoRutinas == null -> error = "No se pudieron cargar sus rutinas. ${motivoFallo(r.code())}"
                    !a.isSuccessful || cuerpoAsistencias == null -> error = "No se pudo cargar su asistencia. ${motivoFallo(a.code())}"
                    else -> { rutinas = cuerpoRutinas; asistencias = cuerpoAsistencias }
                }
            }
        } catch (e: Exception) { error = motivoFallo(null) }
        finally { cargando = false }
    }
    val nombre = listOfNotNull(socio.nombres, socio.apellidos).joinToString(" ").ifBlank { "Socio" }
    val activo = socio.estadoAcceso.equals("Activo", ignoreCase = true)
    ModalBottomSheet(onDismissRequest = onCerrar, containerColor = ENT_CARD) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(56.dp).background(ap.soft, CircleShape), contentAlignment = Alignment.Center) {
                    FotoPerfilCredencial(fotoUrl = socio.fotoUrl, modifier = Modifier.size(56.dp).clip(CircleShape)) {
                        Text(iniciales(nombre), color = ap.accent, fontWeight = FontWeight.Black, fontSize = 18.sp)
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(nombre, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOfNotNull(socio.email, socio.telefono).joinToString(" · ").ifBlank { "Sin datos de contacto" },
                        color = ENT_GRIS, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(shape = RoundedCornerShape(50), color = (if (activo) Color(0xFF22C55E) else ENT_GRIS).copy(alpha = .15f)) {
                    Text(if (activo) "Activo" else (socio.estadoAcceso ?: "Inactivo"), color = if (activo) Color(0xFF22C55E) else ENT_GRIS,
                        fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                }
            }
            Spacer(Modifier.height(18.dp))
            when {
                cargando -> Box(Modifier.fillMaxWidth().padding(vertical = 32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = ap.accent, strokeWidth = 2.dp)
                }
                error != null -> Column {
                    Text(error!!, color = Color(0xFFFF8A8A), fontSize = 13.sp)
                    TextButton(onClick = { intento++ }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Reintentar", color = ap.accent) }
                }
                else -> {
                    EntL("RUTINAS")
                    Spacer(Modifier.height(6.dp))
                    if (rutinas.isEmpty()) Text("Aún no tiene rutinas asignadas.", color = ENT_GRIS, fontSize = 13.sp)
                    rutinas.forEach { EntRutinaItem(it, ap) }
                    Spacer(Modifier.height(18.dp))
                    EntL("ASISTENCIA RECIENTE")
                    Spacer(Modifier.height(6.dp))
                    if (asistencias.isEmpty()) Text("Sin entradas registradas.", color = ENT_GRIS, fontSize = 13.sp)
                    asistencias.take(10).forEach { a ->
                        val permitido = a.estado.equals("Permitido", ignoreCase = true)
                        Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(8.dp).background(if (permitido) Color(0xFF22C55E) else Color(0xFFF5A524), CircleShape))
                            Spacer(Modifier.width(10.dp))
                            Text(fechaHoraLegible(a.fechaHora) ?: "Fecha desconocida", color = Color.White, fontSize = 13.sp, modifier = Modifier.weight(1f))
                            Text(a.estado ?: "—", color = ENT_GRIS, fontSize = 12.sp)
                        }
                        Box(Modifier.fillMaxWidth().height(1.dp).background(ENT_BORDE))
                    }
                }
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════
//  TAB RUTINAS
// ═══════════════════════════════════════════════════════════════════════════
@Composable
private fun TabRutinas(rutinas: List<RutinaResumenResponse>, ap: EntAp, onCrear: () -> Unit, onAbrir: (RutinaResumenResponse) -> Unit) {
    var limiteVisible by remember(rutinas) { mutableIntStateOf(30) }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().height(120.dp)) {
            Image(painterResource(R.drawable.image_03453d), null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.Black.copy(.65f), ENT_BG))))
            Row(Modifier.fillMaxWidth().align(Alignment.BottomStart).padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                Column {
                    Text("Rutinas", color = Color.White, fontSize = 24.sp, fontFamily = FuenteTitulo, fontWeight = FontWeight.Bold)
                    Text("${rutinas.size} asignadas", color = ap.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                Button(onClick = onCrear, colors = ButtonDefaults.buttonColors(containerColor = ap.accent), shape = RoundedCornerShape(12.dp), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp)) {
                    Icon(Icons.Rounded.Add, null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Crear", color = Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp)
                }
            }
        }
        if (rutinas.isEmpty()) {
            Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.FitnessCenter, null, tint = ENT_GRIS, modifier = Modifier.size(40.dp))
                    Spacer(Modifier.height(10.dp))
                    Text("Sin rutinas creadas", color = ENT_GRIS, fontSize = 13.sp)
                    Spacer(Modifier.height(14.dp))
                    Button(onClick = onCrear, colors = ButtonDefaults.buttonColors(containerColor = ap.accent), shape = RoundedCornerShape(12.dp)) {
                        Icon(Icons.Rounded.Add, null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Crear primera rutina", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
        } else {
            LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(rutinas.take(limiteVisible)) { r -> Box(Modifier.clickable { onAbrir(r) }.heightIn(min = 48.dp)) { EntRutinaItem(r, ap) } }
                if (limiteVisible < rutinas.size) item {
                    TextButton(onClick = { limiteVisible += 30 }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text("Cargar más")
                    }
                }
            }
        }
    }
}

/** Resumen del ejercicio en una línea: series y reps, o los datos de cardio. */
private fun EjercicioRutinaResponse.resumenEntrenador(): String {
    val partes = if (tipoEjercicio.equals("Cardio", ignoreCase = true)) listOfNotNull(
        duracionSegundos?.let { if (it >= 60) "${it / 60} min" else "$it s" },
        distanciaMetros?.let { "${it.toInt()} m" },
        velocidadNivel?.let { "vel. $it" },
        inclinacion?.let { "incl. $it%" }
    ) else listOfNotNull(
        series?.let { "$it series" },
        repeticiones?.let { "$it reps" },
        pesoSugeridoKg?.let { "${if (it % 1.0 == 0.0) it.toInt() else it} kg" },
        tiempoDescansoSegundos?.let { "${it}s descanso" }
    )
    return partes.joinToString(" · ").ifBlank { tipoEjercicio ?: "Sin datos" }
}

@Composable
private fun DetalleRutinaEntrenador(r: RutinaResumenResponse, ap: EntAp, onVolver: () -> Unit, onEditar: () -> Unit) {
    BackHandler(onBack = onVolver)
    val ejercicios = r.ejercicios.orEmpty().sortedBy { it.orden ?: Int.MAX_VALUE }
    Column(Modifier.fillMaxSize().background(ENT_BG).statusBarsPadding().navigationBarsPadding()) {
        Surface(color = ENT_CARD) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onVolver) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Volver", tint = Color.White) }
                Text("Detalle de rutina", color = Color.White, fontWeight = FontWeight.Black, fontSize = 16.sp, modifier = Modifier.weight(1f))
                TextButton(onClick = onEditar) { Text("Editar", color = ap.accent, fontWeight = FontWeight.Bold) }
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 16.dp)) {
            r.imagenUrl?.takeIf { it.isNotBlank() }?.let {
                PortadaMovil(it, Modifier.fillMaxWidth().height(170.dp)) {}
                Spacer(Modifier.height(14.dp))
            }
            Text(r.nombre ?: r.objetivo ?: "Rutina sin nombre", color = Color.White, fontSize = 26.sp, fontFamily = FuenteTitulo, fontWeight = FontWeight.Bold)
            Text(
                listOfNotNull(r.tipoRutina, r.generoObjetivo, if (r.esGlobal == true) "Global" else null).joinToString(" · "),
                color = ap.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(14.dp))
            Surface(shape = RoundedCornerShape(16.dp), color = ENT_CARD, border = BorderStroke(1.dp, ENT_BORDE), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                    listOf(
                        "Socio" to (r.socio?.takeIf { it.isNotBlank() } ?: if (r.esGlobal == true) "Todos los socios" else "Sin socio"),
                        "Vigencia" to "${fechaMovil(r.fechaInicio)} – ${fechaMovil(r.fechaFin)}",
                        "Objetivo" to (r.objetivo?.takeIf { it.isNotBlank() } ?: "Sin objetivo"),
                        "Notas" to (r.notas?.takeIf { it.isNotBlank() } ?: "Sin notas")
                    ).forEachIndexed { i, (titulo, valor) ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                            Text(titulo, color = ENT_GRIS, fontSize = 13.sp, modifier = Modifier.weight(0.32f))
                            Text(valor, color = Color.White, fontSize = 13.sp, modifier = Modifier.weight(0.68f))
                        }
                        if (i < 3) Box(Modifier.fillMaxWidth().height(1.dp).background(ENT_BORDE))
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            Text("Ejercicios (${ejercicios.size})", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            if (ejercicios.isEmpty()) Text("Esta rutina no tiene ejercicios.", color = ENT_GRIS, fontSize = 13.sp)
            ejercicios.forEachIndexed { i, ej ->
                Surface(shape = RoundedCornerShape(14.dp), color = ENT_CARD, border = BorderStroke(1.dp, ENT_BORDE), modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(30.dp).background(ap.soft, CircleShape), contentAlignment = Alignment.Center) {
                            Text("${i + 1}", color = ap.accent, fontSize = 12.sp, fontWeight = FontWeight.Black)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(ej.ejercicio ?: "Ejercicio", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(ej.resumenEntrenador(), color = ENT_GRIS, fontSize = 12.sp)
                            ej.notas?.takeIf { it.isNotBlank() }?.let { Text(it, color = ENT_GRIS2, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                        }
                        ej.grupoMuscular?.takeIf { it.isNotBlank() }?.let {
                            Text(it, color = ap.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onEditar,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ap.accent),
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(Icons.Rounded.Edit, null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(8.dp))
                Text("Editar rutina", color = Color.White, fontWeight = FontWeight.Black)
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════
//  TAB PERFIL
// ═══════════════════════════════════════════════════════════════════════════
@Composable
private fun TabPerfil(perfil: EntrenadorPerfilResponse?, appConfig: AppConfigResponse, ap: EntAp, onCerrarSesion: () -> Unit, onRecargar: () -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var editando by remember { mutableStateOf(false) }
    var nombres by remember(perfil?.id, perfil?.nombres) { mutableStateOf(perfil?.nombres.orEmpty()) }
    var apellidos by remember(perfil?.id, perfil?.apellidos) { mutableStateOf(perfil?.apellidos.orEmpty()) }
    var telefono by remember(perfil?.id, perfil?.telefono) { mutableStateOf(perfil?.telefono.orEmpty()) }
    var especialidad by remember(perfil?.id, perfil?.especialidad) { mutableStateOf(perfil?.especialidad.orEmpty()) }
    var errorPerfil by remember { mutableStateOf<String?>(null) }
    var errorEdicion by remember { mutableStateOf<String?>(null) }
    var guardandoPerfil by remember { mutableStateOf(false) }
    var subiendoFoto by remember { mutableStateOf(false) }
    // La foto se muestra apenas se sube, sin esperar a que termine la recarga del perfil.
    var fotoLocal by remember { mutableStateOf<String?>(null) }
    val foto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            subiendoFoto = true; errorPerfil = null
            try {
                val data = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it) }
                        ?.let { comprimirParaPerfil(it) }
                }
                if (data == null) {
                    errorPerfil = "No se pudo leer esa imagen. Prueba con otra foto."
                } else {
                    val r = RetrofitClient.apiService.actualizarFotoPerfil(ActualizarFotoRequest(data))
                    if (!r.isSuccessful || r.body() == null) {
                        errorPerfil = mensajeDeError(r.errorBody()?.string()) ?: "No se pudo guardar la foto. ${motivoFallo(r.code())}"
                    } else {
                        fotoLocal = data
                        onRecargar()
                    }
                }
            } catch (e: Exception) {
                errorPerfil = "No se pudo guardar la foto. ${motivoFallo(null)}"
            } finally { subiendoFoto = false }
        }
    }
    val camposEdicion = OutlinedTextFieldDefaults.colors(
        focusedTextColor = Color.White, unfocusedTextColor = Color.White,
        focusedBorderColor = ap.accent, unfocusedBorderColor = ENT_BORDE,
        focusedLabelColor = ap.accent, unfocusedLabelColor = ENT_GRIS, cursorColor = ap.accent
    )
    if (editando) AlertDialog(
        onDismissRequest = { if (!guardandoPerfil) editando = false },
        title = { Text("Editar perfil", color = Color.White, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(nombres, { nombres = it; errorEdicion = null }, label = { Text("Nombre") }, singleLine = true, colors = camposEdicion)
                OutlinedTextField(apellidos, { apellidos = it; errorEdicion = null }, label = { Text("Apellidos") }, singleLine = true, colors = camposEdicion)
                OutlinedTextField(telefono, { telefono = it; errorEdicion = null }, label = { Text("Teléfono") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), colors = camposEdicion)
                OutlinedTextField(especialidad, { especialidad = it; errorEdicion = null }, label = { Text("Especialidad") }, singleLine = true, colors = camposEdicion)
                errorEdicion?.let { Text(it, color = Color(0xFFFF8A8A), fontSize = 13.sp) }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    guardandoPerfil = true; errorEdicion = null
                    scope.launch {
                        try {
                            val r = RetrofitClient.apiService.actualizarPerfilEntrenador(
                                ActualizarPerfilEntrenadorRequest(nombres.trim(), apellidos.trim(), telefono.trim(), especialidad.trim()))
                            if (!r.isSuccessful || r.body() == null) {
                                errorEdicion = mensajeDeError(r.errorBody()?.string()) ?: "No se pudo guardar. ${motivoFallo(r.code())}"
                            } else {
                                editando = false; onRecargar()
                            }
                        } catch (e: Exception) { errorEdicion = "No se pudo guardar. ${motivoFallo(null)}" }
                        finally { guardandoPerfil = false }
                    }
                },
                enabled = nombres.isNotBlank() && !guardandoPerfil,
                colors = ButtonDefaults.buttonColors(containerColor = ap.accent),
                shape = RoundedCornerShape(12.dp)
            ) {
                if (guardandoPerfil) CircularProgressIndicator(Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
                else Text("Guardar", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = { editando = false }, enabled = !guardandoPerfil) { Text("Cancelar", color = ENT_GRIS) } },
        containerColor = ENT_CARD,
        shape = RoundedCornerShape(16.dp)
    )
    val nombre   = listOfNotNull(perfil?.nombres, perfil?.apellidos).filter { it.isNotBlank() }.joinToString(" ").ifBlank { "Entrenador" }
    val correo   = perfil?.email?.ifBlank { null } ?: "—"
    val sucursal = perfil?.sucursal?.ifBlank { null } ?: sucursalPrincipalTexto(appConfig)
    val detalles = listOfNotNull(
        detalleCredencial("Teléfono",    perfil?.telefono),
        detalleCredencial("Rutinas creadas", perfil?.rutinasCreadas?.toString()),
        detalleCredencial("Estado",      if (perfil?.activo == true) "Activo" else if (perfil != null) "Inactivo" else null)
    )
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        CredencialSistemaCard(
            nombre = nombre, correo = correo,
            bloqueTitulo = "Especialidad",
            bloqueValor  = perfil?.especialidad?.ifBlank { null } ?: "Sin especialidad",
            sucursal = sucursal, permisos = rolLegible(perfil?.rol),
            detalles = detalles, appConfig = appConfig,
            fotoUrl = fotoLocal ?: perfil?.fotoUrl,
            subiendoFoto = subiendoFoto,
            onCambiarFoto = { foto.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
        )
        Column(Modifier.padding(horizontal = 20.dp)) {
            errorPerfil?.let {
                Text(it, color = Color(0xFFFF8A8A), fontSize = 13.sp, modifier = Modifier.padding(bottom = 10.dp))
            }
            OutlinedButton(
                onClick = { errorEdicion = null; editando = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, ENT_BORDE)
            ) {
                Icon(Icons.Rounded.Edit, null, tint = Color.White, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(8.dp))
                Text("Editar perfil", color = Color.White, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(4.dp))
            TextButton(onClick = onCerrarSesion, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Icon(Icons.AutoMirrored.Rounded.Logout, null, tint = ap.accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Cerrar sesión", color = ap.accent, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════
//  CREAR RUTINA — pantalla completa (sin Scaffold anidado)
// ═══════════════════════════════════════════════════════════════════════════
private val TIPOS_RUTINA    = listOf("Hipertrofia", "Fuerza", "Definición", "Resistencia", "Salud")
private val TIPOS_EJERCICIO = listOf("Fuerza", "Cardio", "Movilidad", "Funcional", "Estiramiento")
private val GENEROS         = listOf("Hombres", "Mujeres", "Todos")

/**
 * Ejercicio en edición. Series y repeticiones se guardan como texto para poder borrar el campo y
 * escribir otro número (antes un campo vacío volvía solo al valor anterior). Los datos que la
 * app no edita (días, cardio) se conservan tal como vinieron de la API.
 */
private data class EjEd(
    val id: Long = 0L, val nombre: String = "",
    val tipo: String = "Fuerza", val series: String = "3", val reps: String = "12",
    val peso: String = "", val descanso: String = "60", val nota: String = "", val orden: Int = 1,
    val diaProgramado: String? = null, val diaSemana: Int? = null,
    val velocidadNivel: Double? = null, val inclinacion: Double? = null,
    val duracionSegundos: Int? = null, val distanciaMetros: Double? = null
) {
    val seriesNum get() = series.toIntOrNull() ?: 0
    val repsNum get() = reps.toIntOrNull() ?: 0
    val completo get() = id != 0L && seriesNum in 1..50 && repsNum in 1..500
}
private fun EjEd.toReq() = RutinaDetalleRequest(
    idEjercicio = id, tipoEjercicio = tipo, series = seriesNum, repeticiones = repsNum,
    diaProgramado = diaProgramado, diaSemana = diaSemana,
    pesoSugeridoKg = peso.replace(',', '.').toDoubleOrNull(),
    velocidadNivel = velocidadNivel, inclinacion = inclinacion,
    duracionSegundos = duracionSegundos, distanciaMetros = distanciaMetros,
    tiempoDescansoSegundos = descanso.toIntOrNull(),
    notas = nota.ifBlank { null }, orden = orden
)

@Composable
private fun PantallaCrearRutina(
    rutinaInicial: RutinaResumenResponse? = null,
    perfil:     EntrenadorPerfilResponse?,
    clientes:   List<EntrenadorClienteResponse>,
    ejercicios: androidx.compose.runtime.snapshots.SnapshotStateList<EjercicioCatalogoResponse>,
    ap:         EntAp,
    onVolver:   () -> Unit,
    onGuardado: () -> Unit
) {
    val ctx = LocalContext.current

    var esGlobal   by remember { mutableStateOf(rutinaInicial?.esGlobal == true) }
    var clienteId  by remember { mutableStateOf(rutinaInicial?.socioId.orEmpty()) }
    var nombre     by remember { mutableStateOf(rutinaInicial?.nombre.orEmpty()) }
    var tipo       by remember { mutableStateOf(rutinaInicial?.tipoRutina ?: TIPOS_RUTINA[0]) }
    var genero     by remember { mutableStateOf(rutinaInicial?.generoObjetivo ?: GENEROS[2]) }
    var objetivo   by remember { mutableStateOf(rutinaInicial?.objetivo.orEmpty()) }
    var notasRut   by remember { mutableStateOf(rutinaInicial?.notas.orEmpty()) }
    var fInicio    by remember { mutableStateOf(rutinaInicial?.fechaInicio ?: calToIso(calHoy())) }
    var fFin       by remember { mutableStateOf(rutinaInicial?.fechaFin ?: calMas(28)) }
    val listaEj    = remember { mutableStateListOf<EjEd>() }
    LaunchedEffect(rutinaInicial?.id) {
        listaEj.clear()
        rutinaInicial?.ejercicios.orEmpty().sortedBy { it.orden ?: Int.MAX_VALUE }.forEachIndexed { i, e ->
            listaEj.add(EjEd(id = e.ejercicioId ?: 0L, nombre = e.ejercicio.orEmpty(),
                tipo = e.tipoEjercicio ?: "Fuerza", series = (e.series ?: 3).toString(), reps = (e.repeticiones ?: 12).toString(),
                peso = e.pesoSugeridoKg?.let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() }.orEmpty(),
                descanso = e.tiempoDescansoSegundos?.toString() ?: "60", nota = e.notas.orEmpty(), orden = i + 1,
                diaProgramado = e.diaProgramado, diaSemana = e.diaSemana,
                velocidadNivel = e.velocidadNivel, inclinacion = e.inclinacion,
                duracionSegundos = e.duracionSegundos, distanciaMetros = e.distanciaMetros))
        }
    }

    var openTipo   by remember { mutableStateOf(false) }
    var openGenero by remember { mutableStateOf(false) }
    var guardando  by remember { mutableStateOf(false) }
    var buscarParaIndice by remember { mutableStateOf<Int?>(null) }
    var errMsg     by remember { mutableStateOf<String?>(null) }
    var errorBiblioteca by remember { mutableStateOf(false) }
    var confirmarDescartar by remember { mutableStateOf(false) }
    val scope      = rememberCoroutineScope()
    val scrollFormulario = rememberScrollState()
    // El aviso de error vive arriba del formulario y el botón de guardar abajo: al fallar se
    // sube para que se vea (antes parecía que el botón no hacía nada).
    LaunchedEffect(errMsg) { if (errMsg != null) scrollFormulario.animateScrollTo(0) }

    // Salir con cambios sin guardar pide confirmación (atrás del teléfono o la X).
    fun intentarSalir() {
        if (guardando) return
        if (listaEj.isNotEmpty() || (rutinaInicial == null && clienteId.isNotBlank())) confirmarDescartar = true else onVolver()
    }
    BackHandler { intentarSalir() }
    if (confirmarDescartar) {
        AlertDialog(
            onDismissRequest = { confirmarDescartar = false },
            title = { Text("¿Descartar cambios?", color = Color.White, fontWeight = FontWeight.Bold) },
            text = { Text("Lo que llevas de esta rutina no se ha guardado.", color = ENT_GRIS) },
            confirmButton = { TextButton(onClick = { confirmarDescartar = false; onVolver() }) { Text("Descartar", color = ap.accent, fontWeight = FontWeight.Bold) } },
            dismissButton = { TextButton(onClick = { confirmarDescartar = false }) { Text("Seguir editando", color = Color.White) } },
            containerColor = ENT_CARD,
            shape = RoundedCornerShape(16.dp)
        )
    }

    // Auto-completar nombre y objetivo al cambiar tipo/género
    LaunchedEffect(tipo, genero) {
        if (rutinaInicial == null && (nombre.isBlank() || nombre.startsWith("Rutina")))
            nombre = when (genero) { "Hombres" -> "Rutina hombre - $tipo"; "Mujeres" -> "Rutina mujer - $tipo"; else -> "Rutina mixta - $tipo" }
    }
    LaunchedEffect(genero) {
        if (rutinaInicial == null && objetivo.isBlank()) objetivo = when (genero) {
            "Hombres" -> "Hipertrofia, fuerza progresiva y control técnico."
            "Mujeres" -> "Tonificación, glúteos, fuerza funcional y resistencia."
            else      -> "Plan equilibrado adaptable para cualquier socio."
        }
    }

    fun abrirFecha(iso: String, onOk: (String) -> Unit) {
        val cal = isoACal(iso)
        DatePickerDialog(ctx, { _, y, m, d -> onOk("%04d-%02d-%02d".format(y, m + 1, d)) },
            cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
    }

    // Lo que falta para poder guardar, en palabras: antes el botón quedaba gris sin explicar por qué.
    val faltantes = buildList {
        if (perfil?.id.isNullOrBlank()) add("tu perfil de entrenador no cargó (vuelve y reintenta)")
        if (!esGlobal && clienteId.isBlank()) add("elegir el socio")
        if (nombre.isBlank()) add("el nombre")
        if (objetivo.isBlank()) add("el objetivo")
        if (fFin <= fInicio) add("una fecha de fin posterior al inicio")
        if (listaEj.isEmpty()) add("al menos un ejercicio")
        else if (listaEj.any { it.id == 0L }) add("elegir cada ejercicio de la biblioteca")
        else if (listaEj.any { !it.completo }) add("series y repeticiones mayores que cero")
    }
    val valido = faltantes.isEmpty()

    fun guardar() {
        if (!valido || guardando) return
        guardando = true; errMsg = null
        scope.launch {
            try {
                val request = RutinaRequest(
                    idSocio = if (esGlobal) null else clienteId.ifBlank { null },
                    idEntrenador = perfil?.id.orEmpty(),
                    esGlobal = esGlobal, nombre = nombre.trim(),
                    imagenUrl = rutinaInicial?.imagenUrl?.takeIf { it.isNotBlank() },
                    tipoRutina = tipo, generoObjetivo = genero,
                    fechaInicio = fInicio, fechaFin = fFin,
                    objetivo = objetivo.trim(), notas = notasRut.ifBlank { null },
                    detalles = listaEj.map { it.toReq() }
                )
                val correcto = if (rutinaInicial?.id != null) {
                    val respuesta = RetrofitClient.apiService.actualizarRutina(rutinaInicial.id.orEmpty(), request)
                    if (!respuesta.isSuccessful || respuesta.body() == null) {
                        errMsg = mensajeDeError(respuesta.errorBody()?.string()) ?: "No se pudo actualizar la rutina. ${motivoFallo(respuesta.code())}"
                        false
                    } else true
                } else {
                    val respuesta = RetrofitClient.apiService.crearRutina(request)
                    if (!respuesta.isSuccessful || respuesta.body() == null) {
                        errMsg = mensajeDeError(respuesta.errorBody()?.string()) ?: "No se pudo crear la rutina. ${motivoFallo(respuesta.code())}"
                        false
                    } else true
                }
                if (correcto) {
                    android.widget.Toast.makeText(ctx, if (rutinaInicial?.id != null) "Rutina actualizada" else "Rutina asignada", android.widget.Toast.LENGTH_SHORT).show()
                    onGuardado()
                } else {
                    guardando = false
                }
            } catch (e: Exception) { errMsg = "No se pudo guardar la rutina. ${motivoFallo(null)}"; guardando = false }
        }
    }

    // Pantalla completa con insets correctos
    Column(
        Modifier.fillMaxSize().background(ENT_BG).statusBarsPadding().navigationBarsPadding()
    ) {
        // ── Top bar ──────────────────────────────────────────────────────
        Surface(color = ENT_CARD) {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 8.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = ::intentarSalir) { Icon(Icons.Rounded.Close, "Volver", tint = Color.White) }
                Column(Modifier.weight(1f)) {
                    Text(if (rutinaInicial != null) "Editar rutina" else "Nueva rutina", color = Color.White, fontWeight = FontWeight.Black, fontSize = 16.sp)
                    Text(if (esGlobal) "Global · todos los socios" else "Rutina personal", color = ap.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                if (guardando) {
                    CircularProgressIndicator(Modifier.size(22.dp), color = ap.accent, strokeWidth = 2.dp)
                    Spacer(Modifier.width(12.dp))
                } else {
                    IconButton(onClick = ::guardar, enabled = valido) {
                        Icon(Icons.Rounded.Check, "Guardar", tint = if (valido) ap.accent else ENT_GRIS)
                    }
                }
            }
        }

        // ── Contenido scrollable ──────────────────────────────────────────
        Column(Modifier.weight(1f).verticalScroll(scrollFormulario).padding(horizontal = 16.dp, vertical = 14.dp)) {

            // Banner error
            if (errMsg != null) {
                Surface(Modifier.fillMaxWidth(), RoundedCornerShape(12.dp), color = ap.soft, border = BorderStroke(1.dp, ap.accent.copy(.3f))) {
                    Column(Modifier.padding(12.dp)) {
                        Text(errMsg!!, color = ap.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        TextButton(onClick = {
                            if (!errorBiblioteca) { guardar(); return@TextButton }
                            scope.launch {
                                try {
                                    val r = RetrofitClient.apiService.listarEjercicios()
                                    val cuerpo = r.body().takeIf { r.isSuccessful }
                                        ?: throw IllegalStateException("No se pudo cargar la biblioteca (${r.code()})")
                                    ejercicios.clear(); ejercicios.addAll(cuerpo); errMsg = null; errorBiblioteca = false
                                } catch (e: Exception) { errMsg = motivoFallo(null) }
                            }
                        }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Reintentar") }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            // ALCANCE
            EntL("ALCANCE")
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                EntSeg("Personal", Icons.Rounded.Person, !esGlobal, ap, Modifier.weight(1f)) { esGlobal = false }
                EntSeg("Global",   Icons.Rounded.People, esGlobal,  ap, Modifier.weight(1f)) { esGlobal = true }
            }

            Spacer(Modifier.height(16.dp))

            // SOCIO
            if (!esGlobal) {
                EntL("SOCIO DEL GYM")
                Spacer(Modifier.height(6.dp))
                if (clientes.isEmpty()) {
                    Text("Aún no tienes socios asignados.", color = ENT_GRIS, fontSize = 13.sp)
                } else {
                    // La lista aparece solo al escribir: con muchos socios el menú ocupaba la pantalla.
                    BuscadorPersona(
                        personas = clientes.mapNotNull { c ->
                            c.id?.let { PersonaBuscable(it, listOfNotNull(c.nombres, c.apellidos).joinToString(" "), c.email ?: c.telefono) }
                        },
                        seleccionadoId = clienteId.ifBlank { null },
                        acento = ap.accent,
                        onElegir = { clienteId = it?.id ?: "" }
                    )
                }
                Spacer(Modifier.height(14.dp))
            }

            // NOMBRE
            EntL("NOMBRE DE RUTINA")
            Spacer(Modifier.height(6.dp))
            EntTF(nombre, "Ej. Rutina mujer - Glúteos", ap) { nombre = it }

            Spacer(Modifier.height(14.dp))

            // TIPO + GÉNERO
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    EntL("TIPO")
                    Spacer(Modifier.height(6.dp))
                    Box {
                        EntDrop(tipo, null, ap, false) { openTipo = true }
                        DropdownMenu(openTipo, { openTipo = false }, Modifier.background(Color(0xFF111111))) {
                            TIPOS_RUTINA.forEach { t ->
                                DropdownMenuItem(text = { Text(t, color = if (t == tipo) ap.accent else Color.White, fontWeight = if (t == tipo) FontWeight.Black else FontWeight.Normal) }, onClick = { tipo = t; openTipo = false })
                            }
                        }
                    }
                }
                Column(Modifier.weight(1f)) {
                    EntL("GÉNERO")
                    Spacer(Modifier.height(6.dp))
                    Box {
                        EntDrop(genero, null, ap, false) { openGenero = true }
                        DropdownMenu(openGenero, { openGenero = false }, Modifier.background(Color(0xFF111111))) {
                            GENEROS.forEach { g ->
                                DropdownMenuItem(text = { Text(g, color = if (g == genero) ap.accent else Color.White, fontWeight = if (g == genero) FontWeight.Black else FontWeight.Normal) }, onClick = { genero = g; openGenero = false })
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // FECHAS
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    EntL("FECHA INICIO")
                    Spacer(Modifier.height(6.dp))
                    EntFecha(isoADisplay(fInicio), ap) { abrirFecha(fInicio) { fInicio = it } }
                }
                Column(Modifier.weight(1f)) {
                    EntL("FECHA FIN")
                    Spacer(Modifier.height(6.dp))
                    EntFecha(isoADisplay(fFin), ap) { abrirFecha(fFin) { fFin = it } }
                }
            }

            Spacer(Modifier.height(14.dp))

            // OBJETIVO
            EntL("OBJETIVO")
            Spacer(Modifier.height(6.dp))
            EntTF(objetivo, "Ej. Hipertrofia, fuerza progresiva…", ap) { objetivo = it }

            Spacer(Modifier.height(14.dp))

            // NOTAS
            EntL("NOTAS (opcional)")
            Spacer(Modifier.height(6.dp))
            EntTA(notasRut, "Indicaciones generales, calentamiento…", ap) { notasRut = it }

            Spacer(Modifier.height(22.dp))

            // EJERCICIOS
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(3.dp).height(15.dp).background(ap.accent, RoundedCornerShape(2.dp)))
                        Spacer(Modifier.width(8.dp))
                        Text("Ejercicios del plan", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Black)
                    }
                    Text(if (listaEj.size == 1) "1 añadido" else "${listaEj.size} añadidos", color = ENT_GRIS, fontSize = 11.sp, modifier = Modifier.padding(start = 11.dp))
                }
                OutlinedButton(
                    onClick = {
                        listaEj.add(EjEd(id = 0L, nombre = "", orden = listaEj.size + 1))
                        buscarParaIndice = listaEj.lastIndex
                    },
                    enabled = true,
                    border  = BorderStroke(1.dp, ap.accent.copy(.5f)),
                    shape   = RoundedCornerShape(12.dp),
                    colors  = ButtonDefaults.outlinedButtonColors(contentColor = ap.accent)
                ) {
                    Icon(Icons.Rounded.Add, null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Agregar", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }

            if (ejercicios.isEmpty()) {
                Spacer(Modifier.height(10.dp))
                Surface(Modifier.fillMaxWidth(), RoundedCornerShape(12.dp), color = ENT_CARD, border = BorderStroke(1.dp, ENT_BORDE)) {
                    Text("La biblioteca de ejercicios está vacía o no cargó. Toca «Agregar» para reintentar o crear uno.", color = ENT_GRIS, fontSize = 12.sp, modifier = Modifier.padding(14.dp))
                }
            }

            Spacer(Modifier.height(12.dp))

            listaEj.forEachIndexed { idx, ej ->
                EjBloque(idx, ej, ap, { listaEj[idx] = it }, onElegirEjercicio = { buscarParaIndice = idx }) {
                    listaEj.removeAt(idx)
                    listaEj.forEachIndexed { i, e -> listaEj[i] = e.copy(orden = i + 1) }
                }
                Spacer(Modifier.height(10.dp))
            }

            buscarParaIndice?.let { indice ->
                SelectorEjercicioSheet(
                    ejercicios = ejercicios,
                    seleccionadoId = listaEj.getOrNull(indice)?.id,
                    acento = ap.accent,
                    onElegir = { e ->
                        listaEj.getOrNull(indice)?.let { actual -> listaEj[indice] = actual.copy(id = e.id ?: 0L, nombre = e.nombre.orEmpty()) }
                        buscarParaIndice = null
                    },
                    onCatalogoActualizado = {
                        scope.launch {
                            try {
                                val r = RetrofitClient.apiService.listarEjercicios()
                                val cuerpo = r.body()
                                if (r.isSuccessful && cuerpo != null) {
                                    ejercicios.clear(); ejercicios.addAll(cuerpo)
                                } else {
                                    errMsg = "No se pudo actualizar la biblioteca. ${motivoFallo(r.code())}"
                                    errorBiblioteca = true
                                }
                            } catch (e: Exception) {
                                errMsg = "No se pudo actualizar la biblioteca. ${motivoFallo(null)}"
                                errorBiblioteca = true
                            }
                        }
                    },
                    onCerrar = { buscarParaIndice = null }
                )
            }

            Spacer(Modifier.height(18.dp))

            if (faltantes.isNotEmpty() && !guardando) {
                Text(
                    "Para guardar falta: " + faltantes.joinToString(", ") + ".",
                    color = ENT_GRIS, fontSize = 12.sp, lineHeight = 17.sp
                )
                Spacer(Modifier.height(10.dp))
            }

            // Botón guardar
            Button(
                onClick  = ::guardar,
                enabled  = valido && !guardando,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                colors   = ButtonDefaults.buttonColors(containerColor = ap.accent, disabledContainerColor = ap.soft),
                shape    = RoundedCornerShape(16.dp)
            ) {
                if (guardando) { CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp); Spacer(Modifier.width(8.dp)) }
                else { Icon(Icons.Rounded.FitnessCenter, null, modifier = Modifier.size(17.dp)); Spacer(Modifier.width(7.dp)) }
                Text(if (guardando) "Guardando…" else if (rutinaInicial != null) "Guardar cambios" else if (esGlobal) "Asignar a todos" else "Asignar rutina",
                    color = Color.White, fontWeight = FontWeight.Black, fontSize = 14.sp)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

// ─── Bloque ejercicio — estado aislado ──────────────────────────────────────
@Composable
private fun EjBloque(idx: Int, ej: EjEd, ap: EntAp, onChange: (EjEd) -> Unit, onElegirEjercicio: () -> Unit, onDel: () -> Unit) {
    var openTipo by remember { mutableStateOf(false) }

    Surface(Modifier.fillMaxWidth(), RoundedCornerShape(16.dp), color = ENT_CARD, border = BorderStroke(1.dp, ENT_BORDE)) {
        Column(Modifier.padding(14.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(26.dp).background(ap.soft, CircleShape), contentAlignment = Alignment.Center) {
                        Text("${idx + 1}", color = ap.accent, fontSize = 11.sp, fontWeight = FontWeight.Black)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text("EJERCICIO ${idx + 1}", color = ap.accent, fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                }
                IconButton(onClick = onDel, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.Delete, "Eliminar ejercicio", tint = ENT_GRIS, modifier = Modifier.size(16.dp))
                }
            }
            Spacer(Modifier.height(10.dp))
            EntL("EJERCICIO")
            Spacer(Modifier.height(4.dp))
            EntDrop(ej.nombre.ifBlank { "Buscar en la biblioteca" }, Icons.Rounded.Search, ap, ej.id == 0L, onClick = onElegirEjercicio)
            Spacer(Modifier.height(10.dp))
            EntL("TIPO")
            Spacer(Modifier.height(4.dp))
            Box {
                EntDrop(ej.tipo, null, ap, false) { openTipo = true }
                DropdownMenu(openTipo, { openTipo = false }, Modifier.background(Color(0xFF111111))) {
                    TIPOS_EJERCICIO.forEach { t ->
                        DropdownMenuItem(text = { Text(t, color = if (t == ej.tipo) ap.accent else Color.White) }, onClick = { onChange(ej.copy(tipo = t)); openTipo = false })
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            EntL("SERIES · REPS · PESO KG · DESCANSO SEG")
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EntNum("Series",  ej.series,   "3",  ej.series.isNotEmpty() && ej.seriesNum !in 1..50)  { v -> onChange(ej.copy(series = v.filter(Char::isDigit).take(2))) }
                EntNum("Reps",    ej.reps,     "12", ej.reps.isNotEmpty() && ej.repsNum !in 1..500)    { v -> onChange(ej.copy(reps = v.filter(Char::isDigit).take(3))) }
                EntNum("Peso kg", ej.peso,     "—",  false, decimal = true) { v -> onChange(ej.copy(peso = v.filter { it.isDigit() || it == '.' || it == ',' }.take(6))) }
                EntNum("Desc. s", ej.descanso, "60", false) { v -> onChange(ej.copy(descanso = v.filter(Char::isDigit).take(4))) }
            }
            if (ej.tipo.equals("Cardio", ignoreCase = true) && (ej.duracionSegundos != null || ej.distanciaMetros != null)) {
                Spacer(Modifier.height(6.dp))
                Text("Los datos de cardio (duración, distancia) se conservan; se editan desde la web.", color = ENT_GRIS, fontSize = 11.sp)
            }
            Spacer(Modifier.height(10.dp))
            EntL("NOTA (opcional)")
            Spacer(Modifier.height(4.dp))
            OutlinedTextField(
                value = ej.nota, onValueChange = { onChange(ej.copy(nota = it)) },
                placeholder = { Text("Ej. Controlar técnica, tempo 3-1-1…", color = ENT_GRIS, fontSize = 12.sp) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                    focusedBorderColor = ENT_GRIS.copy(.4f), unfocusedBorderColor = ENT_BORDE,
                    focusedContainerColor = ENT_CARD2, unfocusedContainerColor = ENT_CARD2
                ),
                shape = RoundedCornerShape(12.dp), textStyle = TextStyle(fontSize = 13.sp),
                modifier = Modifier.fillMaxWidth(), singleLine = true
            )
        }
    }
}

// ─── UI helpers ──────────────────────────────────────────────────────────────
@Composable private fun EntL(text: String) =
    Text(text, color = ENT_GRIS, fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)

@Composable private fun EntSeg(label: String, icon: ImageVector, activo: Boolean, ap: EntAp, modifier: Modifier, onClick: () -> Unit) {
    Surface(modifier.clickable { onClick() }, RoundedCornerShape(12.dp), color = if (activo) ap.soft else ENT_CARD2, border = BorderStroke(1.dp, if (activo) ap.accent.copy(.55f) else ENT_BORDE)) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 13.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = if (activo) ap.accent else ENT_GRIS, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, color = if (activo) ap.accent else ENT_GRIS, fontSize = 13.sp, fontWeight = if (activo) FontWeight.Black else FontWeight.Medium)
        }
    }
}

@Composable private fun EntDrop(label: String, icono: ImageVector?, ap: EntAp, vacio: Boolean, onClick: () -> Unit) {
    Surface(Modifier.fillMaxWidth().clickable { onClick() }, RoundedCornerShape(12.dp), color = ENT_CARD2, border = BorderStroke(1.dp, ENT_BORDE)) {
        Row(Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icono != null) { Icon(icono, null, tint = ENT_GRIS, modifier = Modifier.size(15.dp)); Spacer(Modifier.width(9.dp)) }
            Text(label, color = if (vacio) ENT_GRIS else Color.White, fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(Icons.Rounded.KeyboardArrowDown, null, tint = ENT_GRIS, modifier = Modifier.size(17.dp))
        }
    }
}

@Composable private fun EntFecha(label: String, ap: EntAp, onClick: () -> Unit) {
    Surface(Modifier.fillMaxWidth().clickable { onClick() }, RoundedCornerShape(12.dp), color = ENT_CARD2, border = BorderStroke(1.dp, ENT_BORDE)) {
        Row(Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.CalendarMonth, null, tint = ap.accent, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(9.dp))
            Text(label, color = Color.White, fontSize = 13.sp, modifier = Modifier.weight(1f))
        }
    }
}

@Composable private fun EntTF(v: String, ph: String, ap: EntAp, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = v, onValueChange = onChange,
        placeholder = { Text(ph, color = ENT_GRIS, fontSize = 13.sp) },
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Color.White, unfocusedTextColor = Color.White,
            focusedBorderColor = ap.accent.copy(.7f), unfocusedBorderColor = ENT_BORDE,
            cursorColor = ap.accent, focusedContainerColor = ENT_CARD2, unfocusedContainerColor = ENT_CARD2
        ),
        shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth(), singleLine = true
    )
}

@Composable private fun EntTA(v: String, ph: String, ap: EntAp, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = v, onValueChange = onChange,
        placeholder = { Text(ph, color = ENT_GRIS, fontSize = 13.sp) },
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Color.White, unfocusedTextColor = Color.White,
            focusedBorderColor = ap.accent.copy(.6f), unfocusedBorderColor = ENT_BORDE,
            cursorColor = ap.accent, focusedContainerColor = ENT_CARD2, unfocusedContainerColor = ENT_CARD2
        ),
        shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().heightIn(min = 76.dp), maxLines = 4
    )
}

@Composable private fun EntNum(label: String, value: String, hint: String, invalido: Boolean, decimal: Boolean = false, onChange: (String) -> Unit) {
    Surface(Modifier.width(82.dp), RoundedCornerShape(12.dp), color = ENT_CARD, border = BorderStroke(1.dp, if (invalido) Color(0xFFFF8A8A) else ENT_BORDE)) {
        Column(Modifier.padding(10.dp)) {
            Text(label, color = ENT_GRIS, fontSize = 9.sp, fontWeight = FontWeight.Black, maxLines = 1)
            Spacer(Modifier.height(4.dp))
            BasicTextField(
                value = value, onValueChange = onChange,
                textStyle = TextStyle(color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold),
                keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
                singleLine = true,
                cursorBrush = androidx.compose.ui.graphics.SolidColor(Color.White),
                // El hint se pinta debajo del campo: antes reemplazaba al campo y el cursor desaparecía.
                decorationBox = { inner -> Box { if (value.isEmpty()) Text(hint, color = ENT_GRIS, fontSize = 14.sp); inner() } }
            )
        }
    }
}

@Composable private fun EntRutinaItem(r: RutinaResumenResponse, ap: EntAp) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(34.dp).background(ap.soft, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.FitnessCenter, null, tint = ap.accent, modifier = Modifier.size(16.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(r.nombre ?: r.objetivo ?: "Sin nombre", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${r.tipoRutina ?: "General"} · ${r.socio ?: "Global"}", color = ENT_GRIS, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (r.esGlobal == true) {
                Text("GLOBAL", color = ap.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(ENT_BORDE))
    }
}

@Composable
private fun EntStatSummary(dash: EntrenadorDashboardResponse?) {
    val datos = listOf(
        "Clientes" to (dash?.clientesAsignados?.toString() ?: "—"),
        "Rutinas" to (dash?.rutinasCreadas?.toString() ?: "—"),
        "Pendientes" to (dash?.evaluacionesPendientes?.toString() ?: "—")
    )

    Surface(
        Modifier.fillMaxWidth().animateContentSize(
            spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
        ),
        RoundedCornerShape(16.dp),
        color = ENT_CARD
    ) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 12.dp, horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            datos.forEachIndexed { index, (label, value) ->
                if (index > 0) Box(Modifier.width(1.dp).height(32.dp).background(ENT_BORDE))
                Column(Modifier.weight(1f).padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(value, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    Text(label, color = ENT_GRIS, fontSize = 11.sp, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
