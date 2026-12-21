package com.saasgym.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.material3.ripple
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.DrawModifierNode
import kotlinx.coroutines.launch

/**
 * Efecto al tocar cualquier botón, tarjeta o fila de la app: además de la onda de Material, el
 * elemento se encoge un poco al presionarlo y rebota al soltarlo. Se aplica desde el tema
 * (LocalIndication), así que todo lo que se puede tocar lo tiene sin tocar cada pantalla:
 * los botones de Material, las filas y tarjetas con clickable y las pestañas de la barra.
 */
object IndicacionRebote : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = NodoRebote(interactionSource)
    override fun equals(other: Any?): Boolean = other === this
    override fun hashCode(): Int = 0x5A45
}

private class NodoRebote(private val fuente: InteractionSource) : DelegatingNode(), DrawModifierNode {
    private val escala = Animatable(1f)

    init {
        // La onda de Material de siempre, por debajo del rebote.
        delegate(ripple().create(fuente))
    }

    override fun onAttach() {
        coroutineScope.launch {
            var presionados = 0
            fuente.interactions.collect { interaccion ->
                when (interaccion) {
                    is PressInteraction.Press -> presionados++
                    is PressInteraction.Release, is PressInteraction.Cancel -> presionados = (presionados - 1).coerceAtLeast(0)
                    else -> return@collect
                }
                launch {
                    if (presionados > 0) {
                        escala.animateTo(ESCALA_PRESIONADO, tween(90))
                    } else {
                        escala.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium))
                    }
                }
            }
        }
    }

    override fun ContentDrawScope.draw() {
        val valor = escala.value
        if (valor == 1f) {
            drawContent()
        } else {
            scale(valor) { this@draw.drawContent() }
        }
    }

    private companion object {
        const val ESCALA_PRESIONADO = 0.95f
    }
}
