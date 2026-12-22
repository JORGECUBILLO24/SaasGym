package com.saasgym.app.datos

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase

/** Una rutina del socio tal como la mandó la API (JSON), con el lunes de la semana en que llegó. */
@Entity(tableName = "rutinas_guardadas", primaryKeys = ["gimnasio", "usuarioId", "rutinaId"])
data class RutinaGuardada(
    val gimnasio: String,
    val usuarioId: String,
    val rutinaId: String,
    val posicion: Int,
    /** El avance es semanal: pasada esta semana, lo «completado» guardado ya no vale. */
    val semana: String,
    val contenido: String
)

@Dao
interface RutinasDao {
    @Query("SELECT * FROM rutinas_guardadas WHERE gimnasio = :gimnasio AND usuarioId = :usuarioId ORDER BY posicion")
    suspend fun de(gimnasio: String, usuarioId: String): List<RutinaGuardada>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardar(rutinas: List<RutinaGuardada>)

    @Query("DELETE FROM rutinas_guardadas WHERE gimnasio = :gimnasio AND usuarioId = :usuarioId")
    suspend fun borrar(gimnasio: String, usuarioId: String)

    @Query("DELETE FROM rutinas_guardadas WHERE NOT (gimnasio = :gimnasio AND usuarioId = :usuarioId)")
    suspend fun borrarAjenas(gimnasio: String, usuarioId: String)
}

/**
 * Un check de «completado» hecho en este celular. Uno por ejercicio y día: tocarlo dos veces no
 * crea otro, y [revision] distingue lo que ya se envió de lo que cambió mientras se enviaba.
 */
@Entity(tableName = "checks_locales", primaryKeys = ["gimnasio", "usuarioId", "rutinaId", "ejercicioId", "fecha"])
data class CheckLocal(
    val gimnasio: String,
    val usuarioId: String,
    val rutinaId: String,
    val ejercicioId: Long,
    /** Día en que se tocó (aaaa-mm-dd): se sube con esta fecha aunque llegue otro día. */
    val fecha: String,
    val completado: Boolean,
    val revision: Int = 1,
    val estado: String = PENDIENTE,
    /** Por qué la API no lo aceptó, si quedó [DETENIDO]. */
    val motivo: String? = null
) {
    companion object {
        /** Falta subirlo. */
        const val PENDIENTE = "PENDIENTE"

        /** La API lo rechazó: se conserva, pero no se insiste hasta que el socio lo pida. */
        const val DETENIDO = "DETENIDO"

        /** Ya subió; se conserva hasta que la rutina se actualice con ese cambio incluido. */
        const val SUBIDO = "SUBIDO"

        /**
         * No lo tocó el socio: llegó a las series planeadas. Solo se pinta; lo marca la API al recibir
         * esas series, y entonces pasa a [SUBIDO].
         */
        const val AUTOMATICO = "AUTOMATICO"
    }
}

@Dao
interface ChecksDao {
    @Query("SELECT * FROM checks_locales WHERE gimnasio = :gimnasio AND usuarioId = :usuarioId ORDER BY fecha, rutinaId, ejercicioId")
    suspend fun de(gimnasio: String, usuarioId: String): List<CheckLocal>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardar(check: CheckLocal)

    @Query(
        "SELECT * FROM checks_locales WHERE gimnasio = :gimnasio AND usuarioId = :usuarioId " +
            "AND rutinaId = :rutinaId AND ejercicioId = :ejercicioId AND fecha >= :desde"
    )
    suspend fun delEjercicio(gimnasio: String, usuarioId: String, rutinaId: String, ejercicioId: Long, desde: String): List<CheckLocal>

    @Delete
    suspend fun borrar(check: CheckLocal)

    /** Al volver a entrar, lo que la API rechazó se intenta una vez más. */
    @Query(
        "UPDATE checks_locales SET estado = 'PENDIENTE', motivo = NULL, revision = revision + 1 " +
            "WHERE estado = 'DETENIDO' AND gimnasio = :gimnasio AND usuarioId = :usuarioId"
    )
    suspend fun revivirDetenidos(gimnasio: String, usuarioId: String)

    /** Lo que no ha subido no se toca: queda oculto hasta que vuelva su dueño. */
    @Query("DELETE FROM checks_locales WHERE estado IN ('SUBIDO', 'AUTOMATICO') AND NOT (gimnasio = :gimnasio AND usuarioId = :usuarioId)")
    suspend fun borrarSubidosAjenos(gimnasio: String, usuarioId: String)
}

/**
 * Base local de la app. Para cambiar tablas se sube la versión con una migración escrita a mano y
 * probada (MigracionBaseLocalTest). Nunca `fallbackToDestructiveMigration`: borraría lo que el socio aún no ha subido.
 */
@Database(
    entities = [
        RutinaGuardada::class, CheckLocal::class,
        SesionLocal::class, SerieLocal::class, UltimaSesion::class, UnidadElegida::class
    ],
    version = 2
)
abstract class BaseLocal : RoomDatabase() {
    abstract fun rutinas(): RutinasDao
    abstract fun checks(): ChecksDao
    abstract fun series(): SeriesDao
    abstract fun resumen(): ResumenDao

    companion object {
        const val NOMBRE = "saasgym_local.db"

        fun abrir(context: Context): BaseLocal =
            Room.databaseBuilder(context.applicationContext, BaseLocal::class.java, NOMBRE)
                .addMigrations(MIGRACION_1_2)
                .build()
    }
}
