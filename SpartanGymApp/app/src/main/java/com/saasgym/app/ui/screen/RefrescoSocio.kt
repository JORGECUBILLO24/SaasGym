package com.saasgym.app.ui.screen

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle

/** Las pestañas que enseñan la rutina y el estado de la membresía: Inicio y Rutina. */
private val CON_RUTINA_Y_PLAN = 0..1

/**
 * Vuelve a pedir la rutina y el plan al entrar en Inicio o Rutina y al volver a la app: lo que
 * asignen o cobren desde la web aparece sin cerrarla. La primera carga ya la hace la pantalla.
 */
@Composable
internal fun RefrescarRutinaYPlan(seccion: Int, cargado: Boolean, refrescar: suspend () -> Unit) {
    val ciclo = LocalLifecycleOwner.current.lifecycle
    val yaCargo by rememberUpdatedState(cargado)
    val accion by rememberUpdatedState(refrescar)
    LaunchedEffect(ciclo, seccion) {
        if (seccion in CON_RUTINA_Y_PLAN) ciclo.repeatOnLifecycle(Lifecycle.State.STARTED) { if (yaCargo) accion() }
    }
}
