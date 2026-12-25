package com.saasgym.app.ui.screen

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saasgym.app.network.TipoMembresiaResponse

/** Lo que abre un plan en la app, como se le dice al socio. */
internal fun TipoMembresiaResponse?.funciones(): List<String> = listOfNotNull(
    "Comidas con foto y calorías".takeIf { this?.incluyeComidas == true },
    "Análisis físico con foto".takeIf { this?.incluyeFotoFisico == true }
)

/**
 * Si Comidas va con candado en Inicio: el plan no la abre, pero otro del gimnasio sí. Si ninguno la
 * abre, el gimnasio no la ofrece y no hay nada que anunciar.
 */
internal fun comidasConCandado(plan: TipoMembresiaResponse?, sinPlan: Boolean, tipos: List<TipoMembresiaResponse>?): Boolean =
    tipos.orEmpty().any { it.incluyeComidas == true } && (sinPlan || plan?.incluyeComidas == false)

/** Una función que el plan del socio no abre: qué es, qué planes la tienen y cómo llegar a ellos. */
@Composable
internal fun FuncionBloqueada(titulo: String, planes: List<String>, onVerPlanes: () -> Unit, detalle: String? = null) {
    Tarjeta {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Lock, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(titulo, color = PaletaMovil.Texto, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(
                    if (planes.isEmpty()) "Tu membresía no la incluye. Pregunta en recepción."
                    else "Viene con: ${planes.joinToString(", ")}.",
                    color = PaletaMovil.TextoSecundario, fontSize = 13.sp, lineHeight = 18.sp
                )
            }
        }
        detalle?.let { Text(it, color = PaletaMovil.TextoSuave, fontSize = 13.sp, lineHeight = 18.sp) }
        if (planes.isNotEmpty()) BotonSecundario("Ver membresías", null, onVerPlanes)
    }
}
