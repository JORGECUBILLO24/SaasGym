package com.saasgym.app.entrenamiento

import com.saasgym.app.network.EjercicioRutinaResponse
import com.saasgym.app.ui.screen.calendarioDe
import java.util.Calendar

private val NOMBRES = listOf("Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo")

/** Lo que toca un día de la semana. */
data class DiaDelPlan<E>(val dia: Int, val ejercicios: List<E>)

/** 1 es lunes y 7 es domingo, como en la API. */
fun diaSemanaDe(iso: String): Int = (calendarioDe(iso).get(Calendar.DAY_OF_WEEK) + 5) % 7 + 1

fun nombreDia(dia: Int): String = NOMBRES[dia - 1]

/** El día en que toca, o null si el entrenador no le puso ninguno: esos tocan siempre. */
val EjercicioRutinaResponse.dia: Int? get() = diaSemana?.takeIf { it in 1..7 }

fun <E> delDia(ejercicios: List<E>, hoy: Int, dia: (E) -> Int?): List<E> = ejercicios.filter { dia(it) == null || dia(it) == hoy }

/** El próximo día con ejercicios, después de [hoy]; puede ser de la otra semana. */
fun <E> proximoDia(ejercicios: List<E>, hoy: Int, dia: (E) -> Int?): DiaDelPlan<E>? =
    (0..6).map { (hoy + it) % 7 + 1 }.firstNotNullOfOrNull { otro ->
        ejercicios.filter { dia(it) == otro }.takeIf { it.isNotEmpty() }?.let { DiaDelPlan(otro, it) }
    }

/** De lunes a domingo, solo los días con algo; los ejercicios sin día van al final. */
fun <E> porDia(ejercicios: List<E>, dia: (E) -> Int?): List<Pair<Int?, List<E>>> =
    ejercicios.groupBy(dia).toList().sortedBy { it.first ?: 8 }

fun cuantosEjercicios(cuantos: Int): String = if (cuantos == 1) "1 ejercicio" else "$cuantos ejercicios"

fun textoQueSigue(sigue: DiaDelPlan<*>): String =
    "Sigue el ${nombreDia(sigue.dia).lowercase()}: ${cuantosEjercicios(sigue.ejercicios.size)}."
