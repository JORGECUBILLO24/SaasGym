package com.saasgym.app.ui.screen

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saasgym.app.entrenamiento.cuantosEjercicios
import com.saasgym.app.entrenamiento.delDia
import com.saasgym.app.entrenamiento.dia
import com.saasgym.app.entrenamiento.diaSemanaDe
import com.saasgym.app.entrenamiento.nombreDia
import com.saasgym.app.entrenamiento.proximoDia
import com.saasgym.app.entrenamiento.textoQueSigue
import com.saasgym.app.network.RutinaResumenResponse

/** Con la sesión vencida: las rutinas que quedaron en el celular, solo para entrenar. */
@Composable
internal fun RutinasSinConexion(rutinas: List<RutinaResumenResponse>, onEntrenar: (rutinaId: String) -> Unit, onVolver: () -> Unit) {
    BackHandler(onBack = onVolver)
    Box(Modifier.fillMaxSize().background(PaletaMovil.Fondo).systemBarsPadding(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 640.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            BotonVolver(onVolver)
            SeccionHeader("Entrenar sin conexión", "Lo que anotes queda en este celular y se sube cuando inicies sesión.")
            rutinas.forEach { rutina ->
                val nombre = rutina.nombre?.ifBlank { null } ?: rutina.objetivo?.ifBlank { null } ?: "Rutina"
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(PaletaMovil.Campo)
                        .clickable { onEntrenar(rutina.id.orEmpty()) }.semantics { contentDescription = "Entrenar $nombre" }
                        .heightIn(min = 64.dp).padding(16.dp)
                ) {
                    Text(nombre, color = PaletaMovil.Texto, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    val hoy = diaSemanaDe(hoyIso())
                    val deHoy = delDia(rutina.ejercicios.orEmpty(), hoy) { it.dia }
                    val sigue = proximoDia(rutina.ejercicios.orEmpty(), hoy) { it.dia }
                    Text(if (deHoy.isEmpty() && sigue != null) "Hoy no te toca. ${textoQueSigue(sigue)}" else "${nombreDia(hoy)}: ${cuantosEjercicios(deHoy.size)}", color = PaletaMovil.TextoSecundario, fontSize = 13.sp)
                }
            }
        }
    }
}
