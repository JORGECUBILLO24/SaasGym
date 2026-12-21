package com.saasgym.app.datos

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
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
}

/**
 * Base local de la app. Para agregar tablas (las series, por ejemplo) se sube la versión con una
 * migración. Nunca `fallbackToDestructiveMigration`: borraría lo que el socio aún no ha subido.
 */
@Database(entities = [RutinaGuardada::class], version = 1)
abstract class BaseLocal : RoomDatabase() {
    abstract fun rutinas(): RutinasDao

    companion object {
        const val NOMBRE = "saasgym_local.db"

        fun abrir(context: Context): BaseLocal =
            Room.databaseBuilder(context.applicationContext, BaseLocal::class.java, NOMBRE).build()
    }
}
