package com.saasgym.app.datos

import androidx.room.Room
import com.saasgym.app.network.EjercicioRutinaResponse
import com.saasgym.app.network.RutinaResumenResponse
import org.robolectric.RuntimeEnvironment

internal val ANA = Cuenta("gym-1", "ana")
internal val BETO = Cuenta("gym-1", "beto")

internal fun baseEnMemoria(): BaseLocal =
    Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), BaseLocal::class.java).build()

/** Rutina con un ejercicio por cada id; los de [hechos] vienen completados desde la API. */
internal fun rutina(id: String, vararg ejercicios: Long, hechos: Set<Long> = emptySet()) = RutinaResumenResponse(
    id = id,
    nombre = "Rutina $id",
    progresoSemana = if (ejercicios.isEmpty()) 0.0 else hechos.size.toDouble() / ejercicios.size,
    ejercicios = ejercicios.map {
        EjercicioRutinaResponse(ejercicioId = it, ejercicio = "Ejercicio $it", completadoEstaSemana = it in hechos)
    }
)

internal fun DatosSocio.hechos(rutinaId: String): Set<Long> = rutinas.first { it.id == rutinaId }
    .ejercicios.orEmpty().filter { it.completadoEstaSemana == true }.mapNotNull { it.ejercicioId }.toSet()
