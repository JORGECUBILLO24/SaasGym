package com.saasgym.app.datos

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.saasgym.app.entrenamiento.Marca

/** Una ida a entrenar una rutina. Nace con su primera serie, así no quedan vacías. */
@Entity(tableName = "sesiones_locales")
data class SesionLocal(
    /** Lo genera el celular: con él la API reconoce un reintento. */
    @PrimaryKey val id: String,
    val gimnasio: String,
    val usuarioId: String,
    val rutinaId: String,
    /** Instante de la primera serie, en milisegundos. */
    val iniciadaEn: Long,
    /** El día que le puso la API. Null mientras no suba: ahí vale el del celular. */
    val fecha: String? = null,
    val terminada: Boolean = false,
    /** La rutina como estaba al empezar (JSON): si el entrenador la cambia, se termina con esta. */
    val plan: String? = null
)

@Entity(tableName = "series_locales")
data class SerieLocal(
    /** Se genera al mostrar la fila, no al guardar: un doble toque no crea otra. */
    @PrimaryKey val id: String,
    val gimnasio: String,
    val usuarioId: String,
    val sesionId: String,
    val ejercicioId: Long,
    val numero: Int,
    val pesoCentesimas: Int,
    val repeticiones: Int,
    val realizadaEn: Long,
    /** Sube con cada corrección, borrado o «Deshacer». */
    val revision: Int = 1,
    /** Borrado lógico: también se sube, para que un envío atrasado no la reviva. */
    val eliminada: Boolean = false,
    val estado: String = PENDIENTE,
    /** Por qué la API no la aceptó, o que se cambió en otro celular. */
    val motivo: String? = null
) {
    val marca get() = Marca(pesoCentesimas, repeticiones)

    companion object {
        /** Falta subirla. */
        const val PENDIENTE = "PENDIENTE"

        /** La API la rechazó: se conserva hasta que el socio la corrija, reintente o descarte. */
        const val DETENIDA = "DETENIDA"
        const val SUBIDA = "SUBIDA"
    }
}

/**
 * Las últimas veces de un ejercicio según la API. Se guardan dos sesiones y no una: al subir la de
 * hoy, la API ya la cuenta como «la última», y la que hay que mostrar es la anterior.
 */
@Entity(tableName = "ultimas_sesiones", primaryKeys = ["gimnasio", "usuarioId", "ejercicioId", "sesionId"])
data class UltimaSesion(
    val gimnasio: String,
    val usuarioId: String,
    val ejercicioId: Long,
    val sesionId: String,
    val fecha: String,
    /** Las series de esa sesión, como las mandó la API (JSON). */
    val series: String
)

/** Kilos o libras. Aquí y no en las preferencias: se borra al cerrar sesión y no va en el respaldo. */
@Entity(tableName = "unidades", primaryKeys = ["gimnasio", "usuarioId"])
data class UnidadElegida(val gimnasio: String, val usuarioId: String, val unidad: String)

@Dao
interface SeriesDao {
    @Query("SELECT * FROM series_locales WHERE gimnasio = :gimnasio AND usuarioId = :usuarioId ORDER BY realizadaEn, numero, id")
    suspend fun de(gimnasio: String, usuarioId: String): List<SerieLocal>

    @Query("SELECT * FROM series_locales WHERE id = :id AND gimnasio = :gimnasio AND usuarioId = :usuarioId")
    suspend fun una(gimnasio: String, usuarioId: String, id: String): SerieLocal?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardar(serie: SerieLocal)

    @Query("DELETE FROM series_locales WHERE id = :id")
    suspend fun borrar(id: String)

    @Query("SELECT * FROM sesiones_locales WHERE gimnasio = :gimnasio AND usuarioId = :usuarioId ORDER BY iniciadaEn")
    suspend fun sesionesDe(gimnasio: String, usuarioId: String): List<SesionLocal>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardar(sesion: SesionLocal)

    @Query("DELETE FROM sesiones_locales WHERE id = :id")
    suspend fun borrarSesion(id: String)

    @Query("UPDATE series_locales SET sesionId = :nueva WHERE sesionId = :vieja")
    suspend fun moverSeries(vieja: String, nueva: String)

    /** Al volver a entrar, lo que la API rechazó se intenta una vez más. */
    @Query(
        "UPDATE series_locales SET estado = 'PENDIENTE', motivo = NULL, revision = revision + 1 " +
            "WHERE estado = 'DETENIDA' AND gimnasio = :gimnasio AND usuarioId = :usuarioId"
    )
    suspend fun revivirDetenidas(gimnasio: String, usuarioId: String)

