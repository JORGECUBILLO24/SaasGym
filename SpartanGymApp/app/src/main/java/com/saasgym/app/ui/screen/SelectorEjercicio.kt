package com.saasgym.app.ui.screen

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import coil.compose.AsyncImage
import com.saasgym.app.R
import com.saasgym.app.network.EjercicioCatalogoResponse
import com.saasgym.app.network.GrupoMuscularResponse
import com.saasgym.app.network.RetrofitClient
import com.saasgym.app.network.CrearGrupoRequest
import com.saasgym.app.network.CrearEjercicioRequest
import com.saasgym.app.network.mensajeDeError
import kotlinx.coroutines.launch

private val SEL_FONDO: Color @Composable @ReadOnlyComposable get() = PaletaMovil.Fondo
private val SEL_CAMPO: Color @Composable @ReadOnlyComposable get() = PaletaMovil.Campo
private val SEL_BORDE: Color @Composable @ReadOnlyComposable get() = PaletaMovil.Borde
private val SEL_GRIS: Color @Composable @ReadOnlyComposable get() = PaletaMovil.TextoSecundario

/**
 * Hoja para elegir un ejercicio de la biblioteca: buscador (sin tildes, en cualquier orden, por
 * sinónimo o nombre en inglés), filtro opcional por grupo y miniatura del GIF de cada uno.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SelectorEjercicioSheet(
    ejercicios: List<EjercicioCatalogoResponse>,
    seleccionadoId: Long?,
    acento: Color,
    onElegir: (EjercicioCatalogoResponse) -> Unit,
    onCatalogoActualizado: () -> Unit = {},
    onCerrar: () -> Unit
) {
    val estado = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var consulta by rememberSaveable { mutableStateOf("") }
    var grupoId by rememberSaveable { mutableStateOf<Int?>(null) }
    var creando by remember { mutableStateOf("") }
    var nuevoNombre by remember { mutableStateOf("") }
    var errorCreacion by remember { mutableStateOf<String?>(null) }
    var guardando by remember { mutableStateOf(false) }
    var gruposCatalogo by remember { mutableStateOf<List<GrupoMuscularResponse>>(emptyList()) }
    var errorGrupos by remember { mutableStateOf<String?>(null) }
    var intentoGrupos by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(intentoGrupos) {
        try {
            val respuesta = RetrofitClient.apiService.listarGrupos()
            val cuerpo = respuesta.body()
            if (respuesta.isSuccessful && cuerpo != null) {
                gruposCatalogo = cuerpo
                errorGrupos = null
            } else {
                errorGrupos = "No se pudieron cargar los grupos musculares. ${motivoFallo(respuesta.code())}"
            }
        } catch (e: Exception) { errorGrupos = "No se pudieron cargar los grupos musculares. ${motivoFallo(null)}" }
    }

    val grupos = ejercicios.mapNotNull { it.grupoMuscular }
            .filter { it.id != null && !it.nombre.isNullOrBlank() }
            .distinctBy { it.id }
            .sortedBy { normalizarBusqueda(it.nombre) }
    val resultados = buscarEjercicios(ejercicios, consulta, grupoId)
    val lista = rememberLazyListState()
    LaunchedEffect(consulta, grupoId) { lista.scrollToItem(0) }

    if (creando.isNotEmpty()) AlertDialog(
        onDismissRequest = { creando = "" },
        title = { Text(if (creando == "grupo") "Crear grupo muscular" else "Crear ejercicio", color = PaletaMovil.Texto, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    nuevoNombre, { nuevoNombre = it; errorCreacion = null }, label = { Text("Nombre") }, singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = PaletaMovil.Texto, unfocusedTextColor = PaletaMovil.Texto,
                        focusedBorderColor = acento, unfocusedBorderColor = SEL_BORDE,
                        focusedLabelColor = acento, unfocusedLabelColor = SEL_GRIS, cursorColor = acento
                    )
                )
                if (creando == "ejercicio") {
                    Text("Grupo muscular", color = SEL_GRIS, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    // Con scroll: con muchos grupos la lista empujaba los botones fuera de la pantalla.
                    Column(Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
                        (gruposCatalogo.ifEmpty { grupos }).forEach { grupo ->
                            val elegido = grupoId == grupo.id
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                                    .clickable { grupoId = grupo.id; errorCreacion = null }
                                    .background(if (elegido) acento.copy(alpha = .14f) else Color.Transparent)
                                    .heightIn(min = 44.dp).padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(grupo.nombre.orEmpty(), color = PaletaMovil.Texto, fontSize = 14.sp, modifier = Modifier.weight(1f))
                                if (elegido) Icon(Icons.Rounded.Check, null, tint = acento, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
                errorCreacion?.let { Text(it, color = PaletaMovil.Error, fontSize = 13.sp) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                guardando = true; errorCreacion = null
                scope.launch {
                    try {
                        if (creando == "grupo") {
                            val r = RetrofitClient.apiService.crearGrupo(CrearGrupoRequest(nuevoNombre.trim()))
                            val nuevo = r.body()
                            if (!r.isSuccessful || nuevo == null) {
                                errorCreacion = mensajeDeError(r.errorBody()?.string())
                                    ?: if (r.code() == 409) "Ya existe un grupo con ese nombre." else "No se pudo crear el grupo. ${motivoFallo(r.code())}"
                                return@launch
                            }
                            gruposCatalogo = gruposCatalogo + nuevo
                            creando = ""; nuevoNombre = ""
                        } else {
                            val grupo = (gruposCatalogo.ifEmpty { grupos }).firstOrNull { it.id == grupoId }
                            if (grupo == null) { errorCreacion = "Elige el grupo muscular del ejercicio."; return@launch }
                            val r = RetrofitClient.apiService.crearEjercicio(CrearEjercicioRequest(nuevoNombre.trim(), grupo))
                            val nuevo = r.body()
                            if (!r.isSuccessful || nuevo == null) {
                                errorCreacion = mensajeDeError(r.errorBody()?.string()) ?: "No se pudo crear el ejercicio. ${motivoFallo(r.code())}"
                                return@launch
                            }
                            creando = ""; nuevoNombre = ""
                            onCatalogoActualizado()
                            // El ejercicio recién creado queda elegido: es lo que el entrenador quería agregar.
                            onElegir(nuevo)
                        }
                    } catch (e: Exception) { errorCreacion = motivoFallo(null) }
                    finally { guardando = false }
                }
            }, enabled = nuevoNombre.isNotBlank() && !guardando) {
                Text(if (guardando) "Guardando…" else "Guardar", color = acento, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = { creando = "" }, enabled = !guardando) { Text("Cancelar", color = SEL_GRIS) } },
        containerColor = SEL_FONDO,
        shape = RoundedCornerShape(16.dp)
    )

    ModalBottomSheet(onDismissRequest = onCerrar, sheetState = estado, containerColor = SEL_FONDO) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.92f).imePadding()) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Elegir ejercicio", color = PaletaMovil.Texto, fontSize = 18.sp, fontWeight = FontWeight.Black)
                    Text(
                        "${resultados.size} de ${ejercicios.size} en la biblioteca",
                        color = SEL_GRIS, fontSize = 12.sp
                    )
                }
                IconButton(onClick = onCerrar) { Icon(Icons.Rounded.Close, "Cerrar", tint = SEL_GRIS) }
            }

            OutlinedTextField(
                value = consulta,
                onValueChange = { consulta = it },
                singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = SEL_GRIS) },
                trailingIcon = {
                    if (consulta.isNotEmpty()) IconButton(onClick = { consulta = "" }) {
                        Icon(Icons.Rounded.Close, "Borrar búsqueda", tint = SEL_GRIS)
                    }
                },
                placeholder = { Text(stringResource(R.string.buscar_ejercicio_ejemplo), color = SEL_GRIS, fontSize = 14.sp) },
                textStyle = TextStyle(fontSize = 15.sp, color = PaletaMovil.Texto),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = PaletaMovil.Texto, unfocusedTextColor = PaletaMovil.Texto,
                    focusedBorderColor = acento, unfocusedBorderColor = SEL_BORDE,
                    focusedContainerColor = SEL_CAMPO, unfocusedContainerColor = SEL_CAMPO,
                    cursorColor = acento
                ),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)
            )

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item { ChipGrupo("Todos", grupoId == null, acento) { grupoId = null } }
                items(grupos, key = { it.id ?: 0 }) { grupo: GrupoMuscularResponse ->
                    ChipGrupo(grupo.nombre.orEmpty(), grupoId == grupo.id, acento) {
                        grupoId = if (grupoId == grupo.id) null else grupo.id
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                TextButton(onClick = { creando = "ejercicio"; nuevoNombre = consulta.trim(); errorCreacion = null }, modifier = Modifier.height(48.dp)) {
                    Icon(Icons.Rounded.Add, null, tint = acento, modifier = Modifier.size(16.dp))
                    Text(" Crear ejercicio", color = acento)
                }
                TextButton(onClick = { creando = "grupo"; nuevoNombre = ""; errorCreacion = null }, modifier = Modifier.height(48.dp)) {
                    Icon(Icons.Rounded.Add, null, tint = SEL_GRIS, modifier = Modifier.size(16.dp))
                    Text(" Crear grupo", color = SEL_GRIS)
                }
            }
            errorGrupos?.let {
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(it, color = PaletaMovil.Error, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = { intentoGrupos++ }, modifier = Modifier.height(48.dp)) { Text("Reintentar", color = acento) }
                }
            }
            Spacer(Modifier.height(8.dp))

            if (resultados.isEmpty()) {
                Text(
                    if (grupoId != null) "Nada en este grupo. Toca «Todos» para buscar en toda la biblioteca."
                    else "Sin resultados. Prueba con otra palabra o con el nombre en inglés.",
                    color = SEL_GRIS, fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp)
                )
            }

            LazyColumn(state = lista, modifier = Modifier.weight(1f), contentPadding = PaddingValues(bottom = 24.dp)) {
                items(resultados, key = { it.id ?: it.hashCode().toLong() }) { ejercicio ->
                    FilaEjercicio(ejercicio, ejercicio.id == seleccionadoId, acento) { onElegir(ejercicio) }
                }
            }
        }
    }
}

@Composable
private fun ChipGrupo(texto: String, activo: Boolean, acento: Color, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.clip(RoundedCornerShape(50)).clickable(onClick = onClick),
        shape = RoundedCornerShape(50),
        color = if (activo) acento.copy(alpha = .18f) else SEL_CAMPO,
        border = BorderStroke(1.dp, if (activo) acento.copy(alpha = .6f) else SEL_BORDE)
    ) {
        Text(
            texto, color = if (activo) MaterialTheme.colorScheme.onPrimary else SEL_GRIS, fontSize = 13.sp,
            fontWeight = if (activo) FontWeight.Bold else FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
        )
    }
}

@Composable
private fun FilaEjercicio(ejercicio: EjercicioCatalogoResponse, elegido: Boolean, acento: Color, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .clickable(onClick = onClick)
            .background(if (elegido) acento.copy(alpha = .1f) else Color.Transparent)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Miniatura fija (primer cuadro): animar decenas de GIF a la vez gasta batería y memoria.
        Box(
            Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)).background(PaletaMovil.Texto),
            contentAlignment = Alignment.Center
        ) {
            val url = urlDeGif(ejercicio.gifUrl)
            if (url != null) {
                AsyncImage(
                    model = url, contentDescription = null, contentScale = ContentScale.Fit,
                    modifier = Modifier.size(56.dp)
                )
            } else {
                Icon(Icons.Rounded.FitnessCenter, null, tint = PaletaMovil.TextoSecundario, modifier = Modifier.size(20.dp))
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                ejercicio.nombre.orEmpty(), color = PaletaMovil.Texto, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            val detalle = listOfNotNull(ejercicio.grupoMuscular?.nombre, ejercicio.equipo, ejercicio.dificultad)
                .joinToString(" · ")
            if (detalle.isNotEmpty()) Text(detalle, color = SEL_GRIS, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (elegido) Icon(Icons.Rounded.Check, "Elegido", tint = acento, modifier = Modifier.size(20.dp))
    }
}
