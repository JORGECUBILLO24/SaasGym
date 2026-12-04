package com.saasgym.app.ui.screen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saasgym.app.network.NotificacionResponse
import java.util.Locale

internal enum class CategoriaAviso(val etiqueta: String) {
    COMUNICADO("Comunicado"),
    RUTINA("Rutina"),
    PAGO("Pago"),
    VENCIMIENTO("Vencimiento")
}

internal fun categoriaAviso(tipo: String?): CategoriaAviso {
    val normalizado = tipo?.trim()?.lowercase(Locale.ROOT).orEmpty()
    return when {
        "rutina" in normalizado -> CategoriaAviso.RUTINA
        "pago" in normalizado -> CategoriaAviso.PAGO
        "venc" in normalizado || normalizado == "alerta" -> CategoriaAviso.VENCIMIENTO
        else -> CategoriaAviso.COMUNICADO
    }
}

internal fun contarAvisosNoLeidos(avisos: List<NotificacionResponse>): Int =
    avisos.count { it.leida != true }

internal fun fechaVisibleAviso(fecha: String?): String =
    fecha?.trim()?.takeIf(String::isNotEmpty)
        ?.substringBefore('.')
        ?.replace('T', ' ')
        ?.take(16)
        ?: "Fecha no disponible"

@Composable
internal fun TabAvisos(
    avisos: List<NotificacionResponse>,
    error: String?,
    mensajeAccion: String?,
    onReintentar: () -> Unit,
    onAbrir: (NotificacionResponse) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Avisos", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Text(
            "Comunicados, rutinas y novedades de tu gimnasio",
            color = Color(0xFF8A8A8A),
            fontSize = 13.sp
        )
        mensajeAccion?.let {
            Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
        }

        if (error != null) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF241719),
                border = BorderStroke(1.dp, Color(0xFF6B252B))
            ) {
                Column(Modifier.padding(14.dp)) {
                    Text("No se pudieron cargar los avisos.", color = Color.White, fontWeight = FontWeight.SemiBold)
                    Text(error, color = Color(0xFFB7A7A8), fontSize = 12.sp)
                    TextButton(onClick = onReintentar) {
                        Text("Reintentar", color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        } else if (avisos.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF141414),
                border = BorderStroke(1.dp, Color(0xFF242424))
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("No tienes avisos", color = Color(0xFF8A8A8A), fontSize = 15.sp)
                }
            }
        } else {
            avisos.forEach { aviso ->
                TarjetaAviso(aviso = aviso, onAbrir = { onAbrir(aviso) })
            }
        }
    }
}

@Composable
private fun TarjetaAviso(aviso: NotificacionResponse, onAbrir: () -> Unit) {
    val categoria = categoriaAviso(aviso.tipo)
    val leida = aviso.leida == true
    val colorCategoria = when (categoria) {
        CategoriaAviso.COMUNICADO -> Color(0xFF60A5FA)
        CategoriaAviso.RUTINA -> Color(0xFFC084FC)
        CategoriaAviso.PAGO -> Color(0xFF4ADE80)
        CategoriaAviso.VENCIMIENTO -> Color(0xFFFBBF24)
    }
    Surface(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onAbrir),
        shape = RoundedCornerShape(16.dp),
        color = if (leida) Color(0xFF141414) else Color(0xFF211416),
        border = BorderStroke(
            1.dp,
            if (leida) Color(0xFF242424) else MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
        )
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(color = colorCategoria.copy(alpha = 0.15f), shape = CircleShape) {
                    Text(
                        categoria.etiqueta,
                        color = colorCategoria,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
                Spacer(Modifier.weight(1f))
                if (!leida) {
                    Text("Nuevo", color = MaterialTheme.colorScheme.primary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
            Text(
                aviso.titulo?.ifBlank { null } ?: "Aviso",
                color = Color.White,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                aviso.mensaje.orEmpty(),
                color = Color(0xFFD0D0D0),
                fontSize = 14.sp,
                lineHeight = 20.sp
            )
            Text(fechaVisibleAviso(aviso.fechaCreacion), color = Color(0xFF8A8A8A), fontSize = 12.sp)
        }
    }
}