    /** Lo que no ha subido no se toca: queda oculto hasta que vuelva su dueño. */
    @Query("DELETE FROM series_locales WHERE estado = 'SUBIDA' AND NOT (gimnasio = :gimnasio AND usuarioId = :usuarioId)")
    suspend fun borrarSubidasAjenas(gimnasio: String, usuarioId: String)

    /** De la sesión ajena queda solo lo que hace falta para subir sus series, no la rutina. */
    @Query("UPDATE sesiones_locales SET plan = NULL WHERE plan IS NOT NULL AND NOT (gimnasio = :gimnasio AND usuarioId = :usuarioId)")
    suspend fun olvidarPlanesAjenos(gimnasio: String, usuarioId: String)

    @Query("DELETE FROM series_locales WHERE estado = 'SUBIDA' AND realizadaEn < :antesDe")
    suspend fun borrarSubidasViejas(antesDe: Long)

    @Query("DELETE FROM sesiones_locales WHERE id NOT IN (SELECT sesionId FROM series_locales)")
    suspend fun borrarSesionesVacias()
}

@Dao
interface ResumenDao {
    @Query("SELECT * FROM ultimas_sesiones WHERE gimnasio = :gimnasio AND usuarioId = :usuarioId")
    suspend fun de(gimnasio: String, usuarioId: String): List<UltimaSesion>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardar(sesiones: List<UltimaSesion>)

    @Query("DELETE FROM ultimas_sesiones WHERE gimnasio = :gimnasio AND usuarioId = :usuarioId")
    suspend fun borrar(gimnasio: String, usuarioId: String)

    @Query("DELETE FROM ultimas_sesiones WHERE NOT (gimnasio = :gimnasio AND usuarioId = :usuarioId)")
    suspend fun borrarAjenas(gimnasio: String, usuarioId: String)

    @Query("SELECT unidad FROM unidades WHERE gimnasio = :gimnasio AND usuarioId = :usuarioId")
    suspend fun unidad(gimnasio: String, usuarioId: String): String?

    @Query("SELECT unidad FROM unidades WHERE gimnasio = :gimnasio AND usuarioId = :usuarioId")
    fun observarUnidad(gimnasio: String, usuarioId: String): Flow<String?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardar(unidad: UnidadElegida)

    @Query("DELETE FROM unidades WHERE NOT (gimnasio = :gimnasio AND usuarioId = :usuarioId)")
    suspend fun borrarUnidadesAjenas(gimnasio: String, usuarioId: String)
}

/** Agrega las tablas del entrenamiento sin tocar las de la versión 1. */
internal val MIGRACION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `sesiones_locales` (`id` TEXT NOT NULL, `gimnasio` TEXT NOT NULL, " +
                "`usuarioId` TEXT NOT NULL, `rutinaId` TEXT NOT NULL, `iniciadaEn` INTEGER NOT NULL, `fecha` TEXT, " +
                "`terminada` INTEGER NOT NULL, `plan` TEXT, PRIMARY KEY(`id`))"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `series_locales` (`id` TEXT NOT NULL, `gimnasio` TEXT NOT NULL, " +
                "`usuarioId` TEXT NOT NULL, `sesionId` TEXT NOT NULL, `ejercicioId` INTEGER NOT NULL, `numero` INTEGER NOT NULL, " +
                "`pesoCentesimas` INTEGER NOT NULL, `repeticiones` INTEGER NOT NULL, `realizadaEn` INTEGER NOT NULL, " +
                "`revision` INTEGER NOT NULL, `eliminada` INTEGER NOT NULL, `estado` TEXT NOT NULL, `motivo` TEXT, PRIMARY KEY(`id`))"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `ultimas_sesiones` (`gimnasio` TEXT NOT NULL, `usuarioId` TEXT NOT NULL, " +
                "`ejercicioId` INTEGER NOT NULL, `sesionId` TEXT NOT NULL, `fecha` TEXT NOT NULL, `series` TEXT NOT NULL, " +
                "PRIMARY KEY(`gimnasio`, `usuarioId`, `ejercicioId`, `sesionId`))"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `unidades` (`gimnasio` TEXT NOT NULL, `usuarioId` TEXT NOT NULL, " +
                "`unidad` TEXT NOT NULL, PRIMARY KEY(`gimnasio`, `usuarioId`))"
        )
    }
}
