package com.saasgym.app.ui.screen

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.saasgym.app.network.NotificacionResponse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AvisosScreenInstrumentedTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun muestraElEstadoVacioSolicitado() {
        composeRule.setContent {
            MaterialTheme {
                TabAvisos(avisos = emptyList(), error = null, mensajeAccion = null, onReintentar = {}, onAbrir = {})
            }
        }

        composeRule.onNodeWithText("No tienes avisos").assertIsDisplayed()
    }

    @Test
    fun resaltaAvisosNoLeidosYPresentaSusDatos() {
        var avisoAbierto = false
        composeRule.setContent {
            MaterialTheme {
                TabAvisos(
                    avisos = listOf(
                        NotificacionResponse(
                            id = "aviso-1",
                            tipo = "RUTINA",
                            titulo = "Nueva rutina",
                            mensaje = "Tu entrenador agregó una rutina.",
                            leida = false,
                            fechaCreacion = "2026-12-03T23:33:09"
                        )
                    ),
                    error = null,
                    mensajeAccion = null,
                    onReintentar = {},
                    onAbrir = { avisoAbierto = true }
                )
            }
        }

        composeRule.onNodeWithText("Rutina").assertIsDisplayed()
        composeRule.onNodeWithText("Nueva rutina").assertIsDisplayed()
        composeRule.onNodeWithText("Tu entrenador agregó una rutina.").assertIsDisplayed()
        composeRule.onNodeWithText("2026-12-03 23:33").assertIsDisplayed()
        composeRule.onNodeWithText("Nuevo").assertIsDisplayed()
        composeRule.onNodeWithText("Nueva rutina").performClick()
        composeRule.runOnIdle { assertTrue(avisoAbierto) }
    }

    @Test
    fun muestraElContadorDeAvisosNoLeidosEnLaPestana() {
        composeRule.setContent {
            MaterialTheme {
                BarraNavegacion(seleccionado = 4, avisosNoLeidos = 3, onSeleccionar = {})
            }
        }

        composeRule.onNodeWithText("Avisos").assertIsDisplayed()
        composeRule.onNodeWithText("3", useUnmergedTree = true).assertIsDisplayed()
    }
}
